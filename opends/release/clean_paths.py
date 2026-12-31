#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Remove local home prefixes from an unsigned APK and compare executable sections."""
from pathlib import Path
import argparse
import runpy
import subprocess
import sys
import zipfile

TOOLS = Path(__file__).resolve().parents[2] / "tools"


def clean(source, destination):
    executable = runpy.run_path(str(TOOLS / "compare-apk-executable-sections.py"))["executable_sections"]
    prefix = str(Path.home()) + "/"
    if len(prefix.encode()) < 7 or prefix == "//":
        raise ValueError("Use a build account with a distinct home directory")
    substitute = "/build" + "_" * (len(prefix.encode()) - 7) + "/"
    with zipfile.ZipFile(source) as before:
        libs = [p for p in before.namelist() if p.startswith("lib/") and p.endswith(".so")]
        if not any(prefix.encode() in before.read(lib) for lib in libs):
            with destination.open("xb") as f:
                f.write(source.read_bytes())
            return
        subprocess.run([sys.executable, TOOLS / "replace-apk-native-path.py", source, destination,
                        "--source-prefix", prefix, "--replacement-prefix", substitute], check=True)
        with zipfile.ZipFile(destination) as after:
            if before.namelist() != after.namelist():
                raise ValueError("Archive members changed")
            for lib in libs:
                old, new = before.read(lib), after.read(lib)
                if old != new and executable(old) != executable(new):
                    raise ValueError("Executable sections changed in " + lib)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    clean(args.source, args.destination)
