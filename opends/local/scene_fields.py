#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Read matching Unity scene fields from the player's Steam files during installation."""
import argparse
from collections import Counter, defaultdict
from copy import copy
import hashlib
import json
from pathlib import Path
import re
import runpy
import shutil
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
formats = runpy.run_path(str(ROOT / 'tools/experimental-exact-object-plan.py'))
SCENES = ('level1', 'level2', 'level4')


def digest(value):
    return hashlib.sha256(value).hexdigest()


def hierarchy(names, parents):
    """Resolve local transform paths and discard every ambiguous path."""
    paths = {}
    for node in names:
        trail = []
        cursor = node
        visited = set()
        while cursor and cursor not in paths:
            if cursor in visited or cursor not in names or len(trail) >= 256:
                raise ValueError('invalid Unity scene hierarchy')
            visited.add(cursor)
            trail.append(cursor)
            cursor = parents[cursor]
        path = paths.get(cursor, ())
        for child in reversed(trail):
            path += (names[child],)
            paths[child] = path
    counts = Counter(paths.values())
    return {node: path for node, path in paths.items()
            if all(counts[path[:n]] == 1 for n in range(1, len(path) + 1))}


def scene_components(data):
    import UnityPy

    objects = UnityPy.load(data).file.objects
    groups = {}
    names, parents = {}, {}
    for obj in objects.values():
        if obj.type.name not in ('Transform', 'RectTransform'):
            continue
        transform = obj.read()
        if transform.m_GameObject.m_FileID or transform.m_Father.m_FileID:
            raise ValueError('unexpected external scene transform')
        owner = objects[transform.m_GameObject.m_PathID]
        game_object = owner.read()
        names[obj.path_id] = game_object.m_Name
        parents[obj.path_id] = transform.m_Father.m_PathID
        group = defaultdict(list)
        group['GameObject'].append(owner)
        for pair in game_object.m_Component:
            pointer = pair.component
            if pointer.m_FileID or not pointer.m_PathID:
                continue
            component = objects[pointer.m_PathID]
            # Script bodies require the game's managed schema. Only native component
            # fields described by the Unity type tree are handled here.
            if component.type.name != 'MonoBehaviour':
                group[component.type.name].append(component)
        groups[obj.path_id] = {kind: items[0] for kind, items in group.items() if len(items) == 1}
    return {(path, kind): obj for node, path in hierarchy(names, parents).items()
            for kind, obj in groups[node].items()}


def contains_reference(node):
    return node.m_Type.startswith('PPtr<') or any(contains_reference(child) for child in node.m_Children)


def field_ranges(obj):
    from UnityPy.helpers.TypeTreeHelper import TypeTreeConfig, read_value

    root = obj._get_typetree_node()
    reader = obj.reader
    obj.reset()
    config = TypeTreeConfig(True, obj.assets_file, False)
    result = {}
    for child in root.m_Children:
        start = reader.Position
        read_value(child, reader, config)
        end = reader.Position
        if end < start or end > obj.byte_start + obj.byte_size:
            return {}
        if end > start and not contains_reference(child):
            name = (child.m_Name, child.m_Type)
            if name in result:
                return {}
            result[name] = (start, end)
    return result if reader.Position == obj.byte_start + obj.byte_size else {}


def retained_spans(sparse, original, source, target_offset, source_offset):
    """Only supply portions that earlier converter stages did not already supply."""
    if len(original) != len(sparse) or len(source) != len(original):
        raise ValueError('field sizes differ')
    if original != source or not any(sparse):
        return
    start = 0
    for i, (current, expected) in enumerate(zip(sparse, original)):
        if current == expected:
            continue
        if current:
            raise ValueError('the sparse scene differs from its canonical field')
        if any(sparse[start:i]):
            yield target_offset + start, source_offset + start, i - start
        start = i + 1
    if any(sparse[start:]):
        yield target_offset + start, source_offset + start, len(sparse) - start


def matching_spans(original, sparse, source):
    targets = scene_components(original)
    sources = scene_components(source)
    spans = []
    for key in targets.keys() & sources.keys():
        left, right = targets[key], sources[key]
        if left.serialized_type.old_type_hash != right.serialized_type.old_type_hash:
            continue
        try:
            dst, src = field_ranges(left), field_ranges(right)
        except (ValueError, EOFError, KeyError, NotImplementedError):
            continue
        for field in dst.keys() & src.keys():
            lo, hi = dst[field]
            start, end = src[field]
            if hi - lo == end - start:
                spans.extend(retained_spans(sparse[lo:hi], original[lo:hi], source[start:end], lo, start))
    merged = []
    for lo, start, size in sorted(spans):
        if merged:
            end = merged[-1][0] + merged[-1][2]
            if lo < end:
                raise ValueError('overlapping scene fields')
            if lo == end and start == merged[-1][1] + merged[-1][2]:
                merged[-1][2] += size
                continue
        merged.append([lo, start, size])
    return merged


def split_spans(parts, spans):
    out = defaultdict(list)
    base = 0
    for part in parts:
        for target, source, size in spans:
            lo, hi = max(target, base), min(target + size, base + part.file_size)
            if hi > lo:
                out[part.filename].append([lo - base, source + lo - target, hi - lo])
        base += part.file_size
    if sum(row[2] for v in out.values() for row in v) != sum(row[2] for row in spans):
        raise ValueError('scene fields exceed archive splits')
    return out


def scene_sources(archive, names):
    """Require one game directory, as the on-device folder importer does."""
    sources = {}
    roots = set()
    for info in archive.infolist():
        if info.is_dir():
            continue
        parts = info.filename.split('/')
        name = parts[-1]
        if name not in names or (len(parts) > 1 and parts[-2] != 'Megabonk_Data'):
            continue
        if any(part in ('', '.', '..') or '\\' in part or ':' in part for part in parts):
            raise ValueError('invalid Steam scene path')
        if name in sources:
            raise ValueError('ambiguous Steam scene ' + name)
        roots.add(tuple(parts[:-1]))
        sources[name] = info
    if set(sources) != set(names) or len(roots) != 1:
        raise ValueError('expected all scenes under one Steam game directory')
    return sources


def source_entry(archive, info, pin):
    if info.file_size != pin['size'] or not 0 < pin['size'] <= 32 * 1024 * 1024:
        raise ValueError('incompatible Steam scene ' + info.filename)
    data = archive.read(info)
    if digest(data) != pin['sha256']:
        raise ValueError('Steam scene checksum differs for ' + info.filename)
    return data


def stage_platform(folder, canonical, input_zip, output, pins):
    template = folder / 'generated-audio-template.openbonk'
    plan = folder / 'localization-plan.json'
    metadata = json.loads(plan.read_bytes())
    if 'scene_fields' in metadata or formats['file_hash'](template) != metadata['template_sha256']:
        raise ValueError('the converter plan does not match its base')
    splits, sources, recipes = {}, {}, {}
    with zipfile.ZipFile(input_zip) as steam, zipfile.ZipFile(canonical) as reference, zipfile.ZipFile(template) as base:
        groups = formats['asset_groups'](reference)
        steam_sources = scene_sources(steam, SCENES)
        if len(base.namelist()) != len(set(base.namelist())):
            raise ValueError('duplicate converter entry')
        for scene in SCENES:
            data = source_entry(steam, steam_sources[scene], pins[scene])
            parts = groups[scene]
            original = b''.join(reference.read(p) for p in parts)
            sparse = b''.join(base.read(p.filename) for p in parts)
            if len(original) != len(sparse):
                raise ValueError('incompatible reference scene')
            fields = split_spans(parts, matching_spans(original, sparse, data))
            if fields:
                sources[scene] = pins[scene]
            for name, spans in fields.items():
                work = bytearray(base.read(name))
                for dst, src, size in spans:
                    if work[dst:dst + size] != data[src:src + size]:
                        raise ValueError('scene reference differs from the desktop field')
                    work[dst:dst + size] = bytes(size)
                splits[name] = work
                recipes[name] = {'source': scene, 'sha256': digest(base.read(name)), 'ranges': spans}
        if not recipes:
            raise ValueError('no unambiguous scene fields matched')
        with zipfile.ZipFile(output, 'x') as dest:
            for entry in base.infolist():
                if entry.filename in splits:
                    dest.writestr(copy(entry), splits[entry.filename])
                else:
                    with base.open(entry) as inp, dest.open(copy(entry), 'w') as out:
                        shutil.copyfileobj(inp, out, 1024 * 1024)
    metadata['scene_fields'] = {'sources': sources, 'entries': recipes}
    metadata['template_sha256'] = formats['file_hash'](output)
    encoded = json.dumps(metadata, separators=(',', ':')).encode()
    if len(encoded) > 4 * 1024 * 1024:
        raise ValueError('scene plan exceeds Android reader limit')
    count = sum(len(ref['ranges']) for ref in recipes.values())
    size = sum(row[2] for ref in recipes.values() for row in ref['ranges'])
    return encoded, count, size


def stage(assets, canonical, converter_root, contract):
    pin = re.search(r'\bSHA256\s*=\s*"([a-f0-9]{64})"', contract.read_text())
    if not pin or formats['file_hash'](canonical) != pin[1]:
        raise ValueError('canonical Android game data differs from the player contract')
    primary = json.loads((assets/'localization-plan.json').read_bytes())['platform']
    if primary not in ('linux', 'windows'):
        raise ValueError('unknown primary Steam platform')
    platforms = [(primary, assets, converter_root/'research/steam.zip')]
    if (assets/'dual-platform').is_file():
        if primary != 'linux':
            raise ValueError('the dual-platform installer requires Linux primary inputs')
        platforms.append(('windows', assets/'windows', converter_root/'windows-research/steam.zip'))
    inventories = json.loads((ROOT/'tools/launcher-steam-inputs.json').read_text())['platforms']
    with tempfile.TemporaryDirectory(dir=assets) as temp:
        staged = []
        for platform, folder, steam in platforms:
            output = Path(temp)/(platform+'.zip')
            metadata, count, size = stage_platform(folder, canonical, steam, output, inventories[platform])
            staged.append((folder, output, metadata))
            print(f'{platform}: {size:,} native scene field bytes from {count:,} Steam ranges.', flush=True)
        for folder, output, metadata in staged:
            output.replace(folder/'generated-audio-template.openbonk')
            (folder/'localization-plan.json').write_bytes(metadata)
            (folder/'localization-plan.sha256').write_text(digest(metadata), encoding='ascii')
        if len(platforms) == 1:
            (assets / ('steam-' + primary + '-only')).touch()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('assets', 'canonical', 'converter_root', 'contract'):
        parser.add_argument(name, type=Path)
    stage(**vars(parser.parse_args()))
