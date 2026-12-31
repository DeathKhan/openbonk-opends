import io
from pathlib import Path
import runpy
import unittest
import zipfile

module = runpy.run_path(str(Path(__file__).resolve().parents[2] / 'opends/local/scene_fields.py'))


class SceneFieldsTest(unittest.TestCase):
    def test_hierarchy_uses_parent_and_rejects_ambiguous_subtrees(self):
        names = {1: 'A', 2: 'B', 3: 'C', 4: 'C', 5: 'leaf', 6: 'C', 7: 'leaf'}
        parents = {1: 0, 2: 0, 3: 1, 4: 1, 5: 3, 6: 2, 7: 6}
        result = module['hierarchy'](names, parents)
        self.assertEqual(result, {1: ('A',), 2: ('B',), 6: ('B', 'C'), 7: ('B', 'C', 'leaf')})
        for invalid in ({1: 1}, {1: 2}):
            with self.assertRaisesRegex(ValueError, 'hierarchy'):
                module['hierarchy']({1: 'x'}, invalid)

    def test_preserves_android_edits_and_fields_owned_by_another_stage(self):
        ranges = module['retained_spans']
        self.assertEqual(list(ranges(b'abc', b'abc', b'abd', 5, 10)), [])
        self.assertEqual(list(ranges(b'\x00a\x00c', b'\x00abc', b'\x00abc', 5, 10)),
                         [(5, 10, 2), (8, 13, 1)])
        with self.assertRaisesRegex(ValueError, 'sparse scene'):
            list(ranges(b'd', b'a', b'a', 0, 0))

    def test_scene_field_can_cross_split_boundary(self):
        parts = [zipfile.ZipInfo('scene.split0'), zipfile.ZipInfo('scene.split1')]
        for part in parts:
            part.file_size = 6
        split = module['split_spans']
        self.assertEqual(dict(split(parts, [[4, 19, 4], [9, 0, 2]])),
                         {'scene.split0': [[4, 19, 2]], 'scene.split1': [[0, 21, 2], [3, 0, 2]]})
        with self.assertRaisesRegex(ValueError, 'exceed'):
            split(parts, [[11, 0, 2]])

    def test_source_scene_identity_and_digest(self):
        data = b'synthetic input'
        pin = {'size': len(data), 'sha256': module['digest'](data)}
        with zipfile.ZipFile(io.BytesIO(), 'w') as steam:
            steam.writestr('game/Megabonk_Data/level1', data)
            sources = module['scene_sources'](steam, ['level1'])
            self.assertEqual(module['source_entry'](steam, sources['level1'], pin), data)
            with self.assertRaisesRegex(ValueError, 'checksum'):
                module['source_entry'](steam, sources['level1'], dict(pin, sha256='0' * 64))
            steam.writestr('level1', data)
            with self.assertRaisesRegex(ValueError, 'ambiguous'):
                module['scene_sources'](steam, ['level1'])

    def test_both_scenes_must_come_from_the_same_install(self):
        with zipfile.ZipFile(io.BytesIO(), 'w') as steam:
            steam.writestr('first/Megabonk_Data/level1', b'first')
            steam.writestr('second/Megabonk_Data/level2', b'second')
            with self.assertRaisesRegex(ValueError, 'one Steam game directory'):
                module['scene_sources'](steam, ['level1', 'level2'])


if __name__ == '__main__':
    unittest.main()
