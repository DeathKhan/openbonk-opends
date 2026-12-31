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


def tap(prefix):
    if prefix=="Choose Fox":
        # Character selection belongs to the native upper window. Never
        # redirect input to the user's desktop if the isolated rig is absent.
        env=dict(os.environ,DISPLAY=os.getenv("OPENDS_DISPLAY",":95"),
                 XAUTHORITY=str(Path.home()/".cache/opends-studio/linux.Xauthority"))
        def upper(*args):
            return subprocess.check_output(["xdotool",*args],env=env,text=True).strip()
        end=time.monotonic()+15
        while time.monotonic()<end:
            state=flow.state()
            if state["scene"]=="Character" and not state["buttons"]: break
            time.sleep(.1)
        else: raise RuntimeError("Expected passive character summary")
        if upper("getwindowfocus","getwindowname")!="OpenDS Studio Player":
            raise RuntimeError("Studio player is not focused")
        upper("mousemove","1550","850","click","1")
        wait("Start run")
        events.append(dict(scene="Character",button="Confirm on upper display"))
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
