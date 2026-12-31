#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Start a disposable Fox run and record Studio-only metrics for the selected workload."""
import argparse
import json
import re
import time
from pathlib import Path
from check_game import LOG, encounter, tap, wait, panel

def measure(scene):
    offset=LOG.stat().st_size
    encounter(scene)
    deadline=time.monotonic()+20
    while time.monotonic()<deadline:
        time.sleep(.25)
        with LOG.open("rb") as f:
            f.seek(offset)
            lines=f.read().decode(errors="replace").splitlines()
        if any("Exception:" in line or "Studio sample interrupted" in line for line in lines):
            raise RuntimeError(lines[-12:])
        for line in lines:
            if line.startswith("Studio bench "+scene+" "):
                result={k:float(v) for k,v in re.findall(r'(\w+)=([\d.]+)',line)}
                if not result["allocPerFrame"]:
                    # Some Mono builds expose the API but return zero even during GC.
                    result["allocPerFrame"]=None
                result.update(scene=scene, complete=result["durationMs"]>=6000,
                              panel=[s for s in lines if 'OpenDS.Perf' in s])
                print(json.dumps(result),flush=True)
                return result
    raise RuntimeError("No frame sample. Check the Studio log and active encounter.")

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,required=True)
    parser.add_argument("--scenes",nargs="+",choices=["bench","crowd","boss"],default=["bench","crowd"])
    args=parser.parse_args()
    panel.check_avd()
    tap("PLAY")
    tap("Choose Fox")
    tap("Start run")
    wait("Zoom in")
    out=[]
    for name in args.scenes:
        out.append(measure(name))
        args.output.write_text(json.dumps(out,indent=2)+"\n")
        if not out[-1]["complete"]:
            raise SystemExit("Sample interrupted by gameplay. Retry with a fresh run.")
