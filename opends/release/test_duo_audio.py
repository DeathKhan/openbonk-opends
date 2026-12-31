import struct
import unittest

from duo_audio import AUDIO_SCHEMA, configure


def player(schema=AUDIO_SCHEMA, plugin_length=0):
    # Include a MonoBehaviour type before AudioManager and put the mixer after another object.
    metadata = bytearray(b"2023.2.22f1\0" + struct.pack("<iBi", 13, 0, 2))
    metadata += struct.pack("<iBh", 114, 0, -1) + bytes(32)
    metadata += struct.pack("<iBh", 11, 0, -1) + schema
    metadata += struct.pack("<i", 2)
    metadata += bytes(-len(metadata) % 4)
    metadata += struct.pack("<qQIi", 1, 0, 8, 0) + struct.pack("<qQIi", 2, 8, 48, 1)
    start = 48 + len(metadata) + 8
    raw = bytearray(start + 48 + 12)
    struct.pack_into(">I", raw, 8, 22)
    struct.pack_into(">IQQ", raw, 20, len(metadata), len(raw), start - 8)
    raw[48:48 + len(metadata)] = metadata
    struct.pack_into("<I", raw, start + 32, plugin_length)
    return raw, start


class DuoAudioTest(unittest.TestCase):
    def test_only_mixer_fields_change(self):
        raw, start = player()
        expected = raw.copy()
        for offset, value in ((16, 48000), (20, 512), (44, 512)):
            struct.pack_into("<I", expected, start + offset, value)
        self.assertEqual(configure(raw), expected)
        self.assertEqual(configure(expected), expected)

    def test_unknown_layout_is_rejected(self):
        for raw, _ in (player(schema=bytes(16)), player(plugin_length=4)):
            with self.assertRaises(ValueError):
                configure(raw)


if __name__ == "__main__":
    unittest.main()
