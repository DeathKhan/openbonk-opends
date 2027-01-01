# OpenBonk OpenDS

Dual-screen Android port of Megabonk, based on [OpenBonk](https://github.com/martin2844/OpenBonk). Play up top while your live map, route planner, menus, and upgrade choices run on the lower screen.

[**Download Alpha 31 APK**](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.31/OpenBonk-OpenDS.apk) · [Release notes & SHA-256](https://github.com/DeathKhan/openbonk-opends/releases/tag/v0.1.0-alpha.31) · [Website](https://deathkhan.github.io/openbonk-opends/)

<p align="center">
  <img src="docs/shots/run-top.png" width="600" alt="Forest run on upper screen"><br>
  <img src="docs/shots/run-bottom.png" width="408" alt="Live map and route controls on lower screen">
</p>

## Setup

**From DroidDeck (recommended):**

1. Install Megabonk from Steam in **DroidDeck**.
2. Install the [Alpha 31 APK](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.31/OpenBonk-OpenDS.apk) and open the **Game** tab.
3. Tap **Install from DroidDeck**, approve Megabonk's folder, wait ~15–20 seconds for conversion, and press **Play**.

**Manual import:** Copy a compatible `.obb` or `OpenBonk-data.zip` to **Downloads** and use **Import prepared Android data** (or zip your PC `Megabonk_Data` folder and use **Megabonk game files ZIP**).

<img src="docs/shots/alpha21-game.png" width="720" alt="Launcher Game tab ready to play">

[Full setup & save sync guide](https://deathkhan.github.io/openbonk-opends/install/opends.html)

## Dual-screen layout

- **Gameplay**: Live minimap with touch pan/zoom, North up or Heading up, enemy radar, boss auto-zoom, and a 6-stop route planner.
- **Upgrades & encounters**: Level-up offers, chests, shrines, and microwaves move below with stat diffs, banish/skip/refresh, and build presets while your inventory and stats stay visible up top.
- **Character & stage select**: Pick characters, skins, hats, maps, and tiers up top while weapon details, passives, and records follow below.
- **Menus & pause**: Quests, Shop, Unlocks, Language, History, Settings, and Pause all run on the lower screen with touch or D-pad.

<p align="center">
  <a href="docs/shots/character-top.png"><img src="docs/shots/character-top.png" width="53%" alt="Character select on upper screen"></a>
  <a href="docs/shots/character-bottom.png"><img src="docs/shots/character-bottom.png" width="40%" alt="Character details on lower screen"></a>
</p>

<p align="center">
  <img src="docs/shots/upgrade-top.png" width="600" alt="Inventory and stats on upper screen"><br>
  <img src="docs/shots/upgrade-bottom.png" width="408" alt="Upgrade offers on lower screen">
</p>

<p align="center">
  <a href="docs/shots/locked-character.png"><img src="docs/shots/locked-character.png" width="48%" alt="Locked character progress on lower screen"></a>
  <a href="docs/shots/quest-focus.png"><img src="docs/shots/quest-focus.png" width="48%" alt="Quests on lower screen"></a>
</p>

## DualKit support

OpenDS integrates with [DualKit](https://github.com/DeathKhan/DualKit/releases) for dual-screen multitasking. Swipe up on the lower screen to toggle **OpenBonk OpenDS** between **Top only** and **Use both**, or open another app below while the game moves its controls to the upper screen.

<img src="docs/shots/restore-panel.png" width="420" alt="DualKit switcher showing OpenBonk OpenDS">

Without DualKit, you can use **Settings → Single screen** or return the lower display to Home.

## Builds & history

Pick from 10 build presets (or customize your own) under **Builds** to get inline hints during level-ups, and review past runs or save a run's gear as a build under **History**.

<p align="center">
  <a href="docs/shots/builds-preview.png"><img src="docs/shots/builds-preview.png" width="48%" alt="Build presets"></a>
  <a href="docs/shots/journal-preview.png"><img src="docs/shots/journal-preview.png" width="48%" alt="Run history timeline"></a>
</p>

<details>
<summary>Controller & map shortcuts</summary>

- **Map**: Drag to pan, pinch to zoom, double-tap to recenter, tap landmarks or long-press to pin stops.
- **Gamepad on lower screen**: Hold **Select** + **Y** (Route), **X** (add nearest stop), **L1/R1** (zoom), **D-pad** (pan), **B** (back to map). Switch **Panel focus** to **Tap Select** in Settings if you prefer a toggle.
- **Panel settings**: **Settings → Panel** (or **Pause → Panel**) for North up / Heading up, boss auto-zoom, radar, tool side, and performance profiles.

</details>

## Saves & updates

- **DroidDeck save sync**: Close the game, then open **Game → Save profile → Sync DroidDeck saves** to import or export in either direction (automatic backups included).
- **Profile ZIPs**: Export/import profiles under **Game → Save profile**.
- **Updates**: Install the latest APK over your current install, or use **Updates → Check for updates**.

## License

OpenDS is unofficial and requires your own copy of Megabonk. The OpenDS module is licensed under [GPL-3.0-or-later](opends/LICENSE); upstream components keep their original licenses. Headings and menus use [Alagard](https://www.dafont.com/alagard.font) by Hewett Tsoi.
