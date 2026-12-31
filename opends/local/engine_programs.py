#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Replace Unity package shader objects in private templates with one independent engine build."""
import argparse
import base64
import copy
import hashlib
import json
from pathlib import Path
import re
import runpy
import shutil
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
pins = runpy.run_path(str(ROOT / 'tools/pinned-shader-bundles.py'))
asset_groups = runpy.run_path(str(ROOT / 'tools/experimental-exact-object-plan.py'))['asset_groups']


def sha(data):
    return hashlib.sha256(data).hexdigest()


def file_hash(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def identity(obj):
    if obj.type.name == 'Shader':
        name = obj.read_typetree()['m_ParsedForm']['m_Name']
    elif obj.type.name == 'ComputeShader':
        name = obj.peek_name()
    else:
        return None
    return obj.type.name, name, sha(obj.get_raw_data())


def independent_programs(bundles):
    import UnityPy
    programs = {}
    for name in sorted(pins['PACKAGE_NAMES']):
        path = bundles / name
        if path.is_symlink() or not path.is_file() or file_hash(path) != pins['PINS'][name]:
            raise ValueError(f'Unity post-processing bundle differs: {name}')
        for obj in UnityPy.load(str(path)).objects:
            key = identity(obj)
            if key:
                programs[key] = obj.get_raw_data()
    return programs


def destinations(reference, programs):
    import UnityPy
    groups = asset_groups(reference)
    spans = {}
    for group, parts in groups.items():
        if not (re.fullmatch(r'sharedassets\d+\.assets', group) or re.fullmatch(r'[a-f0-9]{32}', group)):
            continue
        payload = b''.join(reference.read(p) for p in parts)
        for obj in UnityPy.load(payload).objects:
            key = identity(obj)
            if key not in programs:
                continue
            raw = programs[key]
            start = obj.byte_start
            if payload[start:start + len(raw)] != raw:
                raise ValueError('compiled shader object differs from the player')
            base = 0
            for part in parts:
                lo, hi = max(start, base), min(start + len(raw), base + part.file_size)
                if lo < hi:
                    spans.setdefault(part.filename, []).append((lo - base, lo - start, hi - lo, key))
                base += part.file_size
    return spans


def separate(source, template, plan, programs, spans, shared):
    metadata = json.loads(plan.read_text())
    if metadata.get('template_sha256') != file_hash(template) or 'engine_programs' in metadata:
        raise ValueError('the localization plan does not match the existing base')
    entries = {}
    used = set()
    total = 0
    with zipfile.ZipFile(template) as original, zipfile.ZipFile(source, 'x') as stripped:
        names = original.namelist()
        if len(names) != len(set(names)) or not spans.keys() <= set(names):
            raise ValueError('ambiguous or missing shader destinations')
        for info in original.infolist():
            name = info.filename
            if name not in spans:
                with original.open(info) as inp, stripped.open(copy.copy(info), 'w') as out:
                    shutil.copyfileobj(inp, out, 1024 * 1024)
                continue
            data = bytearray(original.read(info))
            descriptor = {'sha256': sha(data), 'spans': []}
            last = 0
            for offset, src, size, key in sorted(spans[name]):
                raw = programs[key]
                if offset < last or offset + size > len(data):
                    raise ValueError('overlapping or truncated shader spans')
                last = offset + size
                retained = data[offset:last]
                if not any(retained):
                    continue
                mask = bytearray((size + 7) // 8)
                for index, value in enumerate(retained):
                    if value:
                        if raw[src + index] != value:
                            raise ValueError('template byte differs from the independently compiled shader')
                        mask[index // 8] |= 1 << (index % 8)
                        total += 1
                data[offset:last] = bytes(size)
                descriptor['spans'].append({'program': key[2], 'program_size': len(raw),
                    'source_offset': src, 'offset': offset, 'size': size,
                    'mask': base64.b64encode(mask).decode('ascii')})
                if key not in used and not (shared / key[2]).exists():
                    (shared / key[2]).write_bytes(raw)
                used.add(key)
            if descriptor['spans']:
                entries[name] = descriptor
            stripped.writestr(copy.copy(info), data)
    if not entries:
        raise ValueError('no independently compiled shader objects matched')
    metadata['engine_programs'] = entries
    metadata['template_sha256'] = file_hash(source)
    updated = json.dumps(metadata, separators=(',', ':')).encode()
    if len(updated) > 4 * 1024 * 1024:
        raise ValueError('combined localization and engine program plan exceeds Android limit')
    return updated, len(used), total


def stage(assets, bundles, reference, expected):
    pin = re.search(r'\bSHA256\s*=\s*"([a-f0-9]{64})"', expected.read_text())
    if not pin or file_hash(reference) != pin[1]:
        raise ValueError('reference OBB does not match the converter')
    programs = independent_programs(bundles)
    with zipfile.ZipFile(reference) as archive:
        spans = destinations(archive, programs)
    roots = [assets] + ([assets / 'windows'] if (assets / 'dual-platform').exists() else [])
    dest = assets / 'unity-programs'
    if dest.exists():
        raise ValueError('engine programs already staged')
    # Only the copied Gradle project is modified. Finish both platforms before replacing either input.
    with tempfile.TemporaryDirectory(dir=assets) as temp:
        scratch = Path(temp)
        shared = scratch / 'unity-programs'
        shared.mkdir()
        edits = []
        for index, folder in enumerate(roots):
            plan = folder / 'localization-plan.json'
            template = folder / 'generated-audio-template.openbonk'
            copy_path = scratch / (str(index) + '.zip')
            updated, count, total = separate(copy_path, template, plan, programs, spans, shared)
            edits.append((copy_path, template, plan, updated))
            print(f'{folder.name}: {count} independent Unity programs supply {total} template bytes.')
        shared.rename(dest)
        for source, template, plan, updated in edits:
            source.replace(template)
            plan.write_bytes(updated)
            plan.with_suffix('.sha256').write_text(sha(updated), encoding='ascii')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ['assets', 'bundles', 'canonical_obb', 'converter_contract']:
        parser.add_argument(arg, type=Path)
    args = parser.parse_args()
    stage(args.assets, args.bundles, args.canonical_obb, args.converter_contract)
