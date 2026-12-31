#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise both run-setup selectors in a disposable, initially locked Studio profile."""
import io
import json
import os
import subprocess
import time
import numpy as np
from PIL import Image
from check_game import flow, panel, tap, wait, support, upper, upper_control, setup_controls, HERE


def open_character():
    end = time.monotonic() + 45
    last_click = 0
    while time.monotonic() < end:
        try:
            state = flow.state()
            # The Android process can still display the last Studio session
            # while the new Unity player is loading. Consult the live window.
            controls, _ = setup_controls()
        except (RuntimeError, subprocess.CalledProcessError):
            time.sleep(.2)
            continue
        if "warning" in controls:
            if controls["warning"][2] and time.monotonic()-last_click > .5:
                upper_control("warning")
                last_click = time.monotonic()
        elif state["scene"] == "Character" and "hero/Fox" in controls and state["drawnSetup"]:
            return
        elif state["scene"] == "Megabonk" and time.monotonic()-last_click > .7:
            play = next((b for b in state["buttons"] if b["enabled"] and b["label"].casefold() == "play"), None)
            if play and state["drawnSetup"]:
                flow.perform(flow.normalized(play["label"]),state)
                last_click = time.monotonic()
        time.sleep(.12)
    raise RuntimeError("Expected the live upper character picker")


def no_lower_choice(scene):
    before = support(scene)
    panel.adb("shell", "input", "tap", "650", "450")
    panel.adb("shell", "input", "gamepad", "keyevent", "22", "96")
    time.sleep(.25)
    after = support(scene)
    if before["count"] != after["count"]:
        raise RuntimeError(f"The lower {scene} details submitted a command")


def layout(duo=True):
    output = subprocess.check_output([HERE / "scenario.sh", "setup-controls"], text=True)
    lines = [line.split("\t") for line in output.splitlines()]
    width, height, active, divider = map(int, next(row[1:] for row in lines if row[0] == "layout"))
    if bool(active) != duo or (duo and abs(divider/width - .44) > .015) or (not duo and divider != 0):
        raise RuntimeError(f"Unexpected native menu or camera viewport {width, height, active, divider}")
    if duo and ["native-cursor", "0"] not in lines:
        raise RuntimeError("The native cursor is still drawing over the upper picker")
    bounds = {}
    for row in lines:
        if row[0] != "bounds": continue
        a,b,c,d = map(int,row[2:])
        # The previous-track arrow is a mirrored native button.
        bounds[row[1]] = (min(a,c), min(b,d), max(a,c), max(b,d))
    if duo:
        for row in lines:
            if row[0] != "control" or row[4] != "1": continue
            left, top, right, bottom = bounds[row[1]]
            if left < -2 or right > divider+2 or right <= left:
                raise RuntimeError(f"{row[1]} crosses the preview: {bounds[row[1]]}")
    return bounds


def focus_is(name):
    end = time.monotonic()+3
    while time.monotonic() < end:
        item = setup_controls()[0].get(name)
        if item and item[4]: return
        time.sleep(.06)
    raise RuntimeError("Expected restored upper focus on " + name)


def check_focus_fill(selected, previous):
    focus_is(selected)
    bounds = layout()
    window = json.loads((panel.CACHE.parent / "opends-studio/linux-window.json").read_text())
    env = dict(os.environ, DISPLAY=window["display"], XAUTHORITY=window["xauthority"])
    raw = subprocess.check_output(["magick", "import", "-window", "root", "png:-"], env=env, timeout=5)
    pixels = np.asarray(Image.open(io.BytesIO(raw)).convert("RGB"), dtype=int)
    for name in (selected, previous):
        left, top, right, bottom = bounds[name]
        inside = pixels[top+3:bottom-3, left+3:right-3]
        coverage = (np.abs(inside - [54,134,121]).max(axis=2) <= 3).mean()
        if (coverage > .08) != (name == selected):
            raise RuntimeError(f"{name} focus background covered {coverage:.1%} with {selected} focused")


def main():
    panel.check_avd()
    panel.adb("shell", "settings", "put", "system", "sound_effects_enabled", "0")
    open_character()
    support("Character", ("Fox", "Firestaff"))
    footprint = layout()["confirm"]
    no_lower_choice("Character")
    upper_control("hat")
    upper_control("hat-back")
    focus_is("hat")
    upper_control("hero/Calcium")
    support("Character", ("Locked",))
    layout()
    upper_control("hero/Fox")
    check_focus_fill("hero/Fox", "confirm")
    tap("Choose Fox")
    state = support("Stage and tier", ("Forest", "Tier 1", "No records"))
    if (state["cardsAtPublish"], state["iconsAtPublish"]) != (1, 1):
        raise RuntimeError("Selected terrain art was missing on its first published frame")
    if any(abs(a-b)>2 for a,b in zip(footprint,layout()["start"])):
        raise RuntimeError("Continue and Start run occupy different footer positions")
    no_lower_choice("Stage and tier")
    upper_control("map/Desert")
    support("Stage and tier", ("Desert", "Locked", "Forest"))
    check_focus_fill("map/Desert", "map/Forest")
    if setup_controls()[0]["start"][3]:
        raise RuntimeError("Start is enabled while inspecting a locked stage")
    if setup_controls()[1][:2] != ("Forest", "1"):
        raise RuntimeError("Inspecting locked Desert changed the chosen map")
    upper_control("tier/2")
    support("Stage and tier", ("Tier 2", "Locked", "Complete Tier 1"))
    upper_control("back")
    support("Character", ("Fox",))
    focus_is("hero/Fox")
    tap("Choose Fox")
    support("Stage and tier", ("Forest",))
    # The upper picker must remain usable while the lower screen is absent.
    try:
        panel.adb("shell", "input", "keyevent", "HOME")
        time.sleep(1)
        layout(False)
        upper_control("back")
        upper_control("confirm")
    finally:
        panel.adb("shell", "am", "start", "-n", panel.ACTIVITY, "--ez", "live", "true")
    support("Stage and tier", ("Forest",))
    subprocess.run([HERE / "scenario.sh", "stages-unlocked"], check=True)
    upper_control("map/Desert")
    support("Stage and tier", ("Desert", "No records"))
    upper_control("tier/2")
    support("Stage and tier", ("Tier 2", "2 stages"))
    if setup_controls()[1][:2] != ("Desert", "2"):
        raise RuntimeError("The upper selection and lower summary disagree")
    upper_control("map/Forest")
    upper_control("tier/1")
    upper_control("challenges")
    support("Stage challenges", ("Fragile",))
    if any(abs(a-b)>2 for a,b in zip(footprint, layout()["done"])):
        raise RuntimeError("Challenge footer moved")
    no_lower_choice("Stage challenges")
    upper_control("challenge/Fragile")
    upper_control("done")
    support("Stage and tier", ("Fragile",))
    focus_is("challenges")
    upper_control("challenges")
    controls, _ = setup_controls()
    if "none" in controls:
        upper_control("none")
    else:
        upper_control("challenge/Fragile")
    if flow.state()["scene"] == "Stage challenges":
        upper_control("done")
    support("Stage and tier", ("Forest",))
    if setup_controls()[1][2] or "Fragile" in "\n".join(flow.state()["text"]):
        raise RuntimeError("Clearing the upper challenge left a stale modifier below")
    # Keyboard arrows/Return go through the upper player's actual EventSystem.
    upper_control("map/Forest")
    upper("key", "Right")
    time.sleep(.2)
    if not any(item[4] for name,item in setup_controls()[0].items() if name.startswith("tier/")):
        raise RuntimeError("The upper D-pad path did not focus a tier")
    tap("Start run")
    wait("Zoom in")
    print("PASS upper character, stage, tier and challenge choices; lower details, locks, Back, handoff and Forest start")


if __name__ == "__main__":
    main()
