"""Set Unity's mixer rate and buffer size in an explicitly Duo-profiled player export."""
import struct
import sys
from pathlib import Path


# Unity 2023.2's Android AudioManager type hash fixes the field layout.
AUDIO_SCHEMA = bytes.fromhex("6242779d8601a68210e3f754464550ee")


def configure(raw):
    if len(raw) < 48 or struct.unpack_from(">I", raw, 8)[0] != 22 or raw[16] != 0:
        raise ValueError("Expected a little-endian Unity v22 player")
    size, file_size, data = struct.unpack_from(">IQQ", raw, 20)
    if file_size != len(raw) or not 48 + size <= data <= file_size:
        raise ValueError("Invalid Unity player metadata")
    meta = raw[48:48 + size]
    cursor = meta.index(0) + 1
    platform, tree, types = struct.unpack_from("<iBi", meta, cursor)
    if platform != 13 or tree or not 0 < types <= len(meta) // 23:
        raise ValueError("Expected stripped Android type metadata")
    cursor += 9
    audio_types = set()
    for i in range(types):
        cls = struct.unpack_from("<i", meta, cursor)[0]
        cursor += 7 + (16 if cls == 114 else 0)
        if cls == 11 and meta[cursor:cursor + 16] == AUDIO_SCHEMA:
            audio_types.add(i)
        cursor += 16
    count = struct.unpack_from("<i", meta, cursor)[0]
    cursor = (cursor + 7) & ~3
    if not 0 < count <= (len(meta) - cursor) // 24:
        raise ValueError("Invalid Unity player object table")
    objects = struct.iter_unpack("<qQIi", meta[cursor:cursor + 24 * count])
    matches = [(data + offset, length) for _, offset, length, type_id in objects if type_id in audio_types]
    if len(matches) != 1:
        raise ValueError("Expected one supported AudioManager")
    start, length = matches[0]
    # Two empty plugin strings keep the requested buffer field at offset 44.
    if length != 48 or start + length > file_size or raw[start + 32:start + 40] != bytes(8):
        raise ValueError("Unexpected Unity audio configuration layout")
    result = bytearray(raw)
    struct.pack_into("<II", result, start + 16, 48000, 512)
    struct.pack_into("<I", result, start + 44, 512)
    return result


if __name__ == "__main__":
    path = Path(sys.argv[1])
    path.write_bytes(configure(path.read_bytes()))
