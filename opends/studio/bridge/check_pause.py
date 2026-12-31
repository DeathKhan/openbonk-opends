#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Check pause ownership during a live, disposable Forest run."""
import io
import subprocess
import time
from PIL import Image, ImageChops
from check_game import HERE, flow, panel, upper, wait


def controls():
    rows = subprocess.check_output([HERE / "scenario.sh", "pause-controls"], text=True)
    return {name: (int(x), int(y)) for name, x, y in
            (line.split("\t") for line in rows.splitlines() if "\t" in line)}


def until(read, predicate, message):
    end = time.monotonic() + 8
    while time.monotonic() < end:
        value = read()
        if predicate(value):
            return value
        time.sleep(.10)
    raise RuntimeError(f"{message}: {value}")


def label(button):
    return flow.normalized(button["label"]).casefold()


def press(name):
    name = name.casefold()
    state = until(flow.state, lambda s: sum(label(b)==name and b["enabled"] for b in s["buttons"])==1,
                  "Expected one enabled " + name)
    button = next(b for b in state["buttons"] if label(b)==name and b["enabled"])
    flow.perform(flow.normalized(button["label"]), state)


def button_image(name):
    button = next(b for b in flow.state()["buttons"] if label(b)==name)
    data = subprocess.check_output([*panel.ADB, "exec-out", "screencap", "-p"], timeout=8)
    with Image.open(io.BytesIO(data)) as screen:
        return screen.convert("RGB").crop(button["bounds"])


def check_corners(before, after):
    delta = ImageChops.difference(before, after)
    w,h = delta.size
    margin = min(w,h)//3
    assert not delta.crop((margin,0,w-margin,h)).getbbox(), "Focus changed the middle of a horizontal edge or the fill"
    assert not delta.crop((0,margin,w,h-margin)).getbbox(), "Focus changed the middle of a vertical edge or the fill"
    for x in (0,w-margin):
        for y in (0,h-margin):
            assert delta.crop((x,y,x+margin,y+margin)).getbbox(), "A focus corner is missing"


def paused():
    state = until(flow.state, lambda s: s["scene"]=="Paused" and s["drawnSetup"] and
                  any(label(b)=="resume" for b in s["buttons"]), "Missing lower pause actions")
    labels = [label(b) for b in state["buttons"]]
    exit_labels = {"exit", "leave game", "quit"}.intersection(labels)
    assert len(exit_labels)==1, labels
    expected = {"resume", "map", "settings", "restart", "run", "gear", "history", "quests", "builds", "panel"}
    assert len(labels)==len(set(labels)) and set(labels)==expected | exit_labels, labels
    until(controls, lambda t: t.get("actions")== (0,0) and t.get("inventory",(0,0))[0]==1,
          "Upper action column should be hidden with inventory visible")
    return labels


def main():
    panel.check_avd()
    if flow.state()["scene"] != "Paused":
        press("Pause")
    labels = paused()
    idle_map = button_image("map")
    for key, expected in (("DPAD_DOWN","map"),("DPAD_RIGHT","settings"),("DPAD_DOWN",next(n for n in labels if n in ("exit","leave game","quit")))):
        panel.adb("shell","input","gamepad","keyevent","KEYCODE_"+key)
        until(flow.state, lambda s:any(label(b)==expected and b["cursor"] for b in s["buttons"]),
              "D-pad focus should land on "+expected)
        if expected=="map":
            check_corners(idle_map,button_image("map"))
    press("Map")
    wait("Zoom in")
    assert controls()["actions"]==(0,0)
    press("Open map on upper screen")
    state = until(flow.state, lambda s: s["scene"]=="Stage map", "Missing native stage map")
    assert not state["buttons"] and not state["panelInput"], state["buttons"]
    native = controls()
    assert native["map"][0]==1 and "actions" not in native, native
    upper("mousemove", *native["back"], "click", "1")
    paused()
    for name in ("Restart", next(n for n in labels if n in ("exit","leave game","quit"))):
        press(name)
        state = until(flow.state, lambda s: s["scene"]=="Confirm" and s["drawnSetup"], "Missing confirmation")
        assert len(state["buttons"])==2, state["buttons"]
        until(controls, lambda t: t.get("prompt")== (0,0) and t.get("actions")== (0,0),
              "Native confirmation still visible")
        panel.adb("shell","input","gamepad","keyevent","KEYCODE_BUTTON_B")
        paused()
    try:
        panel.adb("shell","input","keyevent","HOME")
        until(controls, lambda t: t.get("actions")== (1,1), "Native pause actions did not return")
    finally:
        panel.adb("shell","am","start","-n",panel.ACTIVITY,"--ez","live","true")
    paused()
    press("Resume")
    wait("Zoom in")
    print("PASS one pause action list, lower and upper map, cancel Restart and Exit, display handoff, resume")


if __name__ == "__main__":
    main()
