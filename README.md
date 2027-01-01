# OpenBonk OpenDS

Play Megabonk on the upper screen. Track a chest on the map below, then compare your next upgrade while your inventory stays in view. OpenDS is a dual-screen Android edition of [OpenBonk](https://github.com/martin2844/OpenBonk).

[**Download Alpha 21 APK**](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.21/OpenBonk-OpenDS.apk) · [Release notes and checksum](https://github.com/DeathKhan/openbonk-opends/releases/tag/v0.1.0-alpha.21) · [See both screens](https://deathkhan.github.io/openbonk-opends/)

The Alpha 21 public APK runs on ARM64 Android and installs directly from your **DroidDeck** copy of Megabonk on-device — no PC build required. It also accepts a prepared Megabonk `.obb` or `OpenBonk-data.zip`. DualKit is optional.

<p align="center">
  <img src="docs/shots/run-top.png" width="600" alt="Forest combat with enemies approaching on the upper screen"><br>
  <img src="docs/shots/run-bottom.png" width="408" alt="The same moment on the lower display, with a map, compass and route controls">
</p>

*Both screens captured together during a Forest run in OpenDS on a Retroid Pocket Duo Lite Plus.*

## Start playing

**With DroidDeck (recommended):**

1. Install Megabonk from your Steam library in **DroidDeck**.
2. Install the [Alpha 21 APK](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.21/OpenBonk-OpenDS.apk) and open the **Game** tab.
3. Tap **Install from DroidDeck** and approve the game folder once. OpenDS converts your Steam files on-device (preserving full mipmaps, distance fog and GPU-instanced Vulkan shaders). When **Game files: ready** appears, press **Play**. You can play offline.

**With a prepared Android file:** copy your compatible `.obb` or `OpenBonk-data.zip` to **Downloads**, tap **Import prepared Android data**, and press **Play** once ready.

<img src="docs/shots/alpha21-game.png" width="720" alt="Alpha 21 Game tab showing Data ready from DroidDeck and Play enabled">

*The Alpha 21 Game tab after installing from DroidDeck.* [Setup and troubleshooting](https://deathkhan.github.io/openbonk-opends/install/opends.html) · [Bring over a DroidDeck save](#keep-your-progress)

## Character, stage and pause

| In Alpha 21 | Upper screen | Lower screen |
| --- | --- | --- |
| Title | Centered Megabonk logo and animated tagline over the live Forest scene. | **Quest progress** dashboard with live progress bars, **Play**, **Quests** and **Menu**. |
| Character | Choose a portrait, skin or hat on the left (square 1:1 portraits). Your character stays in view on the right. | Read their weapon, passive ability and records, or the requirement for a locked character. |
| Stage | Choose the map, tier, challenge and music with square stage icons. **Start run** is where **Continue** was. Use **L1/R1** to browse unlocked maps and **B** to go back. | Read the highlighted stage’s description, tier records or unlock requirement. |
| Pause | Keep the stage, inventory and stats in view. If another app takes the lower display, the pause actions return here. | One set of buttons handles Resume, Map, Settings, Restart and Exit. Four bright corners mark focus. Press Down from **Resume** to reach **Map**. |

<p align="center">
  <a href="docs/shots/character-top.png"><img src="docs/shots/character-top.png" width="53%" alt="Upper screen character roster with square portraits and Fox standing in camp"></a>
  <a href="docs/shots/character-bottom.png"><img src="docs/shots/character-bottom.png" width="40%" alt="Lower screen showing Fox's Firestaff, RNG Blessing and run records"></a>
</p>

[See both screens for character selection, stage selection and pause](https://deathkhan.github.io/openbonk-opends/#run-setup).

## Return to both screens

If another app takes the lower display, your map or upgrade choices move up. With [DualKit 0.1.35](https://github.com/DeathKhan/DualKit/releases/tag/v0.1.35), swipe up on the lower display and tap the **OpenBonk OpenDS** name or icon labeled **Restore both screens**. The other app stays open in the background. **Move down** moves the whole game instead.

<img src="docs/shots/restore-panel.png" width="420" alt="Restore both screens under the OpenBonk OpenDS name in the DualKit switcher">

With the Alpha 13 personal installer and DualKit 0.1.38, the switcher has a button next to **OpenBonk OpenDS**. Choose **Top only** to free the lower display or **Use both** to restore the companion. This changes the current game session. The next launch uses your saved display setting. [DualKit 0.1.38](https://github.com/DeathKhan/DualKit/releases/tag/v0.1.38)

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

<details>
<summary>Map, menu and controller shortcuts</summary>

| To do this | Use these controls |
| --- | --- |
| Check standings | After two runs, choose **Leaderboard** in the bottom row. Use the arrows to page through scores and **B** to return. Standings are read-only. OpenDS does not submit scores or queued replays. The game’s hide-leaderboards setting still applies. |
| Check unlock requirements | Open **Unlocks**, choose a category and tap a silhouette to see what the game reveals. If a purchase is available, check the price and confirm it separately. **Back** returns to the title. |
| Check a quest | Open **Quests** below, choose a category and select an objective to see its progress and reward. Choose **Claim** when ready. **Back** returns to the list. |
| Change language | Choose **Language** on the lower screen. Use **L1/R1** or the arrows to turn pages. Choose a language and press **Back**. |
| Explore | Drag to pan, pinch to zoom and double-tap to recenter. Choose **Route → Stage map** for a wider view when available. |
| Adjust the map | In **Route → Markers**, tap **Tools** to move the controls left or right. Tap **Pins** to cycle through small, normal and large. Both choices are saved. |
| Find enemies | Under **Route → Markers**, choose dots, a heat map, directions or off. Boss health has its own switch. |
| Keep north at the top | Choose **Settings → Panel → Map orientation → North up**, or **Pause → Panel → Map orientation** during a run. **Heading up** rotates the map with your character. Moving only the camera keeps the map steady. |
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

</details>

<a href="docs/shots/panel-bottom.png"><img src="docs/shots/panel-bottom.png" width="48%" alt="Panel settings with map orientation, performance and zoom"></a>
<a href="docs/shots/journal-preview.png"><img src="docs/shots/journal-preview.png" width="48%" alt="Fox’s Forest run timeline with Save build and Personal bests"></a>

*Panel settings and a run timeline in the desktop preview.*

[Route planner](docs/shots/route-preview.png) · [Run stats](docs/shots/run-preview.png) · [Gear](docs/shots/gear-preview.png)

## Keep your progress

Close the game and open the **Game** tab in the launcher.

- **Copy progress between DroidDeck and OpenDS.** Under **Save profile**, choose **Sync DroidDeck saves**. Grant access to Megabonk’s **Saves** folder. **Import from DroidDeck** brings that progress into OpenDS. **Export to DroidDeck** sends OpenDS progress the other way. You confirm each transfer. [Folder selection, conflicts and backups](https://deathkhan.github.io/openbonk-opends/install/opends.html#droiddeck-saves).
- **Move between OpenDS installations.** Choose **Export profile** and keep the ZIP outside the app. Back up any destination profile first, then choose **Import profile ZIP** in the new launcher. Import replaces the selected account’s progress at the next launch. Check your unlocks before removing the earlier installation.
- **Update this installation.** Choose **Updates → Check for updates**, or install the [Alpha 21 APK](https://github.com/DeathKhan/openbonk-opends/releases/download/v0.1.0-alpha.21/OpenBonk-OpenDS.apk) over the current version.

OpenDS also offers its own Steam Cloud sign-in. Cloud sync starts off for new profiles.

## Compatibility and support

The [Retroid Pocket Duo Lite Plus test record](opends/release/DUO-CHECKS.md) covers installation, gameplay, performance and restoring the lower panel. See the [Arch checks](opends/studio/ARCH-CHECKS.md) for the latest settings, encounters and screen handoff tests. A complete handheld playthrough and other dual-screen models still need verification. If something fails, send the app version, handheld model, install method and error message. Keep your saves, game files and account details private.

[OpenDS Studio on Arch](opends/studio/README.md) · [Developer guide](opends/README.md) · [Feature comparison](opends/PARITY.md) · [Test results and release checklist](opends/VERIFICATION.md) · [OpenDS license](opends/LICENSE)

OpenDS is an unofficial project. Megabonk is supplied by the player. The OpenDS module is GPL-3.0-or-later. Upstream components retain their own licenses.

The launcher, lower-screen menus and website headings use [Alagard](https://www.dafont.com/alagard.font) by Hewett Tsoi (Pix3M).
