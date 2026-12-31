#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise Unlocks, upper-screen fallback, and return focus in live Studio."""
import io
import json
import os
import subprocess
import time

import numpy as np
from PIL import Image

from check_game import HERE, flow, panel, tap, wait
from check_title import wait_for_title


def upper_screen(env):
    raw = subprocess.check_output(
        ['magick', 'import', '-window', 'root', 'png:-'], env=env, timeout=5)
    with Image.open(io.BytesIO(raw)) as shot:
        pixels = np.asarray(shot.convert('RGB').resize((640, 360)), dtype=int)
    # Measure the wordmark across the middle of the screen, excluding its animated tagline.
    ink = pixels[108:241, 95:545].min(axis=2) > 205
    columns = np.flatnonzero(ink.sum(axis=0) > 10)
    if len(columns) and columns[-1] - columns[0] > 295 and abs(columns[-1] + columns[0] - 450) < 35:
        return 'logo'
    # The native window has a white heading and a red close button in its header.
    close = pixels[42:63, 495:517]
    red = (close[:,:,0] > 125) & (close[:,:,0] - close[:,:,1] > 55) & (close[:,:,0] - close[:,:,2] > 60)
    if red.sum() > 8 and (pixels[42:59, 124:187].min(axis=2) > 180).sum() > 18:
        return 'unlocks'
    return 'transition'


def wait_upper(env, expected):
    deadline = time.monotonic() + 5
    while time.monotonic() < deadline:
        if upper_screen(env) == expected:
            return
        time.sleep(.1)
    raise RuntimeError(f'Expected {expected} on the upper display')


def tap_back():
    state, label = wait('Back')
    button = next(b for b in state['buttons'] if b['label'] == label)
    left, top, right, bottom = button['bounds']
    # The emulator's system taskbar handle intercepts the bottom center.
    # Touch the left third of the same full-width Back button.
    panel.adb('shell', 'input', 'tap', str(left + (right - left) // 3), str((top + bottom) // 2))


def main():
    panel.check_avd()
    window = json.loads((panel.CACHE.parent/'opends-studio/linux-window.json').read_text())
    env = dict(os.environ, DISPLAY=window['display'], XAUTHORITY=window['xauthority'])
    wait_for_title()
    subprocess.run([HERE/'scenario.sh', 'progressed'], check=True)
    tap('Menu')
    tap('UNLOCKS')
    wait('WEAPONS')
    wait_upper(env, 'logo')
    tap('WEAPONS')
    wait('Sword')
    tap('CHARACTERS')
    wait('Fox')
    if not flow.state()['drawnSetup']:
        raise RuntimeError('Unlocks did not acknowledge its controls')
    try:
        panel.adb('shell', 'input', 'keyevent', 'HOME')
        wait_upper(env, 'unlocks')
    finally:
        panel.adb('shell', 'am', 'start', '-n', panel.ACTIVITY, '--ez', 'live', 'true')
    wait('Fox')
    wait_upper(env, 'logo')
    panel.adb('shell', 'input', 'gamepad', 'keyevent', '97')
    wait('SETTINGS')
    # The fresh Studio save reevaluates its real unlock flags on title entry.
    subprocess.run([HERE/'scenario.sh', 'progressed'], check=True)
    wait('UNLOCKS')
    panel.adb('shell', 'input', 'gamepad', 'keyevent', '96')
    wait('Fox')
    tap_back()
    wait('SETTINGS')
    tap_back()
    wait_for_title()
    print('PASS: lower Unlocks, native fallback, return focus, gamepad and touch Back')


if __name__ == '__main__':
    main()
