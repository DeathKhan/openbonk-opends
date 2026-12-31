# SPDX-License-Identifier: GPL-3.0-or-later
"""Stage the player's exported Unity interface textures for a private build only."""
from pathlib import Path
import shutil
import struct

PANELS = {'MinimapBorder': 256, 'MyButtonNew': 32, 'MyButton': 64,
          'BorderOnly': 64, 'BorderWindow': 64, 'BorderSelectionArrow': 64,
          'MyButtonOverlay': 64, 'ShinePixel': 32, 'Vignette2': 1024}


def stage(textures: Path, output: Path):
    copied = []
    for name, size in PANELS.items():
        source = textures / (name + '.png')
        if source.is_symlink() or not source.is_file():
            continue
        with source.open('rb') as stream:
            header = stream.read(24)
        if (len(header) != 24 or header[:8] != b'\x89PNG\r\n\x1a\n' or
                header[12:16] != b'IHDR' or struct.unpack('>II', header[16:]) != (size, size)):
            raise ValueError(f'Unexpected Unity texture: {source.name}')
        output.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, output / source.name)
        copied.append(source.name)
    return copied
