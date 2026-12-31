import json
from pathlib import Path
import runpy
import struct
import tempfile
from types import SimpleNamespace
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[2]
tables = runpy.run_path(str(ROOT / 'tools/experimental-localization-cab-plan.py'))
address = runpy.run_path(str(ROOT / 'tools/android_addressables.py'))
installer = runpy.run_path(str(ROOT / 'opends/local/installer_data.py'))


class Table:
    type = SimpleNamespace(name='MonoBehaviour')
    byte_start = 16

    def __init__(self, resource, entries):
        self.tree = {'m_Name': resource, 'm_TableCollectionNameGuidString': 'same-collection',
                     'm_Entries': [{'m_Id': key, 'm_Key': value} for key, value in entries]}
        self.data = bytearray()
        for key, value in entries:
            raw = value.encode('utf-8')
            self.data += struct.pack('<qI', key, len(raw)) + raw
            self.data += bytes(-len(self.data) % 4)

    def get_raw_data(self):
        return bytes(self.data)

    def read_typetree(self):
        return self.tree

    def fields(self):
        bundle = SimpleNamespace(files={'cab': SimpleNamespace(objects={1: self})})
        return tables['table_fields'](bundle)


class InstallTimeTableTest(unittest.TestCase):
    def test_renamed_reordered_shared_table_with_repeated_values(self):
        src = Table('desktop-name', [(29, 'same'), (12, 'same')])
        dst = Table('android-name', [(12, 'same'), (29, 'same')])
        source = bytes(16) + src.get_raw_data()
        target = bytes(16) + dst.get_raw_data()
        rows, supplied, edits = tables['reconstruction_ranges'](target, source, dst.fields(), src.fields(), [])
        self.assertEqual((supplied, edits), (2, 0))
        targets = sorted(dst.fields().items(), key=lambda pair: pair[1][0])
        for (target_offset, source_offset, size), (key, (offset, value)) in zip(rows, targets, strict=True):
            self.assertEqual((target_offset, source_offset, size), (offset, src.fields()[key][0], len(value)))

    def test_android_override_is_preserved_even_when_a_matching_value_occurs_elsewhere(self):
        target = b'1234keep5678copy'; source = b'1234keep5678copy'
        rows, supplied, edits = tables['reconstruction_ranges'](
            target, source, {'a': (4, b'keep'), 'b': (12, b'copy')},
            {'a': (0, b'1234'), 'b': (12, b'copy')}, [(0, target, 'source', 0)])
        self.assertEqual((supplied, edits), (1, 1))
        self.assertEqual(rows, [(0, 0, 4), (8, 8, 8)])

    def test_empty_value_and_duplicate_key(self):
        self.assertEqual(list(Table('t', [(5, '')]).fields().values()), [(28, b'')])
        with self.assertRaisesRegex(ValueError, 'duplicate'):
            Table('t', [(5, 'a'), (5, 'b')]).fields()


class InstallerCompatibilityTest(unittest.TestCase):
    def setUp(self):
        self.scratch = tempfile.TemporaryDirectory()
        self.addCleanup(self.scratch.cleanup)
        self.root = Path(self.scratch.name)
        self.name = 'localization-assets-shared_assets_all.bundle'
        self.android = 'assets/aa/Android/' + self.name
        self.desktop = 'assets/aa/StandaloneLinux64/' + self.name

    def archive(self, file, *, desktop=True, points_to='Android', extra=b'fixture'):
        path = self.root / file
        catalog = {'m_InternalIds': [address['RUNTIME'] + '/' + points_to + '/' + self.name]}
        with zipfile.ZipFile(path, 'w') as z:
            z.writestr('assets/aa/catalog.json', json.dumps(catalog))
            z.writestr('assets/aa/settings.json', '{"m_buildTarget":"Android"}')
            z.writestr(self.android, b'android metadata')
            if desktop:
                z.writestr(self.desktop, b'desktop metadata')
            z.writestr('assets/bin/Data/level1', extra)
        return path

    def contract(self, name, sha, legacy=''):
        path = self.root / (name + '.java')
        path.write_text(f'class Data {{ static final String SHA256 = "{sha}", LEGACY_SHA256 = "{legacy}", SECOND_LEGACY_SHA256 = ""; }}')
        return path

    def test_drop_unreferenced_desktop_copy_keep_existing_data(self):
        previous = self.archive('previous')
        converted = self.archive('converted', desktop=False)
        digest = installer['archive']['hash_file']
        p = self.contract('player', digest(previous), '1' * 64)
        c = self.contract('converter', digest(converted))
        contract = installer['player_contract'](p, c, [previous, converted])
        self.assertIn('SHA256 = "' + digest(converted) + '"', contract)
        self.assertIn('SECOND_LEGACY_SHA256 = "' + digest(previous) + '"', contract)
        self.assertIn('LEGACY_SHA256 = "' + '1' * 64 + '"', contract)

    def test_refuse_changed_content_or_live_desktop_reference(self):
        check = installer['archive']['check_entries']
        for location, edit in [('Android', b'different'), ('StandaloneLinux64', b'fixture')]:
            previous = self.archive('previous', points_to=location)
            changed = self.archive('changed', desktop=False, points_to=location, extra=edit)
            with self.assertRaises(ValueError):
                check(previous, changed, allow_unused_desktop=True)

    def test_wrong_source_hash_or_absent_proof_cannot_change_player_pin(self):
        a = self.archive('a'); b = self.archive('b', desktop=False)
        p = self.contract('player', '1' * 64); c = self.contract('converter', '2' * 64)
        for proof in (None, [a, b]):
            with self.assertRaises(ValueError):
                installer['player_contract'](p, c, proof)


if __name__ == '__main__':
    unittest.main()
