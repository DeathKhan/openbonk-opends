#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise a fresh isolated English Studio profile through the real Android buttons."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time

from check_title import flow, panel, main as verify_title

HERE = Path(__file__).resolve().parent
BASE = Path(os.getenv("OPENDS_BUILD", Path.home()/".local/share/opends-build"))
LOG = Path(os.getenv("OPENDS_STUDIO_ROOT", BASE/"studio-linux"))/"player.log"
events = []


def wait(prefix, timeout=20):
    end = time.monotonic()+timeout
    while time.monotonic()<end:
        state = flow.state()
        if not state.get("live"):
            raise RuntimeError("This check requires the live Android panel")
        for button in state["buttons"]:
            if button["enabled"] and button["label"].startswith(prefix):
                return state,button["label"]
        time.sleep(.10)
    raise RuntimeError(f'Expected {prefix} in {state["scene"]}: {[x["label"] for x in state["buttons"]]}')


def support(scene, contains=(), timeout=10):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        state = flow.state()
        if state.get("live") and state["scene"] == scene and state["drawnSetup"]:
            if state["buttons"] or state["panelInput"]:
                raise RuntimeError(f"{scene} has interactive lower controls: {state['buttons']}")
            if all(word in "\n".join(state["text"]) for word in contains):
                return state
        time.sleep(.08)
    raise RuntimeError(f"Expected {scene} details {contains}; saw {state['scene']} {state['text']}")


def setup_controls():
    output = subprocess.check_output([HERE / "scenario.sh", "setup-controls"], text=True)
    controls = {}
    selection = ()
    for line in output.splitlines():
        fields = line.split("\t")
        if fields[0] == "control":
            name = fields[1]
            x, y, hit, enabled, focused = map(int, fields[2:])
            controls[name] = (x, y, bool(hit), bool(enabled), bool(focused))
        elif fields[0] == "state":
            selection = tuple(fields[1:])
    return controls, selection


def upper(*args):
    window = json.loads((panel.CACHE.parent / "opends-studio/linux-window.json").read_text())
    env = dict(os.environ, DISPLAY=window["display"], XAUTHORITY=window["xauthority"])
    name = subprocess.check_output(["xdotool", "getwindowfocus", "getwindowname"], env=env, text=True).strip()
    if name != "OpenDS Studio Player":
        raise RuntimeError("The isolated Studio player is not focused")
    subprocess.run(["xdotool", *map(str, args)], env=env, check=True)


def upper_control(name, *, hover=False, timeout=5):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        controls, _ = setup_controls()
        item = controls.get(name)
        if item and item[2] and (hover or item[3]):
            x, y = item[:2]
            upper("mousemove", x, y, *([] if hover else ["click", "1"]))
            return
        time.sleep(.1)
    raise RuntimeError(f"Could not reach upper control {name}: {controls}")


def tap(prefix):
    if prefix == "Choose Fox":
        support("Character", ("Fox",))
        upper_control("confirm")
        support("Stage and tier")
        events.append(dict(scene="Character", button="Confirm on upper display"))
        return prefix
    if prefix == "Start run":
        support("Stage and tier")
        upper_control("start")
        events.append(dict(scene="Stage and tier", button="Start on upper display"))
        return prefix
    state,label = wait(prefix)
    panel.check_avd()
    flow.perform(flow.normalized(label),state)
    events.append(dict(scene=state["scene"],button=label))
    print(label.splitlines()[0],flush=True)
    return label


def encounter(name):
    wait('Zoom in')
    subprocess.run([HERE/"scenario.sh",name],check=True)


def main():
    panel.check_avd()
    if not flow.state().get("live"):
        raise SystemExit("Open a live Studio title first.")
    verify_title()
    tap('PLAY')
    tap('Choose Fox')
    tap('Start run')
    encounter('merchant')
    price=int(re.search(r'(\d+) gold',tap("Buy ")).group(1))
    wait('Zoom in')
    time.sleep(.3)
    before,after=map(int,re.findall(r'Studio merchant gold: (\d+) -> (\d+)',LOG.read_text())[-1])
    if before-after!=price:
        raise RuntimeError(f'Charged {before-after} for {price} gold offer')
    events.append(dict(price=price,before=before,after=after))
    encounter('banish')
    tap('Banish\n')
    tap('Banish ')
    encounter('levelup')
    tap('Take ')
    encounter('chest')
    tap('Open chest')
    tap('Take')
    encounter('greed')
    tap('Ignore Offers')
    wait('Zoom in')
    errors=[line for line in LOG.read_text().splitlines() if 'Exception:' in line]
    if errors:
        raise RuntimeError(errors[:4])
    print("Live game, title fallback, purchase, Banish, level-up, chest and shrine passed")


if __name__=='__main__':
    try:
        main()
    finally:
        target=panel.CACHE.parent/'opends-studio'/'captures'/time.strftime('game-%Y%m%d-%H%M%S')
        target.mkdir(parents=True,mode=0o700)
        (target/'actions.json').write_text(json.dumps(events,indent=2))
        print(target)
