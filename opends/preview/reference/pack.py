# SPDX-License-Identifier: GPL-3.0-or-later
import hashlib
from pathlib import Path
import subprocess
import zipfile

# Restrict the fixture to two inspected view/helper DEX files from the local build.
DIGESTS = {'classes6.dex': 'd18783e84aa370afc67a805a454fb7ce27eee826e35bce34b467c16dea2ebeee',
           'classes7.dex': '0eba1febfa8e28814eebe850b3b3fe5b0a88af4bcf589e55757b50e19cf219f6'}


def reference_files(sdk, reference, work):
    dex = {}
    with zipfile.ZipFile(reference) as src:
        for index, (name, digest) in enumerate(DIGESTS.items(), 2):
            data = src.read(name)
            if hashlib.sha256(data).hexdigest() != digest:
                raise SystemExit("Unrecognized reference. This adapter supports Bonk Duo 0.1.45-beta.")
            dex[f'classes{index}.dex'] = data
        dest = work / 'assets/thor'
        dest.mkdir()
        for asset in ['alagard.ttf', 'MinimapBorder.png', 'MinimapJammed.png', 'NoiseNew.png',
                      'BorderWindow.png', 'BorderOnly.png', 'BorderSelectionArrow.png', 'MyButton.png',
                      'MyButtonNew.png', *[f'Compass{x}.png' for x in 'NESW']]:
            (dest/asset).write_bytes(src.read('assets/thor/'+asset))
    compiler = sorted((sdk/'ndk').glob('*/toolchains/llvm/prebuilt/linux-x86_64/bin/x86_64-linux-android29-clang'))[-1]
    subprocess.run([compiler, '-O2', '-shared', '-fPIC', Path(__file__).with_name('fixture.c'),
                    '-o', work/'libthor.so'], check=True)
    return dex
