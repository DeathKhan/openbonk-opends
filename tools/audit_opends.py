#!/usr/bin/env python3
"""Check the contents of an OpenDS APK before release. Signer checks are separate."""
from __future__ import annotations

import argparse
import hashlib
from pathlib import Path, PurePosixPath
import re
import struct
import subprocess
import tempfile
import zipfile

LIB = 'lib/arm64-v8a/libopends.so'
MIGRATION = b'https://github.com/martin2844/OpenBonk/releases/download/v0.1.5-beta/data-0.1.0-to-0.1.4.zst'
FORBIDDEN = (
    b'libthor.so', b'libbonkopt.so', b'ldev/thor/', b'dev.thor.', b'dev.duos.openbonk',
    b'dev.blab.openbonk', b'openbonkds', b'jni_onload_bonkopt',
    b'martin2844/openbonk/releases/download/', b'martin2844/openbonk/main/updates/',
)
REQUIRED = (b'Ldev/opends/OpenDsHost;', b'Ldev/opends/OpenDsNative;',
            b'Lcom/megabonk/launcher/LauncherDroidDeck;', b'Lcom/megabonk/launcher/SplitDataLauncher;')


def check_native(data: bytes) -> None:
    if data[:6] != b'\x7fELF\x02\x01' or len(data) < 20 or struct.unpack_from('<H', data, 18)[0] != 183:
        raise ValueError('OpenDS must be an ARM64 ELF library')
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / 'libopends.so'
        path.write_bytes(data)
        tags = subprocess.check_output(['readelf', '-dW', path], text=True)
        if not re.search(r'SONAME.*\[libopends\.so\]', tags):
            raise ValueError('incorrect OpenDS SONAME')
        for name in re.findall(r'NEEDED.*?\[(.*?)\]', tags):
            if name not in {'libc.so', 'libdl.so', 'libm.so', 'libjnigraphics.so'}:
                raise ValueError('unexpected OpenDS dependency ' + name)
        exports = subprocess.check_output(['nm', '-D', '--defined-only', path], text=True)
        names = {line.split()[-1] for line in exports.splitlines() if line.split()}
        if not {'opends_version', 'opends_survey', 'opends_explored',
                'Java_dev_opends_OpenDsNative_blitRgbaFlipped'} <= names:
            raise ValueError('incomplete OpenDS native API')


def check_names(names: list[str]) -> None:
    if len(set(names)) != len(names):
        raise ValueError('duplicate APK entry')
    for name in names:
        lower = name.casefold()
        if (name.startswith('/') or '..' in PurePosixPath(name).parts or '\\' in name
                or lower.endswith(('.apk', '.obb', '.jks', '.keystore', '/megabonk.zip', '/progression.json',
                                   '/stats.json', '/libthor.so', '/libbonkopt.so'))
                or lower.startswith(('assets/openbonk-diagnostic/', 'assets/megabonk_data/', 'assets/opends/game/',
                                     'assets/thor/', 'assets/map-once.', 'assets/map-mask.'))):
            raise ValueError('unsafe, private or legacy APK entry: ' + name)


def check_linkage(data: bytes, name: str) -> None:
    folded = data.replace(MIGRATION, b'').lower()
    for token in FORBIDDEN:
        if token in folded or token.decode('ascii').encode('utf-16le') in folded:
            raise ValueError('legacy dependency in ' + name + ' (' + token.decode('ascii') + ')')


def check_fonts(package: zipfile.ZipFile) -> None:
    """Catch a lost asset merge, including credits, in the final player."""
    fonts = Path(__file__).resolve().parents[1] / 'docs/fonts'
    for name in ('alagard.ttf', 'ALAGARD.txt', 'jersey-10.ttf', 'OFL.txt'):
        asset = 'assets/opends/' + name
        try:
            info = package.getinfo(asset)
        except KeyError:
            raise ValueError('missing font or attribution: ' + asset) from None
        expected = (fonts / name).read_bytes()
        if info.file_size != len(expected) or package.read(info) != expected:
            raise ValueError('unexpected font or attribution: ' + asset)


def audit(apk: Path) -> None:
    missing = set(REQUIRED)
    bootstrap = False
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        check_names(names)
        check_fonts(z)
        for name in names:
            if name.endswith(('.dex', '.so', 'resources.arsc', 'AndroidManifest.xml', 'global-metadata.dat')):
                if z.getinfo(name).file_size > 512 << 20:
                    raise ValueError('oversized binary: ' + name)
                data = z.read(name)
                check_linkage(data, name)
                if name.endswith('.dex'):
                    missing.difference_update([token for token in missing if token in data])
                if name.endswith('global-metadata.dat') and b'OpenDsRun' in data and b'OpenDsController' in data:
                    bootstrap = True
        if LIB not in names or 'lib/arm64-v8a/libil2cpp.so' not in names or 'lib/arm64-v8a/libunity.so' not in names:
            raise ValueError('missing ARM64 OpenDS or Unity runtime')
        check_native(z.read(LIB))
        if missing or not bootstrap:
            raise ValueError('missing launcher, display host or IL2CPP bootstrap. Check the fresh Unity export.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    args = parser.parse_args()
    try:
        audit(args.apk)
    except (ValueError, zipfile.BadZipFile) as exc:
        parser.error(str(exc))
    with args.apk.open('rb') as source:
        print(hashlib.file_digest(source, 'sha256').hexdigest(), args.apk.name)
