#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Exercise the live game with the seeded Forest Studio save and English UI."""
import re
import subprocess
import time

from check_game import HERE, LOG, encounter, panel, tap, wait
from check_stage import open_character


def inventory(name, start=0):
    pattern = rf"Studio inventory {name} gold=(\d+) items=(\d+)"
    deadline = time.monotonic() + 3
    while time.monotonic() < deadline:
        matches = re.findall(pattern, LOG.read_text()[start:])
        if matches:
            return tuple(map(int, matches[-1]))
        time.sleep(.1)
    raise RuntimeError(f"No inventory snapshot for {name}")


def check_art(name, prefix):
    state, _ = wait(prefix)
    total = state["cardsAtPublish"]
    ready = state["iconsAtPublish"]
    if not total or ready != total:
        raise RuntimeError(f"Missing first-frame art in {name}: {ready}/{total}")
    if name == "shrine" and "Moai" not in state["scene"]:
        raise RuntimeError(f"Moai presented as {state['scene']}")
    print(f"{name} first-frame artwork: {ready}/{total}", flush=True)


def check_shrine(name):
    start = len(LOG.read_text())
    encounter(name)
    state, _ = wait("Ignore Offers")
    cards = [b for b in state["buttons"] if b["label"] not in ("Ignore Offers", "Game UI")]
    assert cards and any(b["enabled"] and b["cursor"] for b in cards), (name, cards)
    lines = [b["label"].splitlines() for b in cards]
    assert all(row and all(text in state["text"] for text in row) for row in lines), (name, lines)
    expected = {"random": 3, "balance": 4, "greed": 3}[name]
    assert state["shrineEffects"] == expected and state["shrineReady"] == state["shrineLive"], (name, state)
    if name == "greed":
        assert state["shrineReady"] == 3, "Missing the game's coin or skull on first paint"

    if name == "balance":
        assert len(cards) == 2 and all(len(row) == 2 and row[0].startswith("Double ") and
                                       row[1].startswith("Halve ") for row in lines), lines
        panel.adb("shell", "input", "gamepad", "keyevent", "97")
    elif name == "random":
        ranks = {"Common", "Uncommon", "Rare", "Epic", "Legendary"}
        assert len(cards) == 3 and all(len(row) == 2 and row[1] in ranks for row in lines), lines
        tap("Ignore Offers")
    else:
        trade = next(b for b in cards if "Difficulty" in b["label"])
        reward, cost = trade["label"].splitlines()
        gold_reward = int(re.fullmatch(r"Gain (\d+) Gold", reward)[1])
        assert "Difficulty" in cost
        tap(trade["label"])
        gold, items = inventory("greed-before", start)
        assert inventory("greed-after", start) == (gold + gold_reward, items)
    wait("Zoom in")


def check_shrine_catalog():
    wait("Zoom in")
    result = subprocess.check_output([HERE / "scenario.sh", "shrine-art"], text=True)
    arts = dict(line.split("\t", 1) for line in result.splitlines() if "\t" in line)
    assert len(arts) >= 31 and "missing" not in arts.values(), arts
    assert arts["shrine/gold"] == "OpenDS inline gold" and arts["shrine/Difficulty"] == "OpenDS inline skull", arts
    print(f"Resolved {len(arts)} shrine effects from the running game and panel artwork", flush=True)


def main():
    panel.check_avd()
    open_character()
    tap("Choose Fox")
    tap("Start run")
    check_shrine_catalog()
    for name in ("random", "balance", "greed"):
        check_shrine(name)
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
    check_art("merchant", "Buy ")
    price = int(re.search(r"(\d+) gold", tap("Buy "))[1])
    inventory("merchant-after")
    before, after = map(int, re.findall(r"Studio merchant gold: (\d+) -> (\d+)", LOG.read_text())[-1])
    if before-after != price:
        raise RuntimeError("Incorrect merchant price")
    for name in ("shrine", "levelup", "banish"):
        encounter(name)
        check_art(name, "Take ")
        if name == "banish":
            tap("Banish\n")
            check_art("banish targets", "Banish ")
            tap("Banish ")
        else:
            tap("Take ")
    for name in ("normal", "evil", "ghost", "crypt", "chest", "queue"):
        start = len(LOG.read_text())
        encounter(name)
        tap("Open chest")
        check_art(name, "Take")
        tap("Take")
        if name == "queue":
            check_art("queued upgrade", "Take ")
            tap("Take ")
        gold, items = inventory(name+"-before", start)
        after, count = inventory(name+"-after", start)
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
