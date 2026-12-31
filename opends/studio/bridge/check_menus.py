#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Run against the isolated English Studio profile. Leave it on the title."""
import json
import os
import subprocess
import time

import numpy as np
from PIL import Image
from pathlib import Path

from check_game import flow, panel, tap, wait
from check_title import wait_for_title


def main():
    panel.check_avd()
    window = json.loads((panel.CACHE.parent/'opends-studio/linux-window.json').read_text())
    env = dict(os.environ, DISPLAY=window['display'], XAUTHORITY=window['xauthority'])
    dest = panel.CACHE/'captures'/time.strftime('menus-%Y%m%d-%H%M%S')
    dest.mkdir(mode=0o700, parents=True)

    def upper(x, y):
        if subprocess.check_output(['xdotool','getwindowfocus','getwindowname'],env=env).strip()!=b'OpenDS Studio Player':
            raise RuntimeError("Wrong upper window")
        subprocess.run(['xdotool','mousemove',str(x),str(y),'click','1'],env=env,check=True)
        time.sleep(.55)

    def pair(name,scene):
        time.sleep(.35)
        state=flow.state()
        if state['scene']!=scene or (scene=='Character' and state['buttons']):
            raise RuntimeError((name,state['scene'],state['buttons']))
        if scene in ('Quests','Language') and not state['drawnSetup']:
            raise RuntimeError('No panel ownership acknowledgement')
        subprocess.run(['import','-window','root',str(dest/(name+'-upper.png'))],check=True,env=env)
        if scene in ('Language','Quests'):
            # The native wordmark spans just over half the display. Exclude
            # the oscillating tagline and moving scenery from the width test.
            with Image.open(dest/(name+'-upper.png')) as shot:
                pixels=np.asarray(shot.convert('RGB').resize((640,360)))
            ink=pixels[108:241,95:545].min(axis=2)>205
            columns=np.flatnonzero(ink.sum(axis=0)>10)
            if not len(columns) or columns[-1]-columns[0]<295 or abs(columns[0]+columns[-1]-450)>35:
                raise RuntimeError((name,'Expected large centered title'))
        for _ in range(3):
            lower=subprocess.check_output([*panel.ADB,'exec-out','screencap','-p'])
            if lower.endswith(bytes.fromhex('49454e44ae426082')): break
        else: raise RuntimeError('Incomplete lower screen capture')
        (dest/(name+'-lower.png')).write_bytes(lower)
        return lower

    wait_for_title()
    tap('LANGUAGE')
    wait('English')
    locales=[]
    for index in range(1,10):
        pair('language-'+str(index),'Language')
        buttons=flow.state()['buttons']
        locales.extend(b['label'] for b in buttons if b['label'] not in ['Back','Next Language','Previous Language'])
        if not any(b['label']=='Next Language' and b['enabled'] for b in buttons): break
        tap('Next Language')
    if len(locales)<10 or len(set(locales))!=len(locales): raise RuntimeError(locales)
    tap('Back')
    wait_for_title()
    tap('QUESTS')
    time.sleep(.4)
    wait('Characters')
    first=pair('quest-one','Quests')
    def category_positions():
        return [tuple(b['bounds']) for b in flow.state()['buttons']
                if b['label'].split(' +')[0] in ('Characters','Weapons','Tomes','Items','General','Skins','Hats')]
    anchors=category_positions()
    if len(anchors)!=7: raise RuntimeError(('Missing quest category',anchors))
    for _ in range(30):
        if not any(b['label']=='Next Quests' and b['enabled'] for b in flow.state()['buttons']): break
        tap('Next Quests')
        time.sleep(.2)
        if category_positions()!=anchors: raise RuntimeError('Quest categories moved between pages')
    else: raise RuntimeError('Never reached the last quest page')
    if first==pair('quest-last','Quests'): raise RuntimeError('Quest page did not change')
    tap('Weapons')
    wait('Block 500')
    pair('quest-weapons','Quests')
    tap('Block 500')
    pair('quest-detail','Quests')
    tap('Back')
    wait('Weapons')
    tap('Back')
    wait_for_title()
    tap('PLAY')
    time.sleep(.85)
    upper(452,269)
    locked=pair('locked','Character')
    upper(458,396)
    if locked==pair('hidden','Character'): raise RuntimeError('Character preview failed to change')
    upper(168,263)
    pair('owned','Character')
    upper(670,145)
    wait_for_title()
    print('PASS',len(locales),'locales, quests, character summaries',dest)


if __name__=='__main__':
    main()
