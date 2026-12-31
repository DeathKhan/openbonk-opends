#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise the dashboard reward and controller paths in a disposable live Studio profile."""
import re
import subprocess
import time

from check_game import HERE, flow, panel, tap, wait
from check_title import wait_for_title


def until(predicate):
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        state = flow.state()
        if state['live'] and predicate(state):
            return state
        time.sleep(.08)
    raise RuntimeError(f"Unexpected {state['scene']} screen: {state['text']} {state['buttons']}")


def key(code):
    panel.adb('shell', 'input', 'gamepad', 'keyevent', str(code))


def focused(label):
    return until(lambda state: any(b['cursor'] and b['label'] == label for b in state['buttons']))


def fixture(action):
    return subprocess.check_output([HERE / 'scenario.sh', action], text=True).strip().split('\t')


def claim(use_gamepad):
    _, silver, count, reward, name = fixture('quest-ready')
    dashboard = until(lambda state: 'Quest progress' in state['text'] and
                      any(b['label'].startswith(name + '.') and b['label'].endswith('Ready to claim')
                          for b in state['buttons']))
    labels = [b['label'] for b in dashboard['buttons']]
    assert 'Claim' not in labels and 'Claim ' + name not in labels
    card = next(label for label in labels if label.startswith(name + '.') and label.endswith('Ready to claim'))
    tap(card)
    focused('Claim')
    key(97)
    focused(card)
    assert fixture('quest-state')[1:] == [silver, count], 'Opening a quest spent its reward'
    if use_gamepad:
        key(96)
        focused('Claim')
        key(96)
    else:
        tap(card)
        focused('Claim')
        tap('Claim')
    detail = until(lambda state: 'Claimed' in state['text'])
    assert all(b['label'] != 'Claim' for b in detail['buttons'])
    key(97)
    until(lambda state: state['scene'] == 'Megabonk' and state['drawnSetup']
          and 'Quest progress' in state['text'] and all(b['label'] != card for b in state['buttons']))
    _, after_silver, after_count = fixture('quest-state')
    assert int(after_silver) == int(silver) + int(reward) and int(after_count) == int(count) + 1
    print(f"Claimed {name} once for {reward} silver", flush=True)


def unlocked_page(state):
    for line in state['text']:
        match = re.fullmatch(r'Unlocks\s+(\d+)/(\d+)', line)
        if match:
            return tuple(map(int, match.groups()))
    return (1, 1) if 'Unlocks' in state['text'] else (0, 0)


def category(label):
    return until(lambda state: state['scene'] == 'Unlocks' and state['drawnSetup']
                 and any(b['label'] == label and b['selected'] for b in state['buttons']))


def bump(code, label, page):
    key(code)
    return until(lambda state: any(b['label'] == label and b['selected'] for b in state['buttons'])
                 and unlocked_page(state)[0] == page)


def builds():
    tap('Presets')
    tap('Ricochet')
    key(20)
    focused('Critical Strike')
    key(22)
    focused('Use build')
    key(96)
    focused('Stop using')
    key(21)
    focused('Critical Strike')
    key(22)
    key(96)
    focused('Use build')
    key(97)


def unlocks():
    tap('UNLOCKS')
    first = category('CHARACTERS')
    _, pages = unlocked_page(first)
    for page in range(2, pages + 1):
        bump(103, 'CHARACTERS', page)
    bump(103, 'WEAPONS', 1)
    bump(102, 'CHARACTERS', pages)
    for page in range(pages - 1, 0, -1):
        bump(102, 'CHARACTERS', page)
    key(102)
    last = unlocked_page(category('HATS'))
    assert last[0] == last[1]
    bump(103, 'CHARACTERS', 1)
    key(97)
    wait('SETTINGS')
    key(97)
    wait_for_title()


def main():
    panel.check_avd()
    wait_for_title()
    claim(False)
    claim(True)
    subprocess.run([HERE / 'scenario.sh', 'progressed'], check=True)
    tap('Menu')
    wait('UNLOCKS')
    tap('Builds')
    builds()
    unlocks()
    print('PASS: dashboard claims, build list/action navigation, and Unlocks pages, categories and wraparound')


if __name__ == '__main__':
    main()
