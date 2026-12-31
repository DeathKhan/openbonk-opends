# SPDX-License-Identifier: GPL-3.0-or-later
"""Full OpenDS Android player. Never use an implicit or physical adb target."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
BASE = Path(os.getenv("OPENDS_BUILD_HOME", Path.home() / ".local/share/opends-build"))
HOME = BASE / "studio-android"
SDK = Path(os.getenv("ANDROID_HOME", Path.home() / "Android/sdk"))
ADB = SDK / "platform-tools/adb"
AVD = "OpenDS_Studio"
SERIAL = "emulator-5586"
PKG = "dev.opends.megabonk.studio"
COMPONENT = PKG + "/com.megabonk.launcher.SplitDataLauncher"
DISPLAY = "Emulator 2D Display"
# VirtualDisplay flags PUBLIC | PRESENTATION | OWN_CONTENT_ONLY.
# Android's default secondary taskbar otherwise obscures the panel footer.
MULTI = ("1", "1280", "960", "320", "11")


def adb(*args, check=True, timeout=30):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True,
                          check=check, timeout=timeout).stdout.strip()


def identity():
    name = adb("emu", "avd", "name", check=False, timeout=5).splitlines()
    if name and name[0].strip() != AVD:
        raise SystemExit(f"{SERIAL} belongs to another AVD. Leaving it untouched.")
    return bool(name)


def wait_for(fn, timeout, message):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        value = fn()
        if value:
            return value
        time.sleep(.5)
    raise SystemExit(message)


def boot():
    if not identity():
        env = {**os.environ, "ANDROID_HOME": str(SDK)}
        avd_home = Path(os.getenv("ANDROID_AVD_HOME", Path.home() / ".android/avd"))
        config = avd_home / (AVD + ".avd/config.ini")
        if not config.exists():
            subprocess.run([SDK / "cmdline-tools/latest/bin/avdmanager", "create", "avd",
                            "-n", AVD, "-k", "system-images;android-35;default;x86_64",
                            "-d", "pixel_5"], input="no\n", text=True, env=env, check=True)
            values = {"disk.dataPartition.size":"8G", "hw.lcd.density":"320",
                      "hw.lcd.height":"1080", "hw.lcd.width":"1920", "hw.gpu.enabled":"yes",
                      "hw.keyboard":"yes", "hw.ramSize":"4G", "hw.cpu.ncore":"4",
                      "showDeviceFrame":"no"}
            lines = [s for s in config.read_text().splitlines() if s.partition("=")[0].strip() not in values]
            config.write_text("\n".join(lines + [f"{k}={v}" for k,v in values.items()]) + "\n")
        with (HOME / "emulator.log").open("ab") as log:
            subprocess.Popen([SDK / "emulator/emulator", "-avd", AVD, "-port", "5586",
                              "-no-snapshot", "-no-audio", "-no-boot-anim", "-no-window",
                              "-gpu", "swiftshader", "-feature", "-Vulkan",
                              "-multidisplay", ",".join(MULTI)], env=env, stdin=subprocess.DEVNULL,
                             stdout=log, stderr=log, start_new_session=True)
        wait_for(identity, 30, f"Check {HOME}/emulator.log")
    wait_for(lambda: adb("shell","getprop","sys.boot_completed",check=False)=="1",
             150, "Emulator boot timed out")
    if not identity() or adb("shell","getprop","ro.product.cpu.abi") != "x86_64":
        raise SystemExit("Refusing unexpected Android target")
    adb("shell", "settings put system screen_off_timeout 2147483647; "
        "settings put global stay_on_while_plugged_in 7; "
        "settings put secure immersive_mode_confirmations confirmed; input keyevent 224; wm dismiss-keyguard")


def displays():
    # DisplayManager can return a transient failure while hotplugging.
    # Empty output must never count as a successful detach.
    for _ in range(12):
        info = adb("shell","cmd","display","get-displays",check=False)
        if "Display id 0:" in info:
            return info
        time.sleep(.25)
    raise SystemExit("Android DisplayManager did not recover after hotplug")


def find_panel():
    match = re.search(r'^Display id (\d+): DisplayInfo\{"Emulator 2D Display".*FLAG_PRESENTATION.*real 1280 x 960,',
                      displays(), re.M)
    if not match:
        return False
    sf = re.search(r'^Display (\d+) \(virtual, "Emulator 2D Display"\)', adb("shell","dumpsys","SurfaceFlinger",check=False), re.M)
    if not sf:
        return False
    for key, value in (("display-id",match[1]),("display-sf-id",sf[1])):
        tmp = HOME / (key+".tmp")
        tmp.write_text(value+"\n")
        tmp.replace(HOME/key)
    return True


def panel(on):
    if not identity():
        raise SystemExit("The dedicated emulator is unavailable")
    if not on:
        if DISPLAY in displays():
            adb("emu","multidisplay","del","1")
        wait_for(lambda: DISPLAY not in displays(), 15, "Panel stayed connected")
        for key in ("display-id","display-sf-id"):
            (HOME/key).unlink(missing_ok=True)
        return
    if not find_panel():
        adb("emu","multidisplay","add",*MULTI)
    wait_for(find_panel, 35, "Expected a 1280×960 secondary presentation")


def digest(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f,"sha256").hexdigest()


def install():
    apk = HOME / "player.apk"
    obb = Path(os.getenv("OPENDS_STUDIO_OBB", BASE/"game-output/research/canonical/final.obb"))
    expected = HOME/"gradle/unityLibrary/src/main/java/com/megabonk/launcher/SplitExpectedData.java"
    data_hash = digest(obb) if obb.is_file() else None
    if data_hash not in re.findall(r'"([0-9a-f]{64})"',expected.read_text()):
        raise SystemExit("No matching prepared game data. Set OPENDS_STUDIO_OBB to this build's OBB.")
    if not identity():
        raise SystemExit("The dedicated emulator is unavailable")
    aapt = BASE / "unity/Editor/Data/PlaybackEngines/AndroidPlayer/SDK/build-tools/34.0.0/aapt"
    package = subprocess.check_output([aapt,"dump","badging",apk],text=True).splitlines()[0]
    info = re.match(r"package: name='([^']+)' versionCode='(\d+)'",package)
    if not info or info[1] != PKG:
        raise SystemExit("Refusing a package other than the Studio player")
    version = digest(apk)
    installed = HOME/"installed"
    if not installed.exists() or installed.read_text()!=version or not adb("shell","pm","path",PKG,check=False).startswith("package:"):
        result = adb("install","-r",str(apk),timeout=100)
        if "Success" not in result:
            raise SystemExit(result)
        installed.write_text(version)
    folder = f"/sdcard/Android/obb/{PKG}"
    destination = f"{folder}/main.{info[2]}.{PKG}.obb"
    if not adb("shell","sha256sum",destination,check=False).startswith(data_hash):
        adb("shell","mkdir","-p",folder)
        adb("push",str(obb),destination+".partial",timeout=120)
        if not adb("shell","sha256sum",destination+".partial").startswith(data_hash):
            raise SystemExit("Emulator game data verification failed")
        adb("shell","mv",destination+".partial",destination)


def controls():
    xml = adb("exec-out","uiautomator","dump","/dev/tty",check=False)
    if "<hierarchy" not in xml or "</hierarchy>" not in xml:
        return {}
    root = ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>")+12])
    # The resolution selector also has a "Game" choice. Prefer the top tab.
    items = {}
    for n in root.iter("node"):
        if n.get("package")==PKG and n.get("enabled")=="true" and n.get("text"):
            items.setdefault(n.get("text").removeprefix("▶").strip(), n)
    return items


def click(items, *labels):
    button = next((items[k] for k in labels if k in items),None)
    if button is None:
        raise SystemExit(f"Missing launcher control {labels}. Inspect the Studio emulator.")
    x,y,r,b = map(int,re.findall(r"\d+",button.get("bounds")))
    adb("shell","input","tap",str((x+r)//2),str((y+b)//2))


def launch():
    if re.search(r"topResumedActivity=.*dev\.opends\.megabonk\.studio/com\.megabonk\.launcher\.OpenBonkGameActivity", adb("shell","dumpsys","activity","activities")):
        print("OpenDS is already running")
        return
    adb("shell","am","start","-W","-n",COMPONENT)
    # Use the same opt-in display selector a player sees. Never relax production discovery.
    click(wait_for(controls,16,"No Android launcher controls"),"Settings","Ajustes","Configuración")
    items = controls()
    if DISPLAY not in items:
        click(items,"Auto","Single screen","Display disconnected","Automática","Una pantalla","Pantalla desconectada")
        click(controls(),DISPLAY)
    click(controls(),"Game","Juego")
    click(wait_for(lambda: (c if ("Play" in (c:=controls()) or "Jugar" in c) else None),
                   20,"Game files are not ready"),"Play","Jugar")
    wait_for(lambda: "com.megabonk.launcher.OpenBonkGameActivity" in adb("shell","dumpsys","activity","activities"),
             25,"Unity activity failed to launch")
    print(f"OpenDS on {SERIAL}. A fresh player may show its photosensitivity warning.")


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode",nargs="?",choices=["run","build","boot","attach","detach","launch"],default="run")
    parser.add_argument("--rebuild",action="store_true",help="Force a fresh Unity export")
    args=parser.parse_args()
    HOME.mkdir(parents=True,exist_ok=True)
    if args.mode in ("run","build","launch"):
        subprocess.run([HERE/"build.sh"]+(["--rebuild"] if args.rebuild else []),check=True)
        if args.mode=="build": return
    if args.mode in ("attach","detach"):
        panel(args.mode=="attach")
        return
    boot()
    panel(True)
    if args.mode!="boot":
        install()
        launch()


if __name__=="__main__":
    main()
