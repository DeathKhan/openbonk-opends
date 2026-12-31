#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Capture independent character and camera turns from the Studio title."""
import subprocess
import time
from check_game import panel, tap, encounter
from check_title import wait_for_title


def main():
    panel.check_avd()
    wait_for_title()
    tap('PLAY')
    tap('Choose Fox')
    tap('Start run')
    dest=panel.CACHE/'captures'/time.strftime('heading-%Y%m%d-%H%M%S')
    dest.mkdir(mode=0o700, parents=True)
    print(dest, flush=True)
    for scenario in ('northeast','cameraonly','westnorthwest'):
        encounter(scenario)
        time.sleep(.65)
        for _ in range(3):
            data=subprocess.check_output([*panel.ADB,'exec-out','screencap','-p'])
            if data.endswith(bytes.fromhex('49454e44ae426082')): break
        else: raise RuntimeError('Incomplete map capture')
        (dest/(scenario+'.png')).write_bytes(data)
    print('Compare the first two frames for camera independence. In the third, only the arrow turns in North up. In Heading up the map and compass turn.')


if __name__=='__main__':
    main()
