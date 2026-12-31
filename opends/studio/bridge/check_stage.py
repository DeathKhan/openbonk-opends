#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Run from a locked, disposable Studio profile. Never changes a handheld save."""
import json
import os
import subprocess
import time
from pathlib import Path
from check_game import flow,panel,tap,wait,HERE
from check_title import wait_for_title

def key(code):
    panel.adb('shell','input','gamepad','keyevent',str(code))
    time.sleep(.2)

def focus():
    return next((b['label'] for b in flow.state()['buttons'] if b['cursor']),None)

def main():
    panel.check_avd()
    panel.adb('shell','settings','put','system','sound_effects_enabled','0')
    end=time.monotonic()+20
    while True:
        try:
            state=flow.state()
            labels=[b['label'] for b in state['buttons']]
            if state['scene']=='Stage and tier':break
            if 'PLAY' in labels:
                # A fresh player can publish the title just before its first
                # warning opens. Let startup settle before entering a run.
                time.sleep(2)
                if flow.state()['scene']=='Megabonk':break
            if 'CONFIRM' in labels:tap('CONFIRM')
        except RuntimeError:
            pass
        if time.monotonic()>end:raise RuntimeError('Start the live Studio title before this check')
        time.sleep(.2)
    if flow.state()['scene']!='Stage and tier':
        wait_for_title();tap('PLAY');tap('Choose Fox')
    state,_=wait('Start run')
    if not state['drawnSetup']:raise RuntimeError('Stage was not drawn below')
    if not state['cardsAtPublish'] or state['cardsAtPublish']!=state['iconsAtPublish']:
        raise RuntimeError(('Stage art late',state['cardsAtPublish'],state['iconsAtPublish']))
    bounds={b['label']:b['bounds'] for b in state['buttons'] if b['label'] in ('Forest','Desert\nLocked','Graveyard\nLocked')}
    tap('Desert\nLocked')
    state,_=wait('Back to Forest')
    if bounds!={b['label']:b['bounds'] for b in state['buttons'] if b['label'] in bounds}:raise RuntimeError('Stage cards moved during locked preview')
    if any(b['label']=='Start run' for b in state['buttons']):raise RuntimeError('Locked preview can start a run')
    if not any(b['label']=='Forest' and b['selected'] for b in state['buttons']):raise RuntimeError('Preview changed stage')
    tap('Forest');wait('Start run')
    if focus()!='Tier 1':raise RuntimeError('Current map did not close the locked preview')
    tap('Desert\nLocked');wait('Back to Forest')
    key(97);wait('Start run')
    key(96)
    if focus()!='Tier 1':raise RuntimeError(('Map confirm focus',focus()))
    key(96)
    if focus()!='Start run':raise RuntimeError(('Tier confirm focus',focus()))
    key(97)
    end=time.monotonic()+5
    while flow.state()['scene']!='Character':
        if time.monotonic()>end:raise RuntimeError('Back did not return to the character')
        time.sleep(.1)
    tap('Choose Fox');wait('Start run')
    ack=flow.state()['drawnSetup']
    panel.adb('shell','input','keyevent','HOME');time.sleep(.8)
    panel.adb('shell','am','start','-n',panel.ACTIVITY,'--ez','live','true')
    end=time.monotonic()+8
    while True:
        state,_=wait('Start run')
        if state['drawnSetup'] and state['drawnSetup']!=ack:break
        if time.monotonic()>end:raise RuntimeError('Stage handoff reused old commands')
        time.sleep(.1)
    subprocess.run([HERE/'scenario.sh','stages-unlocked'],check=True)
    end=time.monotonic()+5
    while not any(b['label']=='Desert' for b in flow.state()['buttons']):
        if time.monotonic()>end:raise RuntimeError('Studio unlock fixture was not published')
        time.sleep(.1)
    tap('Desert')
    end=time.monotonic()+5
    while not any(b['label']=='Desert' and b['selected'] for b in flow.state()['buttons']):
        if time.monotonic()>end:raise RuntimeError('Stage selection not applied')
        time.sleep(.1)
    tap('Tier 2')
    end=time.monotonic()+5
    while not any(b['label']=='Tier 2' and b['selected'] for b in flow.state()['buttons']):
        if time.monotonic()>end:raise RuntimeError('Tier selection not applied')
        time.sleep(.1)
    tap('Forest')
    end=time.monotonic()+5
    while not any(b['label']=='Forest' and b['selected'] for b in flow.state()['buttons']):
        if time.monotonic()>end:raise RuntimeError('Stage selection did not return')
        time.sleep(.1)
    tap('Tier 1');tap('Challenges');wait('Done')
    if flow.state()['scene']!='Stage challenges':raise RuntimeError('Challenge picker not below')
    tap('Fragile')
    end=time.monotonic()+4
    while not any(b['label'].startswith('Fragile') and b['selected'] for b in flow.state()['buttons']):
        if time.monotonic()>end:raise RuntimeError('Challenge not selected')
        time.sleep(.1)
    tap('Done');wait('Start run')
    if 'Fragile' not in '\n'.join(flow.state()['text']):raise RuntimeError('Selected challenge was hidden in the run summary')
    tap('Challenges');tap('No challenge');wait('Start run')
    if 'Fragile' in '\n'.join(flow.state()['text']):raise RuntimeError('Challenge did not clear')
    print('PASS stage locks, first-frame art, controller progression, Back, handoff, tiers and challenges')

if __name__=='__main__':main()
