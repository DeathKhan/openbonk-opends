# OpenBonk OpenDS

Play Megabonk on the upper screen and use the lower touchscreen for your map, route and equipment. OpenDS is a dual-screen Android edition of [OpenBonk](https://github.com/martin2844/OpenBonk).

[**Download Alpha 3 for ARM64**](https://github.com/DeathKhan/openbonk-opends/releases/tag/alpha-0.1.0-3). This build requires a compatible prepared Android OBB or `OpenBonk-data.zip`. Direct DroidDeck conversion is unavailable in this APK. You’ll need your own compatible Steam copy of Megabonk. Two-screen play needs an Android device that lets apps use both displays independently.

[Explore five scenes](https://deathkhan.github.io/openbonk-opends/) · [Follow releases](https://github.com/DeathKhan/openbonk-opends/releases) · [Report an issue](https://github.com/DeathKhan/openbonk-opends/issues)

<p align="center">
  <img src="docs/shots/run-top.png" width="600" alt="Forest combat with enemies approaching on the upper screen"><br>
  <img src="docs/shots/run-bottom.png" width="408" alt="The same moment on the lower display, with a map, compass and route controls">
</p>

*Both screens captured together during a Forest run in OpenDS on a Retroid Pocket Duo Lite Plus.*

## Bring your copy of Megabonk

Open the launcher’s **Game** tab. Your game data and save profile are separate. You can import your own files without signing in to Steam in OpenDS.

**Which option do you see?** If you see **Find in DroidDeck** or **Choose game folder**, the launcher can prepare the game on your handheld. If you see **Queue Megabonk ZIP**, use **Import prepared Android data** with a compatible `OpenBonk-data.zip` or OBB. Queuing a Steam ZIP adds text and textures but won’t enable **Play** on its own.

<img src="docs/shots/game-ready.png" width="720" alt="Game tab on the Duo after a DroidDeck import, with Play and both manual setup options visible">

Use **LT** and **RT** to switch tabs in the launcher. [Controls](docs/shots/controls.png) sets up touch and gamepad input. [Settings](docs/shots/settings.png) changes the lower screen, aspect ratio and resolution.

### Already installed in DroidDeck

Use these steps if your launcher offers **Find in DroidDeck**.

1. Finish downloading Megabonk in DroidDeck. Close the game before importing.
2. In OpenDS, choose **Find in DroidDeck**. Check that Android is showing **Megabonk_Data**, then tap **Use this folder** and **Allow**. [See the Android folder prompt](docs/shots/droiddeck-folder.png).
3. Keep the launcher open while it checks the files and prepares the game. When the data is ready, choose **Play**.

There’s no export step. After the first approval, **Use DroidDeck install** prepares the files again if needed. OpenDS keeps its own prepared copy and reads the original files without changing them. If the folder is unavailable, you can reconnect it or install manually.

### Install manually

- **Megabonk game files ZIP** opens Android’s file picker. For this option, open your Steam library and choose **Manage → Browse local files**. Zip the entire `Megabonk_Data` folder and copy the ZIP to your handheld. Open the ZIP to check that the folder itself appears at the top level. An existing compatible export works too. For files over 1 GiB, see [how to make a smaller ZIP](https://deathkhan.github.io/openbonk-opends/install/opends.html#smaller-zip).
- **Import prepared Android data** accepts a compatible `OpenBonk-data.zip` or Android OBB. Choose this option if the game data has already been converted.

If you copied the uncompressed folder instead, select **Choose game folder** when available and grant access to `Megabonk_Data`. The manual options stay available when DroidDeck is installed. You can switch game sources without changing profiles. A newly updated Steam copy may need support in a future OpenDS build.

## Choose a build

Open **Builds** on the title or pause screen. Pick one of ten presets and select **Use build**. **Customize** makes a copy you can edit. You can also open **History**, choose a run and select **Save build** to start with its gear.

<img src="docs/shots/builds-preview.png" width="560" alt="Projectile Storm selected in Builds, with required gear, preferred items and Customize">

*Builds in the desktop preview.* [How build advice and sharing work](opends/BUILDS.md)

## Use the lower screen

| To do this | Use these controls |
| --- | --- |
| Check standings | After two runs, choose **Leaderboard** in the bottom row. Use the arrows to page through scores and **B** to return. Standings are read-only. OpenDS does not submit scores or queued replays. The game’s hide-leaderboards setting still applies. |
| Check unlock requirements | Open **Unlocks**, choose a category and tap a silhouette to see what the game reveals. If a purchase is available, check the price and confirm it separately. **Back** returns to the title. |
| Choose a character | Tap **Roster** or press **X** to browse. **L1/R1** move between characters. A locked character shows its known requirements. **View in shop** opens the purchase screen. |
| Explore | Drag to pan, pinch to zoom and double-tap to recenter. Choose **Route → Stage map** for a wider view when available. |
| Adjust the map | In **Route → Markers**, tap **Tools** to move the controls left or right. Tap **Pins** to cycle through small, normal and large. Both choices are saved. |
| Find enemies | Under **Route → Markers**, choose dots, a heat map, directions or off. Boss health has its own switch. |
| Check the map while paused | **Map on top** opens the game’s map. **Map below** keeps the upper pause menu visible. |
| Plan a route | Tap a discovered landmark or hold a spot on the map for a waypoint. Open **Route** to manage them. Choose up to six stops and select **Shortest route**, or tap a stop to put it first. |
| Check a run | Choose **Run** for your health and level, **Gear** for equipment or **History** for earlier runs. |
| Pick an upgrade | The choices move below while inventory and stats stay above. Use the D-pad and **A**, or tap a card. **Game UI** puts the picker back on top. |
| Banish an upgrade | When available, choose **Banish**, then tap a new upgrade. Owned upgrades cannot be banished. **Cancel** or **B** returns to normal. Banish on an open chest applies directly to that item. |
| Compare upgrades | **Show comparison** adds stat changes and build notes to every card. **Hide comparison** hides both. Switch between **Use rows** and **Use columns** without changing your build. |
| Check a choice | **Inspect** opens **Equipped**, **Stats** and **Banished**. **Back** returns to the same offers. |
| Review a run | Open **History** to see the timeline, compare a pinned run, save a favorite or check personal bests. |
| Adjust the lower screen | Open **Settings → Panel**, or **Pause → Panel** during a run. Set map orientation, boss zoom, button placement and performance. **Quality** is the default. **Balanced** adjusts resolution under sustained load. **Eco 60** and **Battery** limit resolution and target up to 60 and 30 FPS respectively. |
| Use a controller | Hold **Select** with **Y** for Route, **X** to add the nearest available stop, **L1/R1** to zoom or the D-pad to pan. **Select + B** returns to the map. Change **Panel focus** to **Tap Select** if you prefer a toggle. |

<a href="docs/shots/panel-bottom.png"><img src="docs/shots/panel-bottom.png" width="48%" alt="Panel settings with map orientation, performance and zoom"></a>
<a href="docs/shots/journal-preview.png"><img src="docs/shots/journal-preview.png" width="48%" alt="Fox’s Forest run timeline with Save build and Personal bests"></a>

*Panel settings and a run timeline in the desktop preview.*

[Route planner](docs/shots/route-preview.png) · [Run stats](docs/shots/run-preview.png) · [Gear](docs/shots/gear-preview.png)

**Auto** uses a recognized built-in panel. A compatible DualKit version can signal when the keyboard, trackpad or another app needs it. DualKit is optional. If the map stays above after you close the other app, choose **Use lower screen** in the game menu or press **Select + Y**. Choose **Single screen** in Settings to keep the lower display free, or select a specific display manually. If a menu isn’t available below, use its original controls above.

## Keep your progress

Close the game and choose **Game → Save profile → Export profile** in the launcher. Keep the ZIP outside the app.

- **Updating the same installation?** Use **Updates → Check for updates**. If Android refuses the update, keep the current app installed and check that the new APK belongs to the same build channel.
- **Switching installations?** Export any existing destination profile first. Choose **Import profile ZIP** in the new launcher. Import replaces that account’s progress on the next launch. Check your unlocks before removing the earlier installation.

Steam Cloud is optional and starts off for new profiles. Granting access to a game folder does not connect a Steam account. Automatic save sharing through DroidDeck is unverified. Keep a separate backup when switching devices.

## Compatibility and support

The OpenDS preview reached Forest on a Retroid Pocket Duo Lite Plus. See the [Arch checks](opends/studio/ARCH-CHECKS.md) for the latest settings, encounters and screen handoff tests. A complete handheld playthrough and other dual-screen models still need verification. If something fails, send the app version, handheld model, install method and error message. Keep your saves, game files and account details private.

[OpenDS Studio on Arch](opends/studio/README.md) · [Developer guide](opends/README.md) · [Feature comparison](opends/PARITY.md) · [Test results and release checklist](opends/VERIFICATION.md) · [OpenDS license](opends/LICENSE)

OpenDS is an unofficial project. Megabonk is supplied by the player. The OpenDS module is GPL-3.0-or-later. Upstream components retain their own licenses.

The launcher, lower-screen menus and website headings use [Alagard](https://www.dafont.com/alagard.font) by Hewett Tsoi (Pix3M).
