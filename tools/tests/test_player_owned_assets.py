# SPDX-License-Identifier: GPL-3.0-or-later
import copy
from pathlib import Path
import runpy
import struct
from types import SimpleNamespace
import unittest
from unittest.mock import patch

TOOLS = Path(__file__).resolve().parents[1]
assets = runpy.run_path(str(TOOLS / 'player-owned-assets.py'))
animations = runpy.run_path(str(TOOLS / 'experimental-animation-fragment-plan.py'))


def clip(order=(1, 2), keys=(0, 3), time=0.0, coefficient=10):
    bindings = [dict(path=key, attribute=1, typeID=4, customType=0,
                     isPPtrCurve=0, isIntCurve=0, isSerializeReferenceCurve=0) for key in order]
    time_word = struct.unpack('<I', struct.pack('<f', time))[0]
    words = [time_word, len(keys)]
    for key in keys:
        words.extend((key, coefficient, 0, 0, 0))
    streamed = dict(curveCount=6, data=words)
    deltas = [value * 3 + i for value in order for i in range(3)]
    return dict(m_ClipBindingConstant=dict(genericBindings=bindings),
                m_MuscleClip=dict(m_ValueArrayDelta=deltas, m_Clip=dict(data=dict(m_StreamedClip=streamed))),
                m_Events=[dict(name='Test event', target=dict(m_FileID=0, m_PathID=0))], m_SampleRate=24)


class PlayerAssetsTest(unittest.TestCase):
    def test_original_clip_may_supply_different_coefficients_and_reordered_bindings(self):
        target = clip()
        for source in (clip(coefficient=24), clip(order=(2, 1), coefficient=24)):
            with self.subTest(source=source):
                before = copy.deepcopy((target, source))
                self.assertTrue(assets['clip_layout_matches'](target, source))
                self.assertEqual((target, source), before)

    def test_reject_different_events_timing_bindings_and_external_references(self):
        target = clip()
        candidates = [clip(keys=(0, 2)), clip(time=.5), clip(keys=(0, 0)), clip(order=(2, 3))]
        for field, value in (('m_SampleRate', 30), ('m_Events', []),
                             ('m_Events', [dict(target=dict(m_FileID=0, m_PathID=99))])):
            changed = clip()
            changed[field] = value
            candidates.append(changed)
        for source in candidates:
            with self.subTest(source=source):
                before = copy.deepcopy((target, source))
                self.assertFalse(assets['clip_layout_matches'](target, source))
                self.assertEqual((target, source), before)

    def test_split_clip_reads_all_bytes_from_owner_including_zeros(self):
        parts = [SimpleNamespace(filename='first', file_size=4), SimpleNamespace(filename='second', file_size=6)]
        source = bytes([0, 11, 0, 20, 0])
        rows = animations['make_fragments'](parts, 2, source, 'installed', 1, source, whole=True)
        self.assertEqual([(r['size'], r['target_offset']) for r in rows], [(2, 2), (3, 0)])
        for row, original in zip(rows, (b'ab' + source[:2], source[2:] + b'abc')):
            self.assertTrue(row['whole'])
            self.assertNotIn('mask', row)
            installed = {'installed': b'x' + source}
            blank = animations['apply'](original, [row], installed)
            self.assertEqual(animations['apply'](blank, [row], installed, restore=True), original)
            with self.assertRaises(ValueError):
                animations['apply'](blank, [dict(row, mask='AA==')], installed, restore=True)
            with self.assertRaises(ValueError):
                animations['apply'](blank, [row], {'installed': b'y' * 6}, restore=True)
        with self.assertRaises(ValueError):
            animations['make_fragments'](parts, 2, source, 'installed', 1, b'wrong', whole=True)

    def test_duplicate_texture_names_require_an_unambiguous_visual_match(self):
        from PIL import Image

        def texture(name, value):
            return SimpleNamespace(m_Name=name, m_Width=2, m_Height=2, m_TextureFormat=4,
                                   m_TextureDimension=2, m_ImageCount=1, m_ColorSpace=0, m_MipCount=1,
                                   get_image_data=lambda: bytes([value]))

        target, red, similar, different = [texture('sample', value) for value in (0, 20, 21, 80)]
        select = assets['select_texture']
        image = lambda tex, payload: Image.new('RGBA', (2, 2), (payload[0], 0, 0, 255))
        def choose(*candidates):
            index = {('sample', 2, 2): [('group', label, tex) for label, tex in candidates]}
            return select(target, bytes([20]), index)
        with patch.dict(select.__globals__, top_image=image):
            self.assertIsNone(choose(('first', red), ('second', similar)))
            self.assertEqual(choose(('first', red), ('second', different))[1], 'first')
            similar.m_ColorSpace = 1
            self.assertEqual(choose(('first', red), ('second', similar))[1], 'first')

    def test_texture_span_requires_complete_source_or_existing_owner(self):
        check = assets['whole_texture_span']
        self.assertTrue(check(b'\x00\x02\x00', b'\x00\x02\x00'))
        self.assertFalse(check(bytes(3), b'abc'))
        for incompatible in (b'a\x00c', b'ab'):
            with self.assertRaises(ValueError):
                check(incompatible, b'abc')
