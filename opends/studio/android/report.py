# SPDX-License-Identifier: GPL-3.0-or-later
"""Write a portable, offline review of the actual emulator captures."""
import base64
from html import escape
import json
from pathlib import Path
import sys

STEPS = {
    "dual": ("Title on two screens", "The logo stays above. Play and the utility buttons appear below."),
    "detached": ("Lower display disconnected", "Unity restores the menu on the upper screen."),
    "reattached": ("Lower display reconnected", "The menu moves below once the panel draws."),
    "character": ("Play tapped below", "The roster opens above and character details open below."),
    "character-details": ("Character details", "Tapping the summary keeps the character selection open."),
    "stage": ("Stage selection", "The upper left holds the map choices. The character is visible beside them and the lower screen shows terrain details."),
    "stage-details": ("Terrain details", "Tapping the summary keeps the chosen stage open."),
    "back-to-character": ("Back from Stage", "The upper Back button returns to the character roster."),
    "return": ("Back from Character", "The title returns with its controls on the lower display."),
}


def write(folder):
    records = json.loads((folder/"checks.json").read_text())
    passed = sum(r["passed"] for r in records.values())
    sections = []
    for key, record in records.items():
        heading, detail = STEPS[key]
        frames = []
        for suffix, name in (("top","Upper screen"),("bottom","Lower screen")):
            image=folder/f"{key}-{suffix}.png"
            if suffix=="bottom" and key=="detached":
                continue
            data=base64.b64encode(image.read_bytes()).decode("ascii")
            frames.append(f'<figure><figcaption>{name}</figcaption><img src="data:image/png;base64,{data}" alt="{name} · {heading}"></figure>')
        status = "" if record["passed"] else '<strong>Failed</strong>'
        failures = [f"{k} expected {v}, observed {record['actual'].get(k)}"
                    for k,v in record["expected"].items() if record["actual"].get(k)!=v]
        notes = f'<p>{escape(", ".join(failures))}</p>' if failures else ""
        sections.append(f'<section><h2>{heading} {status}</h2><p>{detail}</p>{notes}<div>{"".join(frames)}</div></section>')
    html = f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OpenDS · Android menu checks</title>
<style>
*{{box-sizing:border-box}} body{{margin:0 auto;background:#121515;color:#eef2f0;font:16px/1.45 system-ui;max-width:1380px;padding:clamp(16px,3vw,42px)}}
h1,h2,p,figure{{margin:0}} h1{{font-size:clamp(26px,3vw,42px)}} h2{{font-size:22px}} p,figcaption{{color:#b8c4c0}} p{{margin-top:.35em}}
section{{border-top:1px solid #35433f;padding-top:22px;margin-top:32px}} div{{display:grid;grid-template-columns:4fr 3fr;gap:18px;margin-top:14px}}
figcaption{{font-size:14px;margin-bottom:6px}}img{{display:block;width:100%;height:auto}}strong{{color:#ff9e85}}
@media(max-width:700px){{div{{grid-template-columns:1fr}}}}
</style><main><h1>OpenDS on Android</h1>
<p>{passed} of {len(STEPS)} checks passed · Arch emulator · 1920 × 1080 and 1280 × 960</p>
{''.join(sections)}</main></html>"""
    (folder/"review.html").write_text(html,encoding="utf-8")


if __name__=="__main__":
    write(Path(sys.argv[1]))
