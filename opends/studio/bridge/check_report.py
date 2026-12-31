#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Check the lower report in an isolated English Studio Forest tier 1 run.

Victory injects the final-fight event, not a boss fight. Both cases go through
real player death, journal delivery and Android reporting. Run each separately.
"""
import argparse
import time

from check_game import encounter, flow, panel, tap, wait
from check_title import wait_for_title


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("outcome", choices=("victory", "defeat"))
    parser.add_argument("--current", action="store_true", help="End the current isolated Studio run")
    args = parser.parse_args()
    panel.check_avd()
    if not args.current:
        wait_for_title()
        tap("PLAY")
        tap("Choose Fox")
        tap("Start run")
    encounter(args.outcome)
    deadline = time.monotonic() + 20
    while flow.state()["scene"] != "Run ended":
        if time.monotonic() >= deadline:
            raise RuntimeError("No report appeared")
        time.sleep(.15)
    wait("Run details")
    # The lower report must survive the handoff to the upper Continue button.
    end = time.monotonic() + 8
    required = {args.outcome.title(), "Kills", "Bosses", "Damage", "Biggest hit"}
    while True:
        state = flow.state()
        if state["scene"] != "Run ended" or not required.issubset(state["text"]):
            raise RuntimeError((state["scene"], state["text"]))
        actions = {button["label"] for button in state["buttons"] if button["enabled"]}
        if "Run details" not in actions or actions.intersection({"Continue", "Confirm"}):
            raise RuntimeError(actions)
        if time.monotonic() >= end:
            break
        time.sleep(.35)
    tap("Run details")
    wait("Timeline")
    print("PASS", args.outcome, "report, controls and run history")


if __name__ == "__main__":
    main()
