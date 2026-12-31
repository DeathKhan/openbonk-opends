#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Offline preflight for a prepared-data OpenDS APK. Never uploads or signs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import subprocess
import sys
import tempfile
import zipfile

from notices import DEST, ROOT, notices

TOOLS = ROOT / "tools"
SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android/sdk"))
BUILD_TOOLS = Path(os.environ.get("OPENDS_BUILD_TOOLS", SDK / "build-tools/36.0.0"))


def check_notices(package):
    for file, data in notices().items():
        path = "assets/" + DEST + "/" + file
        if path not in package.namelist() or package.read(path) != data:
            raise ValueError("Missing or incorrect notice " + file)


def contents(apk):
    with zipfile.ZipFile(apk) as package:
        check_notices(package)
        for file in package.namelist():
            if file.endswith((".openbonk", "libopenbonk_texture.so")):
                raise ValueError("Unexpected private converter component " + file)
            if file.endswith(".dex") and any(marker in package.read(file) for marker in (
                    b"Ldev/opends/PanelPreview;", b"Lcom/megabonk/launcher/LauncherDiagnosticGenerator;",
                    b"Lcom/openbonk/dataprep/")):
                raise ValueError("Unexpected preview or converter code in " + file)


def identity(badging, index, *, version=None):
    info = re.search(r"^package: name='([^']+)' versionCode='(\d+)'(?: versionName='([^']*)')?", badging, re.M)
    if not info or info[1] != "dev.opends.megabonk" or info[1] != index["package"]:
        raise ValueError("Not the production application ID")
    if int(info[2]) <= index["version_code"]:
        raise ValueError("Version code must increase before publishing")
    if version and (int(info[2]), info[3]) != version:
        raise ValueError("Packaged Android version differs from the requested version")
    if "application-debuggable" in badging:
        raise ValueError("Debuggable application")
    if re.findall(r"^native-code: (.+)$", badging, re.M) != ["'arm64-v8a'"]:
        raise ValueError("Expected the ARM64 player")
    for permission in ("READ_PHONE_STATE", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"):
        if "android.permission." + permission in badging:
            raise ValueError("Unexpected permission " + permission)


def check(apk, unsigned=False):
    runpy.run_path(str(TOOLS / "audit_opends.py"))["audit"](apk)
    contents(apk)
    subprocess.run([BUILD_TOOLS / "zipalign", "-c", "-P", "16", "4", apk], check=True)
    details = subprocess.check_output([BUILD_TOOLS / "aapt", "dump", "badging", apk], text=True)
    identity(details, json.loads((ROOT / "updates/android.json").read_text()))
    with tempfile.TemporaryDirectory() as tmp:
        report = Path(tmp) / "paths.json"
        subprocess.run([sys.executable, TOOLS / "audit-apk-local-data.py", apk, report], check=True)
        result = json.loads(report.read_text())
        if result["matches"] or result["incomplete"]:
            raise ValueError("Local paths found or incomplete scan")
    if not unsigned:
        signer = BUILD_TOOLS / "apksigner"
        policy = runpy.run_path(str(TOOLS / "update-android-manifest.py"))
        policy["verify_release_signer"](apk, signer, None)
        cert = subprocess.check_output([signer, "verify", "--print-certs", apk], text=True)
        if "CN=Android Debug" in cert:
            raise ValueError("Debug certificate")
    with apk.open("rb") as f:
        print(hashlib.file_digest(f, "sha256").hexdigest(), apk.name)
    print("Content checks passed. Signing unchecked." if unsigned else "Content and pinned signer checks passed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--unsigned", action="store_true", help="Pre-signing checks only")
    args = parser.parse_args()
    try:
        check(args.apk, args.unsigned)
    except (ValueError, OSError, subprocess.CalledProcessError, zipfile.BadZipFile) as exc:
        parser.error(str(exc))
