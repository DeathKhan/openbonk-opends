# SPDX-License-Identifier: GPL-3.0-or-later
"""Check title ownership and the character and stage pickers in the built Android player."""
from functools import lru_cache
from io import BytesIO
from pathlib import Path
import json
import subprocess
import time

from PIL import Image, ImageChops, ImageStat

from emulator import ADB, HOME, PKG, SERIAL, adb, identity, panel
from report import write as write_review

SHOTS = Path(__file__).resolve().parents[3] / 'docs' / 'shots'


def capture(lower=False):
    args = [ADB, "-s", SERIAL, "exec-out", "screencap", "-p"]
    if lower:
        args.extend(["-d", (HOME/"display-sf-id").read_text().strip()])
    # Adding or removing the second display can briefly reconnect the AVD.
    deadline = time.monotonic() + 6
    while True:
        shot = subprocess.run(args, capture_output=True, timeout=10)
        if shot.returncode == 0:
            break
        if b"device offline" not in shot.stderr or time.monotonic() >= deadline:
            shot.check_returncode()
        time.sleep(.25)
    im = Image.open(BytesIO(shot.stdout)).convert("RGB")
    expected = (1280,960) if lower else (1920,1080)
    if im.size != expected:
        raise RuntimeError(f"Expected {expected}, got {im.size}")
    return im


def count(im, box, predicate):
    region=im.crop(box)
    return sum(n for n,color in region.getcolors(region.width*region.height) if predicate(*color))


def picker_sample(im):
    frame = im.resize((480, 270))
    # Android may reserve a display inset. Compare the controls in the
    # picker's coordinate system, using the uninterrupted right rail gutter.
    ys = [y for y in range(frame.height) if
          max(abs(a-b) for a,b in zip(frame.getpixel((205,y)), (22,42,34))) < 13]
    start, end = (ys[0], ys[-1]+1) if ys else (0, frame.height)
    height = end - start
    return frame.crop((19, round(start+height*.13), 197, round(start+height*.68))).resize((48,36))


def detail_sample(im):
    return im.resize((360, 270)).crop((12, 8, 280, 201)).resize((80, 58))


@lru_cache(maxsize=4)
def reference_picker(name, screen):
    sample = picker_sample if screen == 'top' else detail_sample
    with Image.open(SHOTS / f'{name}-{screen}.png') as im:
        return sample(im.convert('RGB'))


def closest_picker(sample, screen, threshold):
    distances = [(sum(ImageStat.Stat(ImageChops.difference(sample, reference_picker(name, screen))).mean)/3, name)
                 for name in ('character', 'stage')]
    (best, name), (other, _) = sorted(distances)
    return name if best < threshold and other - best > 5 else None


def fox_extent(im):
    # The fresh profile selects Fox. Measure his blue armor in the scene,
    # away from the sky and the portal, after the entry camera has eased in.
    patch = im.resize((480, 270)).crop((327, 94, 373, 215))
    rows = []
    pixels = patch.load()
    for y in range(patch.height):
        count = 0
        for x in range(patch.width):
            r, g, b = pixels[x, y]
            if r < 60 and g > 115 and b > 175 and g - b < 20:
                count += 1
        if count >= 2:
            rows.append(y)
    return rows[-1] - rows[0] + 1 if rows else 0


@lru_cache(maxsize=2)
def reference_extent(name):
    with Image.open(SHOTS / f'{name}-top.png') as im:
        return fox_extent(im.convert('RGB'))


def picker_type(top):
    # Both pickers use the same 44% rail. The remainder is the live scene.
    frame = top.resize((480, 270))
    rail = frame.crop((204, 25, 209, 241))
    surface = lambda r,g,b: max(abs(r-22), abs(g-42), abs(b-34)) < 13
    if count(rail, (0,0,*rail.size), surface) < .85 * rail.width * rail.height:
        return None
    preview = frame.crop((325, 65, 440, 201))
    dominant = max(n for n, color in preview.getcolors(preview.width * preview.height))
    if dominant > .3 * preview.width * preview.height:
        return None
    return closest_picker(picker_sample(top), 'top', 24)


def inspect(top, bottom):
    # The scene moves. Measure the logo and flat button fills in fixed regions
    # instead of comparing pixels across whole frames.
    gray = lambda r,g,b: 53<=r<=96 and max(r,g,b)-min(r,g,b)<7
    white = lambda r,g,b: min(r,g,b)>220
    teal = lambda r,g,b: g-r>17 and abs(g-b)<15 and 70<g<165
    picker = picker_type(top)
    return dict(
        logo=count(top,(540,100,1380,690),white)>22000,
        utilities=count(top,(44,619,247,1052),gray)>19000,
        play=count(top,(810,470,1110,775),gray)>8000,
        picker=picker,
        zoom=bool(picker and abs(fox_extent(top) - reference_extent(picker)) <= 4),
        detail=closest_picker(detail_sample(bottom), 'bottom', 6) if bottom is not None else None,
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

    def tap(x, y, *, lower=False):
        display = (HOME/"display-id").read_text().strip() if lower else "0"
        adb("shell","input","-d",display,"tap",str(x),str(y))

    title=dict(logo=True,utilities=False,play=False,panel=True)
    panel(True)
    expect("dual",**title)
    try:
        panel(False)
        expect("detached",logo=True,utilities=True,play=True)
    finally:
        panel(True)
    expect("reattached",**title)
    tap(335,303,lower=True)
    character = dict(picker="character", detail="character", zoom=True, panel=False, choices=False)
    stage = dict(picker="stage", detail="stage", zoom=True, panel=False, choices=False)
    expect("character", **character)
    tap(965,855,lower=True)
    expect("character-details", **character)
    tap(640,1000)
    expect("stage", **stage)
    tap(965,855,lower=True)
    expect("stage-details", **stage)
    tap(152,1000)
    expect("back-to-character", **character)
    tap(152,1000)
    expect("return", **title)


if __name__=="__main__":
    verify()
