#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build a personal ARM64 DroidDeck installer and verify every supported Steam import."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import runpy
import shutil
import subprocess
import sys
import tempfile
import zipfile

from check import check_notices, identity
from check_menu_runtime import check as check_menu

ROOT = Path(__file__).resolve().parents[2]
RELEASE = ROOT / "opends/release"
LOCAL = ROOT / "opends/local"
TOOLS = ROOT / "tools"


def command(*args, env):
    subprocess.run([str(arg) for arg in args], cwd=ROOT, env=env, check=True)


def require_file(path):
    if not path.is_file():
        raise ValueError(f"File missing: {path}")
    return path


def game_platform(game):
    addressables = game / "Megabonk_Data/StreamingAssets/aa"
    matches = [platform for platform, directory in (("linux", "StandaloneLinux64"), ("windows", "StandaloneWindows64"))
               if (addressables / directory).is_dir()]
    if len(matches) != 1:
        raise ValueError("Select one complete Linux or Windows Megabonk installation.")
    return matches[0]


def check_launcher(apk):
    with zipfile.ZipFile(apk) as archive:
        check_notices(archive)
        check_menu(archive.read("assets/bin/Data/Managed/Metadata/global-metadata.dat"))
        dex = [archive.read(name) for name in archive.namelist() if name.endswith(".dex")]
        required = (b"Lcom/megabonk/launcher/LauncherDiagnosticGenerator;", b"com.droiddeck.launcher.documents",
                    b"Install from DroidDeck", b"Queue Megabonk ZIP", b"Import prepared Android data",
                    b"Sync DroidDeck saves")
        if any(not any(marker in part for part in dex) for marker in required):
            raise ValueError("The packaged launcher is missing a DroidDeck, save or manual import action.")


def make(args):
    os.umask(0o077)
    out = args.output.expanduser().absolute()
    if out.exists() or out.is_symlink() or not out.parent.is_dir():
        raise ValueError("Choose a new output directory inside an existing directory.")
    out = out.parent.resolve() / out.name
    for item in (ROOT, args.game, args.windows_game, args.converter, args.player, args.programs,
                 args.keystore, args.password_file):
        if item and (out.is_relative_to(item) or item.is_relative_to(out)):
            raise ValueError("Keep the output directory separate from the checkout, inputs and signing key.")
    if bool(args.keystore) != bool(args.alias) or (args.password_file and not args.keystore):
        raise ValueError("Supply the keystore and key alias together when signing.")
    if args.keystore:
        require_file(args.keystore)
    if args.password_file:
        require_file(args.password_file)
    env = dict(os.environ, OPENDS_PYTHON=sys.executable)
    android = args.unity.parent / "Data/PlaybackEngines/AndroidPlayer"
    sdk = Path(env.get("ANDROID_HOME") or env.get("ANDROID_SDK_ROOT") or Path.home() / "Android/sdk")
    bt = Path(env.get("OPENDS_BUILD_TOOLS", sdk / "build-tools/36.0.0"))
    jdk = Path(env.get("OPENDS_GRADLE_JDK") or env.get("JAVA_HOME") or android / "OpenJDK")
    env.update(ANDROID_HOME=str(sdk), OPENDS_UNITY_ANDROID=str(android), OPENDS_GRADLE_JDK=str(jdk))
    require_file(args.unity)
    require_file(args.json_jar)
    for tool in (jdk / "bin/java", jdk / "bin/javac", bt / "aapt", bt / "zipalign", bt / "apksigner",
                 sdk / "platforms/android-36/android.jar"):
        require_file(tool)
    if not shutil.which("rsync"):
        raise ValueError("Install rsync to assemble the Android project.")
    if args.converter and (args.game or args.windows_game or args.assetripper or args.gradle_online):
        raise ValueError("Choose a fresh Steam conversion or reuse an existing conversion.")
    if not args.converter and not all((args.game, args.assetripper)):
        raise ValueError("Supply --game and --assetripper for a fresh conversion.")
    converter = args.converter or out / "converter"
    dual = (converter / "dual-launcher").exists() if args.converter else bool(args.windows_game)
    gradle = converter / ("dual-launcher/gradle" if dual else "research/launcher/gradle")
    data = gradle / "unityLibrary/src/main/assets/openbonk-diagnostic"
    if args.converter:
        primary = json.loads(require_file(data / "localization-plan.json").read_bytes()).get("platform")
        if primary not in ("linux", "windows") or dual != (data / "dual-platform").is_file():
            raise ValueError("The converter export does not match its Steam platform.")
    else:
        primary = game_platform(args.game)
    if dual and (primary != "linux" or (args.windows_game and game_platform(args.windows_game) != "windows")):
        raise ValueError("A two-platform build requires a Linux --game and a Windows --windows-game.")
    convert = ["bash", LOCAL / "source-converter.sh", "--game", args.game, "--platform", primary,
               "--assetripper", args.assetripper, "--unity", args.unity, "--json-jar", args.json_jar,
               "--application-id", "dev.opends.conversionresearch"]
    if args.windows_game:
        convert.extend(["--windows-game", args.windows_game])
    if args.gradle_online:
        convert.append("--gradle-online")
    player = args.player or gradle
    reference = converter / "research/canonical/final.obb"
    package = converter / "steam/build/workspace/Library/PackageCache/com.unity.postprocessing@3.4.0"
    imports = {primary: converter / "research/steam.zip"}
    if dual:
        imports["windows"] = converter / "windows-research/steam.zip"
    inputs = [reference, *imports.values(), converter / "research/native/libopenbonk_texture.so",
              data / "localization-plan.json"]
    if dual:
        inputs.append(data / "dual-platform")
    metadata = player / "unityLibrary/src/main/assets/bin/Data/Managed/Metadata/global-metadata.dat"
    if args.converter:
        for source in inputs:
            require_file(source)
    if args.converter or args.player:
        command(sys.executable, RELEASE / "check_menu_runtime.py", require_file(metadata), env=env)
    if args.programs:
        require_file(args.programs / "postprocess-study")
    if not args.converter:
        command(*convert, "--output", out, "--check", env=env)
    if args.check:
        print("Inputs checked. No package was created.")
        return

    out.mkdir(mode=0o700)
    if not args.converter:
        # The Unity workspace copies this checkout's staged Android and C# integration.
        command("bash", ROOT / "opends/stage.sh", env=env)
        command(*convert, "--output", converter, env=env)
    for source in inputs:
        require_file(source)
    command(sys.executable, RELEASE / "check_menu_runtime.py", require_file(metadata), env=env)
    programs = args.programs or out / "engine/bundles"
    if not args.programs:
        command(sys.executable, TOOLS / "build-independent-postprocess-study.py", "--unity", args.unity,
                "--package", package, "--output", out / "engine", "--vulkan-pretransform",
                "--include-compute", "--verify-pinned", env=env)
    command("bash", RELEASE / "prepared.sh", player, out / "player", args.version_code,
            args.version_name, "--duo-rendering", env=env)
    command("bash", LOCAL / "droiddeck.sh", out / "player/gradle", gradle, out / "installer",
            "--unity-programs", programs, reference, "--steam-scenes", reference, converter, env=env)
    unsigned = out / "installer/OpenDS-DroidDeck-personal-unsigned.apk"
    result = unsigned.with_name("OpenBonk-OpenDS-personal.apk") if args.keystore else unsigned
    with tempfile.TemporaryDirectory(prefix=".verify-", dir=result.parent) as scratch:
        staging = Path(scratch)
        apk = staging / result.name if args.keystore else unsigned
        if args.keystore:
            signing = ["--ks", args.keystore, "--ks-key-alias", args.alias]
            if args.password_file:
                signing.extend(["--ks-pass", "file:" + str(args.password_file)])
            command(bt / "apksigner", "sign", *signing, "--out", apk, unsigned, env=env)
            command(bt / "apksigner", "verify", apk, env=env)
            if env.get("OPENDS_RELEASE_CERT_SHA256"):
                verify_signer = runpy.run_path(str(TOOLS / "update-android-manifest.py"))["verify_release_signer"]
                verify_signer(apk, bt / "apksigner", None)
        command(bt / "zipalign", "-c", "-P", "16", "4", apk, env=env)
        badging = subprocess.check_output([bt / "aapt", "dump", "badging", apk], text=True, env=env)
        identity(badging, json.loads((ROOT / "updates/android.json").read_text()),
                 version=(args.version_code, args.version_name))
        check_launcher(apk)
        command(sys.executable, RELEASE / "check_duo_profile.py", apk, env=env)
        report = result.parent / "build-paths.json"
        command(sys.executable, TOOLS / "audit-apk-local-data.py", apk, report, "--droiddeck-templates", env=env)
        inventory = json.loads(report.read_text())
        if inventory["matches"] or inventory["incomplete"] or inventory["nested_archives"] < len(imports):
            raise ValueError("Build paths remain or a converter archive was not fully checked. See " + str(report))
        depot_args = [item for platform, archive in imports.items() for item in ("--" + platform + "-zip", archive)]
        command(sys.executable, TOOLS / "check-dual-research-launcher.py", "--apk", apk,
                *depot_args,
                "--expected-obb", reference, "--host-library", converter / "research/native/libopenbonk_texture.so",
                "--json-jar", args.json_jar, "--java-home", jdk, "--workdir", out, env=env)
        with apk.open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        receipt = staging / (result.name + ".sha256")
        receipt.write_text(f"{digest}  {result.name}\n", encoding="ascii")
        if args.keystore:
            signature = apk.with_suffix(".apk.idsig")
            if signature.is_file():
                signature.replace(result.with_suffix(".apk.idsig"))
            apk.replace(result)
        receipt.replace(result.parent / receipt.name)
    print(f"Verified {', '.join(imports)} import. {'Signed' if args.keystore else 'Unsigned'} personal APK: {result}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    def path(value):
        return Path(value).expanduser().resolve()

    parser.add_argument("--output", type=Path, required=True)
    for arg in ("unity", "json-jar"):
        parser.add_argument("--" + arg, type=path, required=True)
    for arg, description in (("game", "compatible Linux or Windows Steam game folder"),
                             ("windows-game", "optional second Steam installation for a two-platform build"),
                             ("assetripper", "AssetRipper 2.0.0 executable"),
                             ("converter", "reuse a completed conversion directory"),
                             ("player", "matching, freshly compiled OpenDS Gradle export"),
                             ("programs", "reuse independently built Unity post-processing bundles"),
                             ("keystore", "sign the local installer with this existing Android keystore"),
                             ("password-file", "optional keystore password file for unattended signing")):
        parser.add_argument("--" + arg, type=path, help=description)
    parser.add_argument("--alias", help="existing signing key alias")
    parser.add_argument("--version-code", type=int, default=15)
    parser.add_argument("--version-name", default="0.1.0-alpha.15.personal")
    parser.add_argument("--gradle-online", action="store_true", help="allow the converter's Gradle dependency download")
    parser.add_argument("--check", action="store_true", help="check prerequisites without creating an output")
    args = parser.parse_args()
    try:
        make(args)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
