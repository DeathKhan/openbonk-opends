# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise title ownership in the built Unity APK on the Studio emulator."""
from io import BytesIO
import json
import subprocess
import time

from PIL import Image

from emulator import ADB, HOME, PKG, SERIAL, adb, identity, panel
from report import write as write_review


def capture(lower=False):
    args = [ADB, "-s", SERIAL, "exec-out", "screencap", "-p"]
    if lower:
        args.extend(["-d", (HOME/"display-sf-id").read_text().strip()])
    im = Image.open(BytesIO(subprocess.check_output(args,timeout=10))).convert("RGB")
    expected = (1280,960) if lower else (1920,1080)
    if im.size != expected:
        raise RuntimeError(f"Expected {expected}, got {im.size}")
    return im


def count(im, box, predicate):
    region=im.crop(box)
    return sum(n for n,color in region.getcolors(region.width*region.height) if predicate(*color))


def inspect(top, bottom):
    # The scene moves. Measure the logo and flat button fills in fixed regions
    # instead of comparing pixels across whole frames.
    gray = lambda r,g,b: 53<=r<=96 and max(r,g,b)-min(r,g,b)<7
    white = lambda r,g,b: min(r,g,b)>220
    teal = lambda r,g,b: g-r>17 and abs(g-b)<15 and 70<g<165
    return dict(
        logo=count(top,(626,110,1290,261),white)>25000,
        utilities=count(top,(44,619,247,1052),gray)>19000,
        play=count(top,(810,470,1110,775),gray)>8000,
        roster=count(top,(60,110,692,214),lambda r,g,b: abs(r-42)+abs(g-73)+abs(b-61)<10)>18000,
        panel=bottom is not None and count(bottom,(30,155,1245,740),teal)>170000,
        choices=bottom is not None and count(bottom,(740,815,1230,922),teal)>11000,
    )


def verify():
    if not identity() or PKG+"/com.megabonk.launcher.OpenBonkGameActivity" not in adb("shell","dumpsys","activity","activities"):
        raise SystemExit("Open the Studio player at its title first.")
    out=HOME/"checks"/time.strftime("%Y%m%d-%H%M%S")
    out.mkdir(parents=True, exist_ok=False)
    observations={}
    print(f"Evidence: {out}",flush=True)

    def expect(label, **wanted):
        deadline=time.monotonic()+15
        while True:
            top=capture()
            bottom=None if label=="detached" else capture(True)
            state=inspect(top,bottom)
            ok=all(state[k]==v for k,v in wanted.items())
            if ok or time.monotonic()>deadline:
                top.save(out/(label+"-top.png"))
                if bottom:
                    bottom.save(out/(label+"-bottom.png"))
                observations[label]=dict(actual=state, expected=wanted, passed=ok)
                (out/"checks.json").write_text(json.dumps(observations,indent=2)+"\n")
                if not ok or label=="return": write_review(out)
                if not ok:
                    raise SystemExit(f"{label}: expected {wanted}, observed {state}")
                print(label, "passed", flush=True)
                return
            time.sleep(.25)

    def tap(x,y):
        adb("shell","input","-d",(HOME/"display-id").read_text().strip(),"tap",str(x),str(y))

    title=dict(logo=True,utilities=False,play=False,panel=True)
    panel(True)
    expect("dual",**title)
    try:
        panel(False)
        expect("detached",logo=True,utilities=True,play=True)
    finally:
        panel(True)
    expect("reattached",**title)
    tap(335,303)
    expect("character",logo=False,roster=True,panel=False,choices=True)
    tap(130,867)
    expect("return",**title)


if __name__=="__main__":
    verify()
