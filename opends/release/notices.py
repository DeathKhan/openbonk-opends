#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Stage locally pinned notice files in the Android assets directory."""
import argparse
import hashlib
from pathlib import Path
import tarfile

ROOT = Path(__file__).resolve().parents[2]
DEST = "opends/notices"
ETC_SHA = "ba661f81c69fa4eecb2654afcacb0639617a619d964d6baf2310997c75f4381b"


def notices():
    third = ROOT / "third_party"
    files = {
        "Alagard.txt": ROOT / "docs/fonts/ALAGARD.txt",
        "Jersey-10-OFL.txt": ROOT / "docs/fonts/OFL.txt",
        "OpenDS-GPL-3.0.txt": ROOT / "opends/LICENSE",
        "DualKit-Apache-2.0.txt": ROOT / "opends/interop/LICENSE-Apache-2.0",
        "Steam-sign-in-libraries.txt": third / "openbonk-steam-notices/Steam-sign-in-libraries.txt",
    }
    for name in ("bcdec-dual-license", "crn_decomp.h-notice", "crnlib.h-notice",
                 "etcpak-BSD-3-Clause", "etcpak-wrapper-MIT", "texture2ddecoder-MIT", "zlib-1.3.2-license"):
        files[name+".txt"] = third / "openbonk-texture-notices" / (name+".txt")
    result = {name: path.read_bytes() for name, path in files.items()}
    archive = third / "etc2comp-39422c1.tar.gz"
    if hashlib.sha256(archive.read_bytes()).hexdigest() != ETC_SHA:
        raise ValueError("Unexpected etc2comp source archive")
    with tarfile.open(archive) as source:
        for name in ("AUTHORS", "LICENSE"):
            with source.extractfile("etc2comp-39422c1/" + name) as f:
                result["etc2comp-"+name+".txt"] = f.read()
    return result


def stage(assets):
    files = notices()
    folder = assets / DEST
    folder.mkdir(parents=True, exist_ok=True)
    for name, data in files.items():
        (folder / name).write_bytes(data)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("assets", type=Path, help="Android asset root, e.g. unityLibrary/src/main/assets")
    stage(parser.parse_args().assets)
