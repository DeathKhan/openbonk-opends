# SPDX-License-Identifier: GPL-3.0-or-later
"""Private local sources for Studio. No target can be supplied on the command line."""

import json
import os
from pathlib import Path
from functools import lru_cache
import re
import struct
import subprocess
import time
import threading
from datetime import datetime
from PIL import Image, ImageChops

STUDIO = Path(__file__).resolve().parents[1]
HOME = Path.home()
CACHE = Path(os.environ.get("XDG_CACHE_HOME", HOME / ".cache"))
BUILD = Path(
    os.environ.get(
        "OPENDS_BUILD", Path(os.environ.get("XDG_DATA_HOME", HOME / ".local/share")) / "opends-build"
    )
)
DATA = Path(os.environ.get("OPENDS_CAPTURES", BUILD))
OUT = CACHE / "opends-studio"
ADB = (
    Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or HOME / "Android/sdk")
    / "platform-tools/adb"
)
PANEL = "dev.opends.preview/dev.opends.PanelPreview"
AVDS = {"panel": ("emulator-5584", "OpenDS_Panel"), "android": ("emulator-5586", "OpenDS_Studio")}
# Commands are preview-only key events. @ targets are located by accessible name, never a fixed coordinate.
SCENES = {
    "Title": ("N",),
    "Leaderboard": ("N", "@Leaderboard"),
    "Characters": ("N", "@PLAY"),
    "Stage": ("S",),
    "Unlocks": ("N", "@UNLOCKS"),
    "Quests": ("N", "@Quest progress"),
    "Map": ("M",),
    "Boss": ("M", "B"),
    "Route": ("M", "R"),
    "Run": ("M", "V"),
    "Gear": ("M", "G"),
    "Pause": ("M", "P"),
    "Upgrade": ("M", "C"),
    "Banish": ("M", "C", "C"),
    "Merchant": ("M", "C", "C", "C"),
    "Chest": ("M", "O"),
    "Reward": ("M", "C", "C", "C", "C"),
    "Report": ("M", "E"),
    "History": ("M", "J"),
}
# Omit missing comparisons instead of showing an unrelated menu.
ARCHIVE = {
    "Title": ("lab-menu-t", "opends-first-menu", "lab-menu"),
    "Progressed": (None, "flowp-title", None),
    "Characters": ("lab-character-t", "menu6-fox", "lab-character"),
    "Stage": (None, "flowp-stage", "lab-stage"),
    "Unlocks": (None, "menu6-unlock", None),
    "Map": (None, "opends-live-map", None),
    "Boss": (None, "combat-forest-dots", None),
    "Route": (None, "opends-live-route", None),
    "Pause": (None, "opends-live-pause", None),
    "Run": (None, "opends-live-stats", None),
    "Gear": (None, "opends-live-gear", None),
    "Upgrade": (None, "handoff-offers", None),
}
PANES = ("reference-top", "opends-top", "reference-bottom", "opends-bottom")


def command(args, timeout=6):
    try:
        return subprocess.check_output(args, timeout=timeout, stderr=subprocess.PIPE)
    except subprocess.CalledProcessError as error:
        raise RuntimeError(error.stderr.decode(errors="replace").strip() or "Command failed") from error


def adb(mode, *args):
    serial, name = AVDS["android" if mode == "android" else "panel"]
    target = [ADB, "-s", serial]
    # Retry a transient emulator console failure, never an input command.
    for attempt in range(2):
        try:
            identity = command([*target, "emu", "avd", "name"], 3).splitlines()[:1]
            break
        except (RuntimeError, subprocess.TimeoutExpired):
            if attempt:
                raise
            time.sleep(0.15)
    if identity != [name.encode()]:
        raise RuntimeError(f"Expected {name} on {serial}. No input sent.")
    return command([*target, *map(str, args)])


def state():
    raw = adb("panel", "shell", "dumpsys", "activity", PANEL, "opends-state").decode()
    for line in raw.splitlines():
        if line.strip().startswith("OPENDS_STATE "):
            return json.loads(line.split("OPENDS_STATE ", 1)[1])
    raise RuntimeError("Waiting for the panel preview")


def scene_of(s):
    if s.get("detail") == 10:
        return "Leaderboard"
    scene = s.get("scene", "")
    if s.get("live"):
        if scene.startswith(("No translation", "Missing localization")):
            return "Encounter"
        return {
            "Megabonk": "Title",
            "Character": "Characters",
            "Stage and tier": "Stage",
            "Level up": "Upgrade",
            "Paused": "Pause",
        }.get(scene, scene or "Map")
    if scene == "TITLE" and s.get("reference") == 12:
        return "Quests"
    if scene:
        return {
            "HEROES": "Characters",
            "OFFERS": "Upgrade",
            "CHEST": "Reward",
            "CLOSED": "Chest",
            "OPENING": "Chest",
            "REPORT": "Report",
        }.get(scene, scene.title())
    if s.get("page") == 0 and s.get("combatScene", 0) > 0:
        return "Boss"
    if s.get("page", -1) >= 0:
        return {0: "Map", 1: "Route", 2: "Run", 3: "Gear", 4: "History"}.get(s["page"], "Panel")
    return {3: "Pause", 6: "Upgrade", 9: "Stage"}.get(s.get("reference"), "Panel")


def preset(name):
    initial = state()
    if initial.get("live") or not initial["focused"]:
        raise RuntimeError("Scene shortcuts require the focused preview")
    for action in SCENES[name]:
        if not action.startswith("@"):
            adb("panel", "shell", "input", "keyevent", "KEYCODE_" + action)
            continue
        for _ in range(20):
            matches = [b for b in state()["buttons"] if b["label"] == action[1:] and b["enabled"]]
            if len(matches) == 1:
                x, y, r, b = matches[0]["bounds"]
                adb("panel", "shell", "input", "tap", (x + r) // 2, (y + b) // 2)
                break
            time.sleep(0.06)
        else:
            raise RuntimeError(f"{action[1:]} is unavailable")


def screencap(mode, display=None):
    data = adb(mode, "exec-out", "screencap", *(["-d", display] if display is not None else []))
    if len(data) < 16:
        raise RuntimeError("No Android display frame")
    w, h, fmt = struct.unpack("<III", data[:12])
    if fmt not in (1, 2) or len(data) != 16 + 4 * w * h:
        raise RuntimeError("Unsupported Android capture format")
    return Image.frombytes("RGB", (w, h), data[16:], "raw", "RGBX")


def split(image):
    if image.width * 3 >= image.height * 7:
        mid = image.width // 2
        return image.crop((0, 0, mid, image.height)), image.crop((mid, 0, image.width, image.height))
    return None, image


def picture(path):
    if not path or not path.is_file():
        return None
    with Image.open(path) as image:
        return image.convert("RGB")


@lru_cache(maxsize=8)
def static_picture(path, mtime):
    return picture(path)


def archive(scene):
    older, newer, lower = ARCHIVE.get(scene, (None, None, None))
    names = [older, newer and newer + "-top", lower, newer and newer + "-bottom"]
    paths = [DATA / (name + ".png") if name else None for name in names]
    return [
        static_picture(path, path.stat().st_mtime_ns) if path and path.is_file() else None for path in paths
    ]


_xlock = threading.Lock()


def linux_window():
    # Verify a local, separate X server and exact player window before forwarding input.
    from Xlib import display

    info = json.loads((OUT / "linux-window.json").read_text())
    server = info["display"]
    if (
        not re.fullmatch(r":[0-9]+(?:\.0)?", server)
        or server.split(".")[0] == os.getenv("DISPLAY", "").split(".")[0]
    ):
        raise RuntimeError("Expected a separate local player display")
    with _xlock:
        original = os.environ.get("XAUTHORITY")
        try:
            os.environ["XAUTHORITY"] = str(info.get("xauthority", OUT / "linux.Xauthority"))
            conn = display.Display(server)
        finally:
            if original is None:
                os.environ.pop("XAUTHORITY", None)
            else:
                os.environ["XAUTHORITY"] = original
    conn.studio_auth = str(info.get("xauthority", OUT / "linux.Xauthority"))
    try:
        win = conn.create_resource_object("window", int(info["window"]))
        prop = win.get_full_property(conn.intern_atom("_NET_WM_PID"), 0)
        if not prop or int(prop.value[0]) != int(info["pid"]):
            raise RuntimeError("Waiting for the Unity window")
        return conn, win
    except Exception:
        conn.close()
        raise


def linux_frame():
    from Xlib import X

    conn, win = linux_window()
    try:
        g = win.get_geometry()
        raw = win.get_image(0, 0, g.width, g.height, X.ZPixmap, 0xFFFFFFFF)
        return Image.frombytes("RGB", (g.width, g.height), raw.data, "raw", "BGRX")
    finally:
        conn.close()


def xinput(*args):
    conn, win = linux_window()
    try:
        window = str(win.id)
        env = dict(os.environ, DISPLAY=conn.get_display_name(), XAUTHORITY=conn.studio_auth)
        subprocess.run(
            ["xdotool", "windowfocus", window, *[window if a == "%id" else str(a) for a in args]],
            env=env,
            timeout=2,
            check=True,
            stderr=subprocess.PIPE,
        )
    finally:
        conn.close()


def capture(mode):
    if mode == "panel":
        s = state()
        if not s["focused"]:
            raise RuntimeError("Waiting for the panel to regain focus")
        if s.get("live"):
            raise RuntimeError("Unity is using the panel. Select Live Unity to attach.")
        pair = split(screencap(mode))
        scene = scene_of(s)
        images = archive(scene)
        images[2:] = pair
        return scene, images, s
    if mode == "live":
        s = state()
        if not s.get("live"):
            raise RuntimeError("Waiting for the live Unity panel")
        return scene_of(s), [None, linux_frame(), None, screencap(mode)], s
    if mode == "android":
        path = BUILD / "studio-android/display-sf-id"
        lower = path.read_text().strip() if path.is_file() else ""
        return (
            "Android",
            [None, screencap(mode), None, screencap(mode, lower) if lower.isdigit() else None],
            {},
        )
    raise ValueError(mode)


def difference(a, b):
    if a is None or b is None or a.size != b.size:
        return None
    return ImageChops.difference(a, b).point(lambda i: min(255, i * 3))


def save(scene, images, state, mode):
    if not any(images):
        raise ValueError("No frame to capture")
    folder = OUT / "captures" / datetime.now().strftime("%Y%m%d-%H%M%S-%f")
    folder.mkdir(parents=True, mode=0o700)
    for name, image in zip(PANES, images):
        if image is not None:
            image.save(folder / (name + ".png"))
    (folder / "capture.json").write_text(
        json.dumps(dict(scene=scene, source=mode, state=state), ensure_ascii=False, indent=2)
    )
    return folder


def load(folder):
    info = json.loads((folder / "capture.json").read_text())
    return info["scene"], [picture(folder / (name + ".png")) for name in PANES], info


def traces(folder):
    for logfile in sorted(folder.glob("*.jsonl")):
        for line in logfile.read_text().splitlines():
            entry = json.loads(line)
            image = folder / f"{logfile.stem}-{entry['step']:02}.png"
            if image.is_file():
                yield logfile.stem, entry, image


def report(folder):
    from html import escape

    scene, images, info = load(folder)
    reference = "Before" if "baseline" in info.get("state", {}) else "OpenBonkDS"
    body = ""
    for i, level in enumerate(("Upper", "Lower")):
        a, b = images[2 * i : 2 * i + 2]
        diff = difference(a, b)
        if diff:
            diff.save(folder / (level + "-difference.png"))
        for image, name in zip((a, b, diff), (*PANES[2 * i : 2 * i + 2], level + "-difference")):
            body += "<section>" + level
            body += (
                f'<img src="{name}.png" alt="{name}">' if image else "<p>No matching capture</p>"
            ) + "</section>"
    output = folder / "comparison.html"
    output.write_text(f"""<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>OpenDS Studio · {escape(scene)}</title>
<style>body{{color:#e9efed;background:#15191b;font:16px system-ui;margin:3vw}}
main{{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:1vw}}img{{display:block;width:100%;margin-top:8px}}
section{{padding:10px;background:#22282a}}summary{{padding:16px 0;cursor:pointer}}pre{{white-space:pre-wrap}}</style>
<h1>{escape(scene)}</h1><p>{escape(info["source"])} · {escape(folder.name)}</p>
<main><h2>{reference}</h2><h2>OpenDS</h2><h2>Difference ×3</h2>{body}</main>
<details><summary>Captured state</summary><pre>{escape(json.dumps(info, ensure_ascii=False, indent=2))}</pre></details>""")
    return output


def check_presets():
    """Drive the actual preview keyboard and tap paths and check the resulting page."""
    initial = state()
    if initial.get("live") or not initial.get("focused") or initial.get("reference", -1) < 0:
        raise RuntimeError("Start the paired panel preview before checking scene shortcuts")
    start = scene_of(initial)
    try:
        for name in SCENES:
            preset(name)
            deadline = time.monotonic() + 2
            while True:
                current = state()
                if current.get("live") or current["pid"] != initial["pid"] or not current.get("focused"):
                    raise RuntimeError("The focused preview changed during the check.")
                if scene_of(current) == name:
                    print(f"{name} opened", flush=True)
                    break
                if time.monotonic() >= deadline:
                    raise RuntimeError(f"Expected {name}, got {scene_of(current)}")
                time.sleep(0.07)
        print(f"All {len(SCENES)} panel presets opened.")
    finally:
        if start in SCENES and state().get("pid") == initial["pid"]:
            preset(start)
