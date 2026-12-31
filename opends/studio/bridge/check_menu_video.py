#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Detect a native window flashing over the English Forest title background.
Record the upper display from before the button press until the lower menu
settles. Check the lower menu acknowledgement separately in check_menus.py.
"""
import argparse
import subprocess
import sys
import numpy as np


def check(path, cold=False):
    command=['ffmpeg','-loglevel','error','-i',path,'-an','-vf','scale=384:216,setpts=N/FRAME_RATE/TB',
             '-fps_mode','passthrough','-f','rawvideo','-pix_fmt','rgb24','-']
    count=0
    peak=rail_peak=0
    started=not cold
    skipped=0
    with subprocess.Popen(command,stdout=subprocess.PIPE) as pipe:
        while frame:=pipe.stdout.read(384*216*3):
            rgb=np.frombuffer(frame,dtype=np.uint8).reshape(216,384,3)
            if not started:
                sky=rgb[:90].astype(np.int16)
                started=((sky[:,:,1]>65)&(sky[:,:,2]>65)&
                         (sky[:,:,1]>sky[:,:,0]*1.25)&(sky[:,:,2]>sky[:,:,0]*1.25)).mean()>.12
                if not started:
                    skipped+=1
                    continue
            # Exclude the moving logo, balance and native quest sidebar.
            crop=rgb[46:168,90:290].astype(np.int16)
            # A dark, low-chroma backing panel covers most of this region in
            # both native windows. The forest and HUD have sparse dark pixels.
            neutral=((crop.max(2)-crop.min(2)<22)&(crop.max(2)<85)).mean()
            # A single frame of the small title buttons barely changes the
            # full-panel score. Match the utility column from check_title.py.
            rail=rgb[124:210,12:41]
            coverage=((np.ptp(rail,axis=2)<15)&(rail.mean(axis=2)>45)).mean()
            rail_peak=max(rail_peak,coverage)
            if coverage>.30:
                pipe.kill()
                raise RuntimeError(f'{path} title buttons on frame {count}: {coverage:.2%}')
            peak=max(peak,neutral)
            if neutral>.50:
                pipe.kill()
                raise RuntimeError(f'{path} possible native menu on frame {count}: {neutral:.2%}')
            count+=1
        if pipe.wait() or count<30:
            raise RuntimeError(f'Incomplete capture: {path}, {count} frames')
    print(f'PASS {path} {count} frames, peak dark panel coverage {peak:.1%}, title column {rail_peak:.1%}')


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cold',action='store_true',help='Begin checking when the Forest scene first appears')
    parser.add_argument('paths',nargs='+')
    args=parser.parse_args()
    for path in args.paths:check(path,args.cold)
