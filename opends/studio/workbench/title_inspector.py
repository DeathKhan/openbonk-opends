# SPDX-License-Identifier: GPL-3.0-or-later
"""Compare a local English Play label with the center column of the upper screen."""

from functools import lru_cache
import numpy as np
from PIL import Image
import sources as src


def _mask(image):
    # Different run counts move the button vertically. The game scales this UI with
    # the viewport. Restrict inspection to 16:9 captures with the original layout.
    normalized = image.resize((960, 540), Image.Resampling.BILINEAR)
    return np.asarray(normalized.crop((438, 150, 522, 370))).min(axis=2) > 167


@lru_cache(maxsize=2)
def _glyph(path, mtime):
    image = src.picture(path)
    mask = _mask(image)[155:178]
    if 90 < mask.sum() < 950:
        return mask
    return None


def play_overlap(image):
    if image is None or image.width * 9 != image.height * 16:
        return None
    path = src.DATA / "opends-first-menu-top.png"
    if not path.is_file():
        return None
    glyph = _glyph(path, path.stat().st_mtime_ns)
    if glyph is None:
        return None
    windows = np.lib.stride_tricks.sliding_window_view(_mask(image), glyph.shape)[:, 0]
    overlap = (windows & glyph).sum((1, 2)) / (windows | glyph).sum((1, 2))
    return round(float(overlap.max()), 3)


def diagnose(image, state):
    if not state.get("live") or state.get("scene") != "Megabonk":
        return {}
    if not any(b["enabled"] and b["label"].strip().upper() == "PLAY" for b in state["buttons"]):
        return {}
    score = play_overlap(image)
    if score is None:
        return {"play": "No comparable Play capture"}
    return {
        "play": "Play visible on both screens" if score >= 0.55 else "No upper Play match",
        "overlap": score,
        "acknowledged": bool(state.get("drawnSetup")),
    }
