#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build and run just the lower panel on a dedicated, local Android emulator."""
import argparse
import fcntl
import importlib.util
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
SDK = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or Path.home() / 'Android/sdk')
TOOLS = SDK / 'build-tools/36.0.0'
ANDROID = SDK / 'platforms/android-36/android.jar'
CACHE = Path(os.environ.get('XDG_CACHE_HOME', Path.home() / '.cache')) / 'opends-panel'
AVD = 'OpenDS_Panel'
SERIAL = 'emulator-5584'
ACTIVITY = 'dev.opends.preview/dev.opends.PanelPreview'
ADB = [SDK / 'platform-tools/adb', '-s', SERIAL]
FONTS = ROOT.parent / 'docs/fonts'
FILES = ['alagard.ttf', 'ALAGARD.txt', 'jersey-10.ttf', 'OFL.txt']


def run(*args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


def adb(*args):
    return subprocess.check_output([*ADB, *args], text=True, timeout=8).strip()


def ready():
    try:
        return adb('get-state') == 'device' and adb('shell', 'getprop', 'sys.boot_completed') == '1'
    except (subprocess.SubprocessError, OSError):
        return False


def check_avd():
    if adb('emu', 'avd', 'name').splitlines()[0] != AVD:
        raise SystemExit(f'{SERIAL} is not {AVD}. Choose a free emulator port before starting.')


def connect():
    devices = subprocess.check_output([ADB[0], 'devices'], text=True)
    if SERIAL not in devices:
        emulator = SDK / 'emulator/emulator'
        if AVD not in subprocess.check_output([emulator, '-list-avds'], text=True).splitlines():
            raise SystemExit(f'Create {AVD} first. See {HERE / "README.md"}')
        with (CACHE / 'emulator.log').open('w') as log:
            process = subprocess.Popen([emulator, '@'+AVD, '-port', SERIAL.split('-')[1], '-no-audio',
                '-no-boot-anim', '-no-snapshot', '-no-metrics', '-gpu', os.environ.get('OPENDS_GPU','swiftshader')],
                start_new_session=True, stdout=log, stderr=log)
        time.sleep(1)
        if process.poll() is not None:
            raise SystemExit(f'Emulator exited. See {CACHE / "emulator.log"}')
    run(*ADB, 'wait-for-device', timeout=100)
    check_avd()
    for _ in range(100):
        if ready():
            return
        time.sleep(1)
    raise SystemExit(f'Emulator failed to boot. See {CACHE / "emulator.log"}')


def sources():
    return sorted([*ROOT.glob('android/*.java'), *ROOT.glob('interop/*.java'), *HERE.glob('*.java'), *HERE.glob('reference/*.java')])


def assets(capture):
    files = {f'opends/{file}': FONTS / file for file in FILES}
    if capture:
        for name in ('map-once.txt', 'map-once.png', 'map-mask.png'):
            if name != 'map-mask.png' or (capture/name).exists():
                files[name] = capture / name
    return files


def helper(path):
    # Reload local build helpers when they change during a watch session.
    spec = importlib.util.spec_from_file_location(path.stem, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def build(capture, reference, textures, live=False):
    start = time.monotonic()
    check_avd()
    with tempfile.TemporaryDirectory(dir=CACHE) as out:
        work = Path(out)
        for name, source in assets(capture).items():
            target = work / 'assets' / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, target)
        dex = {}
        if reference:
            dex = helper(HERE/'reference/pack.py').reference_files(SDK, reference, work)
        if textures:
            helper(ROOT/'panel_art.py').stage(textures, work/'assets/opends/game')
        run('javac', '-proc:none', '--release', '11', '-cp', ANDROID, '-d', 'classes', *sources(), cwd=work)
        with zipfile.ZipFile(work / 'panel.jar', 'w') as jar:
            for path in (work / 'classes').rglob('*.class'):
                jar.write(path, path.relative_to(work / 'classes'))
        run(TOOLS/'d8', '--min-api', '29', '--lib', ANDROID, '--output', '.', 'panel.jar', cwd=work)
        run(TOOLS/'aapt2', 'link', '--manifest', HERE/'AndroidManifest.xml', '-I', ANDROID,
            '-A', 'assets', '-o', 'raw.apk', cwd=work)
        with zipfile.ZipFile(work / 'raw.apk','a') as apk:
            apk.write(work / 'classes.dex', 'classes.dex')
            if reference:
                for file, data in dex.items():
                    apk.writestr(file, data)
                apk.write(work/'libthor.so', 'lib/x86_64/libthor.so', compress_type=zipfile.ZIP_DEFLATED)
        run(TOOLS/'zipalign', '4', 'raw.apk', 'aligned.apk', cwd=work)
        key = CACHE/'preview.jks'
        if not key.exists():
            run('keytool', '-genkeypair', '-alias', 'preview', '-keyalg', 'RSA', '-validity', '3650',
                '-dname', 'CN=OpenDS Panel Preview', '-keystore', key, '-storepass', 'android', '-keypass', 'android')
        run(TOOLS/'apksigner', 'sign', '--ks', key, '--ks-pass', 'pass:android',
            '--out', 'panel.apk', 'aligned.apk', cwd=work)
        # A live session can start during the fixture compile. Serialize the
        # final replacement so a late fixture cannot steal Unity's display.
        with (CACHE/'live.lock').open('a') as lock:
            if not live:
                try:
                    fcntl.flock(lock,fcntl.LOCK_SH | fcntl.LOCK_NB)
                except BlockingIOError:
                    return False
            check_avd()
            run(*ADB, 'install', '-r', work/'panel.apk')
            run(*ADB, 'shell', 'am', 'start', '-S', '-W', '-n', ACTIVITY, *(["--ez","live","true"] if live else []))
    print(f'Panel refreshed in {time.monotonic()-start:.1f}s', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--live", action="store_true", help="Receive Linux Unity frames on the dedicated preview AVD")
    parser.add_argument('--watch', action='store_true', help='Refresh on source changes until the emulator closes')
    parser.add_argument('--capture', type=Path, help='Private directory containing map-once.png and map-once.txt')
    parser.add_argument('--reference', type=Path, help='Local reference APK for side-by-side visual tests')
    parser.add_argument('--textures', type=Path, help='Texture2D folder from your own game export')
    args = parser.parse_args()
    CACHE.mkdir(parents=True, exist_ok=True, mode=0o700)
    connect()
    expected = '2560x960' if args.reference else '1280x960'
    physical = adb('shell', 'wm', 'size').splitlines()[0].split()[-1]
    run(*ADB, 'shell', 'wm', 'size', 'reset' if physical == expected else expected)
    previous = None
    health = time.monotonic()
    while True:
        # The same AVD can host the live Unity bridge. Suspend fixture reloads
        # without tearing down the emulator owned by the systemd preview service.
        if args.watch and not args.live and (CACHE/'live.pid').is_file():
            try:
                os.kill(int((CACHE/'live.pid').read_text()),0)
                previous = None
                time.sleep(.4)
                continue
            except (ValueError,OSError):
                pass
        if time.monotonic()-health > 4:
            if not ready():
                return
            health = time.monotonic()
        files = [*sources(), HERE/'AndroidManifest.xml', *assets(args.capture).values()]
        if args.reference:
            files.extend([args.reference, HERE/'reference/fixture.c', HERE/'reference/pack.py'])
        if args.textures:
            art = ROOT/'panel_art.py'
            files.append(art)
            files.extend(args.textures / (name + '.png') for name in helper(art).PANELS)
        stamp = [(p, p.stat().st_mtime_ns if p.exists() else None) for p in files]
        if stamp != previous:
            if previous is None:
                check_avd()
                run(*ADB,'shell','wm','size','reset' if physical==expected else expected)
            previous = stamp
            try:
                if build(args.capture, args.reference, args.textures, args.live) is False:
                    previous = None
            except subprocess.CalledProcessError:
                if not args.watch:
                    raise
                print('Build failed. Save your changes to retry.', flush=True)
        if not args.watch:
            break
        time.sleep(.45)


if __name__ == '__main__':
    try:
        main()
    except KeyboardInterrupt:
        pass
