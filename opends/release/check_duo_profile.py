"""Check the handheld optimizations in the assembled APK, including its precompiled Unity player."""
import re
import sys
from zipfile import ZipFile

from duo_audio import configure


def check(path):
    with ZipFile(path) as apk:
        data = "assets/bin/Data/"
        boot = dict(line.split("=", 1) for line in apk.read(data + "boot.config").decode().splitlines() if "=" in line)
        if (boot.get("gfx-disable-mt-rendering") != "0" or boot.get("gfx-enable-native-gfx-jobs") == "1"
                or any(int(boot.get(k, "0")) < 1 for k in ("job-worker-count", "background-job-worker-count"))):
            raise ValueError("Missing Duo render or job-worker settings")
        mixer = apk.read(data + "globalgamemanagers")
        if configure(mixer) != mixer:
            raise ValueError("Missing 48 kHz / 512-sample mixer profile")
        metadata = apk.read(data + "Managed/Metadata/global-metadata.dat")
        for method in (b"OpenDsController", b"EnsureRing", b"RequestIntoNativeArray", b"ManageHiddenCameras"):
            if method + b"\0" not in metadata:
                raise ValueError("Compiled minimap method missing: " + method.decode())
        if b"Java_dev_opends_OpenDsNative_blitRgbaFlipped\0" not in apk.read("lib/arm64-v8a/libopends.so"):
            raise ValueError("Missing native ARM64 map blitter")
        dex = [apk.read(n) for n in apk.namelist() if re.fullmatch(r"classes(?:\d+)?\.dex", n)]
        for flag in ("unitymain", "gfxdeviceworker", "jobworker"):
            argument = ("-platform-android-" + flag + "-affinity").encode() + b"\0"
            if not any(argument in part for part in dex):
                raise ValueError("Duo launcher scheduling is missing for " + flag)


if __name__ == "__main__":
    check(sys.argv[1])
    print("Packaged Duo map, render, scheduling and audio checks passed")
