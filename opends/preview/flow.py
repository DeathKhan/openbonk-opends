#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Drive Android's real touch and key paths in the paired Arch preview."""
import argparse
from datetime import datetime
import json
from pathlib import Path
import subprocess
import time

import panel


# Input, rendered reference mode, expected command kind (None means no command),
# visible text. Prefix a button with ! to exercise a disabled target.
FLOWS = {
    'leaderboard': [
        ('#N', 1, None, 'Leaderboard'),
        ('Leaderboard', -1, None, 'Player 1'),
        ('Next Leaderboard', -1, None, 'Player 8'),
        ('Previous Leaderboard', -1, None, 'Player 1'),
        ('#BUTTON_B', 1, None, 'PLAY'),
    ],
    'unlock': [
        ('#N', 1, None, 'PLAY'),
        ('UNLOCKS', 9, 0, 'Rowan · Locked'),
        ('Ember', 9, 34, 'Buy Ember'),
        ('Buy Ember', 9, None, 'Confirm purchase'),
        ('Rowan', 9, 34, 'Rowan · Locked'),
        ('Ember', 9, 34, 'Buy Ember'),
        ('Buy Ember', 9, None, 'Confirm purchase'),
        ('#BACK', 9, None, 'Buy Ember'),
        ('Buy Ember', 9, None, 'Confirm purchase'),
        ('Confirm purchase', 9, 38, 'Ember · Owned'),
        ('Back', 1, 39, 'PLAY'),
    ],
    'hero': [
        ('#N', 1, None, 'PLAY'),
        ('PLAY', 9, 32, 'Choose Aster'),
        ('Roster', 9, None, 'Rowan'),
        ('Rowan', 9, 12, 'Survive 10 minutes'),
        ('Next character', 9, 14, 'View in shop'),
        ('View in shop', 9, 16, 'Buy Ember'),
        ('Back', 9, 39, 'View in shop'),
        ('Next character', 9, 12, 'still hidden'),
        ('Back', 1, 27, 'PLAY'),
        ('QUESTS', 12, 33, 'Reach the bridge'),
        ('Back', 1, 0, 'PLAY'),
    ],
    'builds': [
        ('#N', 1, None, 'PLAY'),
        ('Builds', -1, None, 'Projectile Storm'),
        ('Poison Chain', -1, None, 'Amog'),
        ('›', -1, None, 'Shield Tank'),
        ('‹', -1, None, 'Projectile Storm'),
        ('Customize', -1, None, 'Rename'),
        ('Tomes', -1, None, 'Damage Tome'),
        ('Alternative', -1, None, 'Alternative · Remove'),
        ('Done', -1, None, 'Duplicate'),
        ('Edit', -1, None, 'Delete'),
        ('Delete', -1, None, 'Cancel'),
        ('Cancel', -1, None, 'Rename'),
        ('Delete', -1, None, 'Cancel'),
        ('Delete', -1, None, 'My builds'),
        ('Back', 1, None, 'PLAY'),
    ],
    'quests': [
        ('#N', 1, None, 'PLAY'),
        ('Quest progress', 12, None, 'Reach the bridge'),
        ('Track first', 12, None, 'Untrack'),
        ('Untrack', 12, None, 'Track'),
        ('Completed', 12, None, 'Bookworm'),
        ('Active', 12, None, 'Reach the bridge'),
        ('Back', 1, None, 'PLAY'),
    ],
    'inspect': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Take Sword'),
        ('Inspect', -1, None, 'Aegis'),
        ('Stats', -1, None, 'Luck'),
        ('Banished', -1, None, 'Backpack'),
        ('Back', 6, None, 'Take Sword'),
    ],
    'banish': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Take Sword'),
        ('Game UI', 6, None, 'Hide game UI'),
        ('Hide game UI', 6, None, 'Game UI'),
        ('Banish', 6, 19, 'Unavailable Armor'),
        ('!Unavailable Armor', 6, None, 'Cancel'),
        ('Use rows', 6, None, 'Cancel'),
        ('Use columns', 6, None, 'Cancel'),
        ('#BACK', 6, 20, 'Take Sword'),
        ('Banish', 6, 19, 'Cancel'),
        ('Banish Sword', 2, 21, 'Pause'),
        ('#C', 6, None, '0 left'),
        ('!Banish', 6, None, 'Take Armor'),
    ],
    'interruption': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Take Sword'),
        ('@replace', 6, None, 'Banish Sword'),
        ('Cancel', 6, 20, 'Take Sword'),
    ],
    'controller': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Use rows', 'Take Sword'),
        ('Use rows', 6, None, 'Use columns', 'Take Sword'),
        ('#DPAD_DOWN', 6, None, 'Take Armor', 'Take Armor'),
        ('#DPAD_RIGHT', 6, None, '', 'Take Armor'),
        ('#DPAD_LEFT', 6, None, '', 'Take Armor'),
        ('Use columns', 6, None, 'Use rows', 'Take Armor'),
        ('#DPAD_LEFT', 6, None, '', 'Take Sword'),
        ('Use rows', 6, None, 'Use columns', 'Take Sword'),
        ('#DPAD_DOWN', 6, None, '', 'Take Armor'),
        ('#DPAD_DOWN', 6, None, '', 'Take Firestaff'),
        ('#DPAD_DOWN', 6, None, '', 'Banish'),
        ('#BUTTON_A', 6, 19, 'Cancel', 'Banish Sword'),
        ('#DPAD_DOWN', 6, None, '', 'Banish Firestaff'),
        ('#DPAD_DOWN', 6, None, '', 'Cancel'),
        ('#BUTTON_B', 6, 20, 'Take Sword', 'Take Sword'),
        ('#DPAD_DOWN', 6, None, '', 'Take Armor'),
        ('Use columns', 6, None, 'Use rows', 'Take Armor'),
        ('#BUTTON_A', 2, 1, 'Pause'),
    ],
    'offer_layout': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Use rows', 'Take Sword'),
        ('Use rows', 6, None, 'Take Sword', 'Take Sword'),
        ('#DPAD_UP', 6, None, '', 'Hide comparison'),
        ('#BUTTON_A', 6, None, 'Show comparison', 'Take Sword'),
        ('#DPAD_UP', 6, None, '', 'Show comparison'),
        ('#DPAD_RIGHT', 6, None, '', 'Use columns'),
        ('#BUTTON_A', 6, None, 'Take Armor', 'Take Sword'),
        ('#DPAD_RIGHT', 6, None, '', 'Take Armor'),
        ('Show comparison', 6, None, 'Hide comparison', 'Take Armor'),
        ('#DPAD_RIGHT', 6, None, '', 'Take Firestaff'),
        ('#DPAD_RIGHT', 6, None, '', 'Take Firestaff'),
        ('#DPAD_UP', 6, None, '', 'Use rows'),
        ('#BUTTON_A', 6, None, 'Use columns', 'Take Firestaff'),
        ('Use columns', 6, None, 'Use rows', 'Take Firestaff'),
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Use rows', 'Take Sword'),
        ('Use rows', 6, None, 'Use columns', 'Take Sword'),
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Use columns', 'Take Sword'),
        ('Use columns', 6, None, 'Use rows', 'Take Sword'),
    ],
    'chest_pad': [
        ('#O', 10, None, 'Open', 'Open chest'),
        ('#BUTTON_A', 10, 40, '', ''),
        ('#O', 10, None, 'Aegis', 'Take'),
        ('#DPAD_RIGHT', 10, None, '', 'Banish'),
        ('#DPAD_RIGHT', 10, None, '', 'Leave'),
        ('#DPAD_LEFT', 10, None, '', 'Banish'),
        ('#DPAD_LEFT', 10, None, '', 'Take'),
        ('#BUTTON_A', 2, 41, 'Pause'),
    ],
    'opening': [
        ('#O', 10, None, 'Open'),
        ('Open', 10, 40, ''),
        ('@repeat', 10, None, ''),
        ('#O', 10, None, 'Aegis'),
        ('Take', 2, 41, 'Pause'),
    ],
    'layout': [
        ('#M', 2, None, 'Pause'),
        ('Route', 2, None, 'Markers'),
        ('Markers', 2, None, 'Tools'),
        ('Pins', 2, None, 'Pins'),
        ('Pins', 2, None, 'Pins'),
        ('Pins', 2, None, 'Pins'),
        ('Tools', 2, None, 'Tools'),
        ('Map', 2, None, 'Pause'),
        ('Route', 2, None, 'Markers'),
        ('Markers', 2, None, 'Tools'),
        ('Tools', 2, None, 'Tools'),
        ('Map', 2, None, 'Pause'),
    ],
    'rewards': [
        ('#M', 2, None, 'Pause'),
        ('#C', 6, None, 'Take Sword'),
        ('#C', 6, None, 'Cancel'),
        ('#C', 6, None, 'Buy Sword'),
        ('!Unavailable Armor', 6, None, 'Too costly'),
        ('#C', 10, None, 'Aegis'),
        ('Banish', 2, 26, 'Pause'),
    ],
}


def state():
    raw = panel.adb('shell', 'dumpsys', 'activity', panel.ACTIVITY, 'opends-state')
    for line in raw.splitlines():
        if line.strip().startswith('OPENDS_STATE '):
            return json.loads(line.split('OPENDS_STATE ', 1)[1])
    raise RuntimeError('Start the updated paired panel with --reference first.')


def normalized(value):
    return ' '.join(value.split())


def perform(action, before):
    if action.startswith('#'):
        panel.adb('shell', 'input', 'keyevent', 'KEYCODE_' + action[1:])
        return
    wanted = 'Take Sword' if action == '@replace' else action.lstrip('!')
    if action == 'Track first':
        wanted = 'Track'
    targets = [b for b in before['buttons'] if normalized(b['label']).startswith(wanted)]
    exact = [b for b in targets if normalized(b['label']) == wanted]
    matches = exact[:1] if action == 'Track first' else exact or targets
    if len(matches) != 1 or matches[0]['enabled'] == action.startswith('!'):
        raise RuntimeError(f'{action}: missing, ambiguous or wrong enabled state: {matches}')
    x1, y1, x2, y2 = matches[0]['bounds']
    point = (str((x1 + x2)//2), str((y1 + y2)//2))
    if action == '@replace':
        # A new offer snapshot arrives between a finger going down and lifting.
        panel.adb('shell', 'input', 'motionevent', 'DOWN', *point)
        try:
            panel.adb('shell', 'input', 'keyevent', 'KEYCODE_C')
        finally:
            panel.adb('shell', 'input', 'motionevent', 'UP', *point)
    else:
        panel.adb('shell', 'input', 'tap', *point)


def check(after, before, step):
    action, mode, kind, expected, *focus = step
    labels = [normalized(b['label']) for b in after['buttons']]
    text = ' '.join(labels + after['text'])
    if after['reference'] != mode or expected not in text:
        return f'expected reference mode {mode} and {expected!r}, got {after["reference"]} and {text!r}'
    if mode == 1 and 'PLAY' in labels:
        if 'LANGUAGE' not in labels or 'English' in labels:
            return 'The title must name the Language action'
        footer = {'Quest progress', 'Quests', 'Builds', 'Leaderboard', 'History'}
        boxes = [b['bounds'] for b in after['buttons'] if b['label'] in footer]
        widths = [r-l for l, _, r, _ in boxes]
        gaps = [right[0]-left[2] for left,right in zip(boxes,boxes[1:])]
        if (len(boxes)<2 or max(widths)-min(widths)>1 or min(gaps)<0 or len(set(gaps))!=1 or
                len({(top,bottom) for _,top,_,bottom in boxes})!=1):
            return f'Unequal title footer bounds: {boxes}'
    if after['count'] - before['count'] != int(kind is not None):
        return 'unexpected command count'
    if kind is not None and after['kind'] != kind:
        return f'expected command {kind}, got {after["kind"]}'
    owns_controls = (mode == -1 and after['scene'] == 'OFFERS' and bool(after.get('detail'))) or (mode == 6 and 'Hide game UI' not in labels) or (
        mode == 10 and after['scene'] in ('CLOSED', 'CHEST'))
    if bool(after['drawnOffer']) != owns_controls:
        return 'upper picker handoff mismatch'
    if bool(after['drawnSetup']) != ((mode == 9 and action != 'Roster') or (mode == 1 and 'PLAY' in labels) or after.get('detail') == 10 or after['scene']=='Paused'):
        return 'upper detail handoff mismatch'
    if mode == 6 and after['scene'] == 'OFFERS' and 'Hide game UI' not in labels and not after.get('detail'):
        lines = {row[0]: row[1:] for row in after['lines']}
        if 'Compare' in labels or 'Back to offers' in labels:
            return 'Separate offer comparison must not reappear'
        title = 'Choose an upgrade'
        if title not in lines or abs(sum(lines[title][1:]) - 3840) > 4:
            return f'{title} should be centered on the 1280px right panel'
        pairs = [('Sword','More damage'), ('Armor','Reduced damage'), ('Firestaff','Fire damage')]
        visible = [(lines[n],lines[d]) for n,d in pairs if n in lines and d in lines]
        compare='Hide comparison' in labels
        if 'Sword' in lines and ('Shares Damage with Firestaff +1' in lines)!=compare:
            return 'Shared stat or additional gear count missing'
        if 'Armor' in lines and ('Equipped Lv 1' in lines)!=compare:
            return 'Equipped level missing'
        if 'Use rows' in labels:
            actions=[' '.join(v.split()[:2]) if v.startswith('Take ') else v for v in labels]
            spent='Banish 0 left' in labels
            offers=['Take Armor','Take Firestaff'] if spent else ['Take Sword','Take Armor','Take Firestaff']
            tools=['Use rows','Banish 0 left' if spent else 'Banish 1 left','Skip','Inspect','Game UI',
                   'Hide comparison' if compare else 'Show comparison']
            if sorted(actions)!=sorted(offers+tools):
                return 'Expected every offer and its tools in column layout'
            if len(visible)!=len(offers) or any(abs(visible[0][i][0]-card[i][0])>1 for i in (0,1) for card in visible):
                return 'Column names or descriptions have different baselines'
        elif any(abs(n[1]-d[1])>1 for n,d in visible):
            return 'Offer descriptions should start directly below their names'
    if action in ('Active', 'Quest progress') and 'Bookworm' in text:
        return 'completed quest still in active list'
    if action == 'Completed' and ('Reach the bridge' in text or 'Track' in labels):
        return 'active quest or track action still in completed list'
    if action == 'Untrack' and 'Untrack' in labels:
        return 'quest still tracked'
    if action in ('Pins', 'Tools', 'Map'):
        if after['referenceSize'] != after['size'] or after['referenceLeft'] != after['left']:
            return 'reference and OpenDS map preferences diverged'
        if action == 'Pins' and after['size'] != (before['size'] + 1) % 3:
            return 'pin size did not advance'
        if action == 'Tools' and after['left'] == before['left']:
            return 'tool side did not change'
        if action == 'Map':
            zoom = next((b for b in after['buttons'] if b['label'] == 'Zoom in'), None)
            if not zoom or (zoom['bounds'][0] < 1920) != after['left']:
                return 'map targets did not follow the tool rail'
    if action in ('Open', '@repeat') and (after['scene'] != 'OPENING' or after['buttons']):
        return 'a reward was available during opening'
    if focus:
        active = [b for b in after['buttons'] if b['cursor']]
        if not focus[0]:
            if active or after['buttons']:
                return 'unexpected action during chest animation'
        elif len(active) != 1 or not active[0]['enabled'] or not normalized(active[0]['label']).startswith(focus[0]):
            return f'expected cursor on {focus[0]}, got {active}'
    if action == '#BUTTON_A' and kind == 1 and after['token'] != before['drawnOffer'] + 1:
        return 'A submitted the wrong offer'
    if expected == '0 left' and 'Sword' in text:
        return 'banished card reappeared'
    if ('Locked' in expected or 'Owned' in expected or 'Buy Ember' in expected) and 'Confirm purchase' in text:
        return 'stale purchase confirmation'
    return None


def replay(flow, directory, images):
    with (directory / (flow + '.jsonl')).open('x') as log:
        before = state()
        if before['reference'] < 0 or not before['focused']:
            raise RuntimeError('Focus the paired preview before running.')
        for index, step in enumerate(FLOWS[flow], 1):
            after = before
            try:
                if step[0] == '@repeat':
                    # Send a second tap to the exact point where Open disappeared.
                    perform('Open', closed)
                else:
                    if step[0] == 'Open':
                        closed = before
                    perform(step[0], before)
                deadline = time.monotonic() + 2
                while True:
                    time.sleep(.10)
                    after = state()
                    if after['pid'] != before['pid'] or not after['focused']:
                        raise RuntimeError('Preview restarted or lost focus. Retry after the rebuild.')
                    error = check(after, before, step)
                    if not error or time.monotonic() >= deadline:
                        break
            except RuntimeError as exc:
                error = str(exc)
            event = dict(step=index, action=step[0], expected=step[1:], before=before, after=after, error=error)
            log.write(json.dumps(event, ensure_ascii=False) + '\n')
            log.flush()
            if (images or error) and after['focused'] and after['pid'] == before['pid']:
                image = subprocess.check_output([*panel.ADB, 'exec-out', 'screencap', '-p'], timeout=8)
                (directory / f'{flow}-{index:02}.png').write_bytes(image)
            if error:
                raise RuntimeError(f'{flow} step {index}, {step[0]}: {error}')
            before = after
    print(f'{flow}: {len(FLOWS[flow])} steps passed', flush=True)


def report(directory):
    events = []
    for name in FLOWS:
        trace = directory / (name + '.jsonl')
        if not trace.exists():
            continue
        for line in trace.read_text(encoding='utf-8').splitlines():
            event = json.loads(line)
            image = directory / f"{name}-{int(event['step']):02}.png"
            events.append(dict(event, flow=name, image=image.name if image.is_file() else None))
    if not events:
        return None
    template = Path(__file__).with_name('flow-report.html').read_text(encoding='utf-8')
    data = json.dumps(events, ensure_ascii=False).replace('<', r'\u003c')
    output = directory / 'review.html'
    output.write_text(template.replace('EVENTS_JSON', data), encoding='utf-8')
    print(output, flush=True)
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--flow', choices=FLOWS)
    parser.add_argument('--images', action='store_true', help='Keep a paired PNG for every step.')
    parser.add_argument('--report', type=Path, help='Review an existing trace directory without ADB.')
    args = parser.parse_args()
    if args.report:
        if args.flow or args.images:
            parser.error('--report reads a previous run and cannot be combined with --flow or --images')
        if not report(args.report):
            parser.error('No replay steps found')
        return
    panel.check_avd()
    directory = panel.CACHE / 'flows' / datetime.now().strftime('%Y%m%d-%H%M%S-%f')
    directory.mkdir(parents=True, mode=0o700)
    print(directory, flush=True)
    try:
        for name in [args.flow] if args.flow else FLOWS:
            replay(name, directory, args.images)
    finally:
        report(directory)


if __name__ == '__main__':
    main()
