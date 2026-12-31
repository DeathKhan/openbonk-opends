#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Check settings ownership and a reversible game widget in the Studio save."""
import time
from check_game import flow, panel, tap, wait


def press(button):
    left, top, right, bottom = button["bounds"]
    panel.adb("shell", "input", "tap", str((left+right)//2), str((top+bottom)//2))


def main():
    panel.check_avd()
    tap("SETTINGS")
    for tab in ("Display", "Controls", "Audio", "Effects", "Other", "Panel", "Game"):
        tap(tab)
        time.sleep(.35)
        state = flow.state()
        focus = [b["label"] for b in state["buttons"] if b["cursor"]]
        if focus != [tab] or state["drawnSetup"] >= 0:
            raise RuntimeError((tab, focus, state["drawnSetup"]))
    def arrows():
        buttons = flow.state()["buttons"]
        index = next(i for i,b in enumerate(buttons) if b["label"]=="Reset Camera Shake")
        return buttons[index-2:index]
    previous = flow.state()["drawnSetup"]
    original = [b["enabled"] for b in arrows()]
    if sorted(original) != [False, True]:
        raise RuntimeError(original)
    for expected in (original[::-1], original):
        press(next(b for b in arrows() if b["enabled"]))
        deadline = time.monotonic()+3
        while time.monotonic()<deadline:
            time.sleep(.15)
            current = flow.state()["drawnSetup"]
            if current < 0 and current != previous and [b["enabled"] for b in arrows()] == expected:
                previous = current
                break
        else:
            raise RuntimeError("Camera shake did not refresh")
    tap("Game UI")
    state, _ = wait("Use lower screen")
    if state["drawnSetup"]:
        raise RuntimeError("Upper controls still hidden")
    tap("Use lower screen")
    wait("Reset Camera Shake")
    tap("Back")
    wait("PLAY")
    print("Settings tabs, focus, game write, restore and screen handoff passed")


if __name__ == "__main__":
    main()
