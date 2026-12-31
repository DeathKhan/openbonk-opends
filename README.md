# OpenBonk OpenDS

Play Megabonk on the upper screen and use the lower touchscreen for your map, route and equipment. OpenDS is a dual-screen Android edition of [OpenBonk](https://github.com/martin2844/OpenBonk).

[**Download Alpha 12 APK**](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.12/OpenBonk-OpenDS.apk) · [Release notes and checksum](https://github.com/DeathKhan/openbonk-opends/releases/tag/v0.1.0-alpha.12) · [See both screens](https://deathkhan.github.io/openbonk-opends/)

**Before you download** — Alpha 12 runs on ARM64 Android and needs a compatible Android OBB or `OpenBonk-data.zip` prepared from your own copy of Megabonk. A Steam or DroidDeck installation alone won’t work. DualKit is optional.

<p align="center">
  <img src="docs/shots/run-top.png" width="600" alt="Forest combat with enemies approaching on the upper screen"><br>
  <img src="docs/shots/run-bottom.png" width="408" alt="The same moment on the lower display, with a map, compass and route controls">
</p>

*Both screens captured together during a Forest run in OpenDS on a Retroid Pocket Duo Lite Plus.*

## Start playing

1. Install the APK and open **Game → Import prepared Android data**.
2. Pick your OBB or `OpenBonk-data.zip` in Android’s file picker. Leave the ZIP compressed.
3. Wait for **Game files: ready** and press **Play**. You can play offline without signing in.

<img src="docs/shots/alpha12-game.png" width="720" alt="Alpha 12 showing existing Android data ready and Play enabled">

**Queue Megabonk ZIP** supplies text and textures. It cannot prepare a playable installation by itself. Direct DroidDeck import is available only in builds with a converter. [Check file requirements and setup options](https://deathkhan.github.io/openbonk-opends/install/opends.html).

Coming from the preview? [Back up your save profile](#keep-your-progress) before switching installations.

## Return to both screens

If another app takes the lower display, your map or upgrade choices move up. With [DualKit 0.1.35](https://github.com/DeathKhan/DualKit/releases/tag/v0.1.35), swipe up on the lower display and tap the **OpenBonk OpenDS** name or icon labeled **Restore both screens**. The other app stays open in the background. **Move down** moves the whole game instead.

<img src="docs/shots/restore-panel.png" width="420" alt="Restore both screens under the OpenBonk OpenDS name in the DualKit switcher">

Without DualKit, return the lower display to Home. If the map stays above, choose **Use lower screen** in the game menu. **Settings → Single screen** keeps the lower display free.

## Compare upgrades

Inventory and stats stay above while the choices open below. Press the D-pad and **A** or tap an offer. **Inspect** lets you check your gear without losing the choices.

<p align="center">
  <img src="docs/shots/upgrade-top.png" width="600" alt="Inventory and stats flanking the Forest run"><br>
  <img src="docs/shots/upgrade-bottom.png" width="408" alt="Silver Tome, Firestaff and Golden Tome compared on the lower display">
</p>

## Choose a build

Open **Builds** on the title or pause screen. Pick one of ten presets and select **Use build**. **Customize** makes a copy you can edit. You can also open **History**, choose a run and select **Save build** to start with its gear.

<img src="docs/shots/builds-preview.png" width="560" alt="Projectile Storm selected in Builds, with required gear, preferred items and Customize">

*Builds in the desktop preview.* [How build advice and sharing work](opends/BUILDS.md)

## Use the lower screen

**Tested on the Pocket Duo Lite Plus.** The logo and its animated line stay above while the title menu, Settings, Language and Quests open below.

<a href="docs/shots/locked-character.png"><img src="docs/shots/locked-character.png" width="48%" alt="Calcium silhouette with progress toward defeating 1,000 skeletons"></a>
<a href="docs/shots/quest-focus.png"><img src="docs/shots/quest-focus.png" width="48%" alt="Quest categories and objective progress on the lower screen"></a>

| To do this | Use these controls |
| --- | --- |
| Choose a character | Pick a portrait, skin and hat on the upper left. Your character stays in view on the right. The lower screen shows abilities, records or an unlock requirement as you browse. Choose **Continue** when ready. [Upper controls](docs/shots/character-top.png) · [Lower character sheet](docs/shots/character-bottom.png) |
| Choose a stage | Choose the map, tier, challenge and music on the upper left. **Start run** occupies the same spot as **Continue**. Highlight a locked stage or tier to read its requirement below. Use **L1/R1** to move between unlocked maps and **B** to go back. [Upper controls](docs/shots/stage-top.png) · [Lower stage details](docs/shots/stage-bottom.png) |
| Check standings | After two runs, choose **Leaderboard** in the bottom row. Use the arrows to page through scores and **B** to return. Standings are read-only. OpenDS does not submit scores or queued replays. The game’s hide-leaderboards setting still applies. |
| Check unlock requirements | Open **Unlocks**, choose a category and tap a silhouette to see what the game reveals. If a purchase is available, check the price and confirm it separately. **Back** returns to the title. |
| Check a quest | Open **Quests** below, choose a category and select an objective to see its progress and reward. Choose **Claim** when ready. **Back** returns to the list. |
| Change language | Choose **Language** on the lower screen. Use **L1/R1** or the arrows to turn pages. Choose a language and press **Back**. |
| Explore | Drag to pan, pinch to zoom and double-tap to recenter. Choose **Route → Stage map** for a wider view when available. |
| Adjust the map | In **Route → Markers**, tap **Tools** to move the controls left or right. Tap **Pins** to cycle through small, normal and large. Both choices are saved. |
| Find enemies | Under **Route → Markers**, choose dots, a heat map, directions or off. Boss health has its own switch. |
| Keep north at the top | Choose **Settings → Panel → Map orientation → North up**, or **Pause → Panel → Map orientation** during a run. **Heading up** rotates the map with your character. Moving only the camera keeps the map steady. |
| Pause a run | Use the lower screen to resume, open Settings, restart or exit. The stage, inventory and stats stay above. If another app opens below, the game’s pause buttons return above. [Upper screen](docs/shots/alpha12-pause-top.png) · [Lower controls](docs/shots/alpha12-pause-bottom.png) |
| Check the map while paused | Choose **Map** to open it below. **Map on top** opens the full-size game map. **Back** returns to pause. |
| Plan a route | Tap a discovered landmark or hold a spot on the map for a waypoint. Open **Route** to manage them. Choose up to six stops and select **Shortest route**, or tap a stop to put it first. |
| Check a run | Choose **Run** for your health and level, **Gear** for equipment or **History** for earlier runs. |
| Pick an upgrade | The choices move below while inventory and stats stay above. Use the D-pad and **A**, or tap a card. **Game UI** puts the picker back on top. |
| Banish an upgrade | When available, choose **Banish**, then tap a new upgrade. Owned upgrades cannot be banished. **Cancel** or **B** returns to normal. Banish on an open chest applies directly to that item. |
| Compare upgrades | Columns are the default. **Show comparison** adds stat changes and build notes to every card. **Hide comparison** hides both. Switch between **Use rows** and **Use columns** without changing your build. |
| Check a choice | **Inspect** opens **Equipped**, **Stats** and **Banished**. **Back** returns to the same offers. |
| Review a run | Open **History** to see the timeline, compare a pinned run, save a favorite or check personal bests. |
| Adjust the lower screen | Open **Settings → Panel**, or **Pause → Panel** during a run. Set map orientation, boss zoom, button placement and performance. **Quality** is the default. **Balanced** adjusts resolution under sustained load. **Eco 60** and **Battery** limit resolution and target up to 60 and 30 FPS respectively. |
| Use a controller | Hold **Select** with **Y** for Route, **X** to add the nearest available stop, **L1/R1** to zoom or the D-pad to pan. **Select + B** returns to the map. Change **Panel focus** to **Tap Select** if you prefer a toggle. |

<a href="docs/shots/panel-bottom.png"><img src="docs/shots/panel-bottom.png" width="48%" alt="Panel settings with map orientation, performance and zoom"></a>
<a href="docs/shots/journal-preview.png"><img src="docs/shots/journal-preview.png" width="48%" alt="Fox’s Forest run timeline with Save build and Personal bests"></a>

*Panel settings and a run timeline in the desktop preview.*

[Route planner](docs/shots/route-preview.png) · [Run stats](docs/shots/run-preview.png) · [Gear](docs/shots/gear-preview.png)

## Keep your progress

Close the game and choose **Game → Save profile → Export profile** in the launcher. Keep the ZIP outside the app.

- **Updating the same installation?** Choose **Check for updates** in the launcher, or install the [Alpha 12 APK](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.12/OpenBonk-OpenDS.apk) manually. If Android refuses the update, keep the current app installed and check that the new APK belongs to the same build channel.
- **Switching installations?** Export any existing destination profile first. Choose **Import profile ZIP** in the new launcher. Import replaces that account’s progress on the next launch. Check your unlocks before removing the earlier installation.

The DroidDeck folder connection reads game files. Automatic save sharing through DroidDeck is unavailable in Alpha 12. OpenDS offers its own optional Steam Cloud sign-in, with sync off for new profiles. Profile ZIPs are the tested way to move progress between OpenDS installations.

## Compatibility and support

The [Retroid Pocket Duo Lite Plus test record](opends/release/DUO-CHECKS.md) covers installation, gameplay, performance and restoring the lower panel. See the [Arch checks](opends/studio/ARCH-CHECKS.md) for the latest settings, encounters and screen handoff tests. A complete handheld playthrough and other dual-screen models still need verification. If something fails, send the app version, handheld model, install method and error message. Keep your saves, game files and account details private.

[OpenDS Studio on Arch](opends/studio/README.md) · [Developer guide](opends/README.md) · [Feature comparison](opends/PARITY.md) · [Test results and release checklist](opends/VERIFICATION.md) · [OpenDS license](opends/LICENSE)

OpenDS is an unofficial project. Megabonk is supplied by the player. The OpenDS module is GPL-3.0-or-later. Upstream components retain their own licenses.

The launcher, lower-screen menus and website headings use [Alagard](https://www.dafont.com/alagard.font) by Hewett Tsoi (Pix3M).
