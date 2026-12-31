#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Compare the same live level-up in both layouts, without taking an offer."""
import argparse
from check_game import encounter, panel, tap, wait
from check_title import wait_for_title

LAYOUT = ("Use rows", "Use columns")
COMPARE = ("Hide comparison", "Show comparison")


def setting(state, options):
    labels = [b["label"] for b in state["buttons"] if b["enabled"] and b["label"] in options]
    if len(labels) != 1:
        raise RuntimeError((options, labels))
    return labels[0]


def flip(state, options):
    label = setting(state, options)
    tap(label)
    return wait(options[1 - options.index(label)], timeout=3)[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--current", action="store_true", help="Use an open live level-up")
    args = parser.parse_args()
    panel.check_avd()
    if not args.current:
        wait_for_title()
        tap("PLAY")
        tap("Choose Fox")
        tap("Start run")
        encounter("levelup")
    state, _ = wait("Take ")
    revision = state["drawnOffer"]
    if not revision or state["cardsAtPublish"] < 2:
        raise RuntimeError("Expected at least two offers on the lower screen")
    initial = (setting(state, LAYOUT), setting(state, COMPARE))
    snapshots = {}
    try:
        for _ in range(2):
            for _ in range(2):
                mode = setting(state, COMPARE)
                if state["drawnOffer"] != revision:
                    raise RuntimeError("Changing the layout replaced the offer")
                cards = [b for b in state["buttons"] if b["label"].startswith("Take ")]
                if not cards or not cards[0]["cursor"]:
                    raise RuntimeError(("Lost initial focus", cards))
                if mode == "Show comparison" and any(
                        phrase in b["label"] for b in cards
                        for phrase in ("Shares ", "Equipped Lv ", "Outside this build", "Core · ", "Save a slot for ")):
                    raise RuntimeError("Hidden comparison leaked a build note")
                # Rows may page a fourth card. Compare all common on-screen slots.
                labels = [b["label"] for b in cards]
                previous = snapshots.setdefault(mode, labels)
                overlap = min(len(previous),len(labels))
                if previous[:overlap] != labels[:overlap]:
                    raise RuntimeError("Rows and columns describe different offers")
                state = flip(state, COMPARE)
            state = flip(state, LAYOUT)
    finally:
        for options, expected in zip((LAYOUT, COMPARE), initial):
            if state["drawnOffer"] == revision and setting(state, options) != expected:
                state = flip(state, options)
    print("PASS both upgrade layouts, comparison visibility and focus")


if __name__ == "__main__":
    main()
