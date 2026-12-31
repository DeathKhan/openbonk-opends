#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise the live game with the seeded Forest Studio save and English UI."""
import re
import time

from check_game import LOG, encounter, panel, tap, wait


def inventory(name):
    pattern = rf"Studio inventory {name} gold=(\d+) items=(\d+)"
    deadline = time.monotonic() + 3
    while time.monotonic() < deadline:
        matches = re.findall(pattern, LOG.read_text())
        if matches:
            return tuple(map(int, matches[-1]))
        time.sleep(.1)
    raise RuntimeError(f"No inventory snapshot for {name}")


def main():
    panel.check_avd()
    tap("PLAY")
    tap("Choose Fox")
    tap("Start run")
    for name in ("random", "balance", "greed"):
        encounter(name)
        state, _ = wait("Ignore Offers")
        if not any(b["enabled"] and b["label"] not in ("Ignore Offers", "Game UI")
                   for b in state["buttons"]):
            raise RuntimeError(f"No selectable reward in {name}")
        tap("Ignore Offers")
    encounter("microwave")
    state, _ = wait("LEAVE")
    targets = [b for b in state["buttons"] if b["enabled"] and "gold" in b["label"]]
    if len(targets) < 2:
        raise RuntimeError(targets)
    price = int(re.search(r"(\d+) gold", targets[0]["label"])[1])
    tap(targets[0]["label"])
    tap("Confirm ")
    gold, items = inventory("microwave-before")
    if inventory("microwave-after") != (gold-price, items-1):
        raise RuntimeError("Incorrect microwave charge or sacrifice")
    encounter("merchant")
    price = int(re.search(r"(\d+) gold", tap("Buy "))[1])
    inventory("merchant-after")
    before, after = map(int, re.findall(r"Studio merchant gold: (\d+) -> (\d+)", LOG.read_text())[-1])
    if before-after != price:
        raise RuntimeError("Incorrect merchant price")
    for name in ("shrine", "levelup", "banish"):
        encounter(name)
        if name == "banish":
            tap("Banish\n")
            tap("Banish ")
        else:
            tap("Take ")
    for name in ("normal", "evil", "ghost", "crypt", "chest", "queue"):
        encounter(name)
        tap("Open chest")
        tap("Take")
        if name == "queue":
            tap("Take ")
        gold, items = inventory(name+"-before")
        after, count = inventory(name+"-after")
        paid = name in ("normal", "evil", "ghost")
        if count != items+1 or (after >= gold if paid else after != gold):
            raise RuntimeError((name, gold, items, after, count))
    wait("Zoom in")
    errors = [line for line in LOG.read_text().splitlines() if "Exception:" in line]
    if errors:
        raise RuntimeError(errors[:4])
    print("Live encounter checks passed")


if __name__ == "__main__":
    main()
