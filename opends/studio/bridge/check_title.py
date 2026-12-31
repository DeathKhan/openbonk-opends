#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Check real Unity pixels while the dedicated panel loses and regains focus."""
from pathlib import Path
import io
import json
import os
import subprocess
import sys
import time

import numpy as np
from PIL import Image
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'preview'))
import flow
import panel


def wait_for_title(previous=0):
    end=time.monotonic()+10
    while time.monotonic()<end:
        s=flow.state()
        if not s.get('live'):
            raise RuntimeError('Open the live panel first')
        if s["drawnSetup"] and s["drawnSetup"]!=previous and any(b['label'].upper()=='PLAY' for b in s['buttons']):
            return s['drawnSetup']
        time.sleep(.1)
    raise RuntimeError('Expected the active Play button in the live title')


def main():
    panel.check_avd()
    cache=panel.CACHE.parent/'opends-studio'
    window=json.loads((cache/'linux-window.json').read_text())
    env=dict(os.environ,DISPLAY=window['display'],XAUTHORITY=window['xauthority'])
    folder=cache/'captures'/time.strftime('title-%Y%m%d-%H%M%S')
    folder.mkdir(parents=True,mode=0o700)
    def capture(key):
        raw=subprocess.check_output(['magick','import','-window','root','-define','png:compression-level=1','png:-'],env=env,timeout=5)
        image=Image.open(io.BytesIO(raw)).convert('RGB')
        image.save(folder/(key+'.png'))
        # Fixed left utility rail only. Camera animation and save-specific
        # positions of the central Play button are intentionally excluded.
        data=np.asarray(image.resize((640,360)),dtype=int)[207:351,19:68,:]
        return float(((np.ptp(data,axis=2)<15)&(data.mean(axis=2)>45)).mean())
    first=wait_for_title()
    time.sleep(.35)
    a=capture('dual')
    (folder/'lower.png').write_bytes(subprocess.check_output([*panel.ADB,'exec-out','screencap','-p'],timeout=4))
    try:
        panel.adb('shell','input','keyevent','HOME')
        time.sleep(.9)
        b=capture('fallback')
    finally:
        panel.adb('shell','am','start','-n',panel.ACTIVITY,'--ez','live','true')
    second=wait_for_title(first)
    time.sleep(.5)
    c=capture('reconnected')
    metrics=dict(dual=a,fallback=b,reconnected=c,first=first,second=second)
    (folder/'result.json').write_text(json.dumps(metrics,indent=2))
    print(folder,metrics)
    if first==second or b<.3 or b-max(a,c)<.22:
        raise SystemExit('Title rail did not move to the expected display or reused an old command')


if __name__=='__main__':
    main()
