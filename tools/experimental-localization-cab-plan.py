#!/usr/bin/env python3
"""Build the install-time recipe for one local Unity localization bundle.

The plan records verified source ranges and digests. The private base retains
Android-only fields. The Android installer reads the original Steam bundle.
"""
import argparse
import hashlib
import importlib.util
from pathlib import Path
import struct

ROOT = Path(__file__).resolve().parent.parent
LIMIT = 32 * 1024 * 1024

def digest(data): return hashlib.sha256(data).digest()

def load_bundle(path):
    import UnityPy
    data = path.read_bytes()
    if not data or len(data) > LIMIT: raise ValueError('bundle size outside limit')
    env = UnityPy.load(data)
    if len(env.files) != 1: raise ValueError('expected one UnityFS bundle')
    bundle = next(iter(env.files.values()))
    if bundle.signature != 'UnityFS' or bundle.version not in (7, 8) or bundle.version_engine != '2023.2.22f1' or len(bundle.files) != 1:
        raise ValueError('unsupported bundle layout')
    name, cab = next(iter(bundle.files.items()))
    if not name.startswith('CAB-') or not hasattr(cab, 'reader'): raise ValueError('expected serialized CAB')
    raw = bytes(cab.reader.bytes)
    if not raw or len(raw) > LIMIT: raise ValueError('CAB size outside limit')
    return data, bundle, name, raw

def plain_bundle(bundle, name, raw):
    def cstring(s):
        value = s.encode('ascii')
        if not value or b'\0' in value or len(value) > 255: raise ValueError('invalid bundle string')
        return value + b'\0'
    info = (bytes(16) + struct.pack('>I', 1) + struct.pack('>IIH', len(raw), len(raw), 0) +
            struct.pack('>IQQI', 1, 0, len(raw), bundle.files[name].flags) + cstring(name))
    prefix = b'UnityFS\0' + struct.pack('>I', bundle.version) + cstring(bundle.version_player) + cstring(bundle.version_engine)
    header_len = (len(prefix) + 20 + 15) & ~15
    size = header_len + len(info) + len(raw)
    if size > LIMIT: raise ValueError('output exceeds limit')
    header = prefix + struct.pack('>QIII', size, len(info), len(info), 64)
    output = header + bytes(header_len-len(header)) + info + raw
    return output, header_len + len(info)

def table_fields(bundle):
    """Locate length-prefixed UTF-8 values by table identity and entry ID."""
    cab = next(iter(bundle.files.values()))
    fields = {}
    for obj in cab.objects.values():
        if obj.type.name != 'MonoBehaviour':
            continue
        tree = obj.read_typetree()
        if 'm_Entries' in tree:
            # Resource names may change between exports. The shared collection GUID survives.
            identity = ('keys', tree['m_TableCollectionNameGuidString'])
            entries, field = tree['m_Entries'], 'm_Key'
        elif 'm_TableData' in tree:
            identity = ('strings', tree['m_Name'])
            entries, field = tree['m_TableData'], 'm_Localized'
        else:
            continue
        raw = obj.get_raw_data()
        for row in entries:
            entry_id = row['m_Id']
            value = row[field].encode('utf-8')
            key = (*identity, entry_id)
            if key in fields:
                raise ValueError('duplicate localization entry ID in a table')
            # This Unity version serializes the signed Int64 key immediately before the string.
            encoded = struct.pack('<qI', entry_id, len(value)) + value
            start = raw.find(encoded)
            if start < 0 or start % 4 or raw.find(encoded, start + 1) >= 0:
                raise ValueError('ambiguous serialized localization field')
            fields[key] = (obj.byte_start + start + 12, value)
    if not fields:
        raise ValueError('localization bundle has no readable table entries')
    return fields


def reconstruction_ranges(target_cab, source_cab, target_fields, source_fields, fragments):
    """Source matching fields by ID. Preserve locally edited values in the Android base."""
    # Protect every value, including custom overrides, from a coincidental byte match elsewhere.
    reserved = []
    rows = []
    supplied = 0
    overrides = 0
    for key, (start, value) in target_fields.items():
        if not value:
            continue
        end = start + len(value)
        if target_cab[start:end] != value:
            raise ValueError('localization field outside target CAB')
        reserved.append((start, end))
        source = source_fields.get(key)
        if source is None or source[1] != value:
            overrides += 1
            continue
        origin = source[0]
        if source_cab[origin:origin + len(value)] != value:
            raise ValueError('localization field outside source CAB')
        rows.append((start, origin, len(value)))
        supplied += 1

    reserved.sort()
    if any(left[1] > right[0] for left, right in zip(reserved, reserved[1:])):
        raise ValueError('overlapping localization fields')
    index = 0
    for start, payload, _, origin in fragments:
        end = start + len(payload)
        while index < len(reserved) and reserved[index][1] <= start:
            index += 1
        cursor = start
        i = index
        while i < len(reserved) and reserved[i][0] < end:
            lo, hi = reserved[i]
            if cursor < lo:
                rows.append((cursor, origin + cursor - start, lo - cursor))
            cursor = max(cursor, hi)
            i += 1
        if cursor < end:
            rows.append((cursor, origin + cursor - start, end - cursor))
    # Adjacent fields often keep the same relative layout across platforms.
    merged = []
    for pos, origin, size in sorted(rows):
        if merged and merged[-1][0] + merged[-1][2] == pos and merged[-1][1] + merged[-1][2] == origin:
            p, s, n = merged[-1]
            merged[-1] = (p, s, n + size)
        else:
            merged.append((pos, origin, size))
    return merged, supplied, overrides


def build(android, steam, small_fragments=False):
    _, target, name, target_cab = load_bundle(android)
    source_bytes, source_bundle, _, source_cab = load_bundle(steam)
    target_bytes, offset = plain_bundle(target, name, target_cab)
    spec = importlib.util.spec_from_file_location('exact_objects', ROOT / 'tools/experimental-exact-object-plan.py')
    matcher = importlib.util.module_from_spec(spec); spec.loader.exec_module(matcher)
    fragments = matcher.common_fragments(target_cab, [('source', 0, source_cab)], minimum=12 if small_fragments else 32)
    rows, supplied, overrides = reconstruction_ranges(target_cab, source_cab, table_fields(target),
                                                       table_fields(source_bundle), fragments)
    if not rows or len(rows) > 10000: raise ValueError('fragment count outside limit')
    template = bytearray(target_bytes); records = bytearray(); removed = 0
    for target_pos, source_pos, size in rows:
        payload = target_cab[target_pos:target_pos + size]
        start = offset + target_pos
        if template[start:start+len(payload)] != payload or source_cab[source_pos:source_pos+len(payload)] != payload: raise ValueError('fragment mismatch')
        removed += sum(v != 0 for v in payload)
        template[start:start+len(payload)] = bytes(len(payload))
        records += struct.pack('>III', start, source_pos, len(payload)) + digest(payload)
    plan = b'OBL1' + digest(source_bytes) + digest(template) + digest(target_bytes) + struct.pack('>I', len(rows)) + records
    return bytes(template), plan, target_bytes, len(rows), removed, supplied, overrides

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--android-bundle', required=True, type=Path)
    parser.add_argument('--steam-bundle', required=True, type=Path)
    parser.add_argument('--output', required=True, type=Path)
    parser.add_argument('--small-fragments', action='store_true', help='experimentally match exact fragments as small as 12 bytes')
    a = parser.parse_args()
    android = a.android_bundle.resolve(strict=True); steam = a.steam_bundle.resolve(strict=True)
    out = a.output.absolute()
    if out.exists() or out.is_symlink() or not out.parent.is_dir() or out.resolve().is_relative_to(ROOT) or android.is_relative_to(out.resolve()) or steam.is_relative_to(out.resolve()):
        parser.error('output must be a new directory outside the checkout and inputs')
    template, plan, target_bytes, count, removed, supplied, overrides = build(android, steam, a.small_fragments)
    out.mkdir(mode=0o700)
    (out/'template.bundle').write_bytes(template)
    (out/'plan.bin').write_bytes(plan)
    (out/'expected.bundle').write_bytes(target_bytes)
    print(f'{supplied} values read from the original tables, {overrides} Android overrides, {count} source ranges, {removed} nonzero bytes masked.')

if __name__ == '__main__': main()
