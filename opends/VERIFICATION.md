# OpenDS verification record

**30 December 2026 · Retroid Pocket Duo Lite Plus**

The independent ARM64 player reached Forest on both displays. The lower panel showed the live map, equipment and upgrades. The launcher and gameplay captures here come from a private OpenDS build. Keep the existing installation until progress has been restored and checked.

See the [signed install, gameplay and performance checks](release/DUO-CHECKS.md).

## Arch replay and the title screen

The [flow runner](preview/README.md) completed 79 actions across ten scenarios on the Arch emulator. These assertions exercise lower-panel responses to supplied game state. A reference panel can remain on another tab even when the OpenDS assertion passes. Review the paired images before making a visual comparison. The independent flow tests also passed 512 display combinations, six action checks and six report transitions.

The archived first-menu captures are both 1920 × 1080. Both show a dark Play outline, beveled bottom edge and four white controller focus corners. The later OpenDS capture has extra entries from progression. See [the run thresholds](PARITY.md#title-comparison) before comparing different saves.

The later temporary encounter probe reached stage selection only. It was replaced without launching the clean preview. The clean APK passed ARM64, managed metadata, asset and package checks. Chest and merchant transactions on that handheld build remain unverified.

## Studio on Arch

The [workbench](studio/README.md) opened all 19 panel presets. The Linux player used the RTX 5080 and displayed the actual Android lower panel via the local bridge. The title rail disappeared only after acknowledgement, returned when the panel left the foreground and disappeared after fresh commands arrived. The progressed preset loaded current rankings. The bottom shortcut showed rank, name and kills, paged forward and returned on B. Fresh hid the shortcut.

A live Forest test bought an item priced at 141 gold. The inventory went from 500 test gold to 359. The same run exercised Banish, a new upgrade, opening a chest, taking the reward and leaving the Greed Shrine. These are actions in a disposable profile. Studio supplied the encounters and test balance.

The x86-64 Android build passed five checks on separate 1920 × 1080 and 1280 × 960 displays. They covered the initial title, detached fallback, restored title, Play and Back. The APK was scanned for preview-only code. The emulator used software graphics and provides no evidence of ARM power consumption.

## Lower-screen decisions on the Duo

The final private ARM64 preview in this pass has SHA-256 `ee45354ecb596eb58a32b160591a9a05a8400a617cdc639630ee8f86aae26f5f`. The installed package matched the checked APK. The launcher still used the existing game data. No character was granted, and no purchase or refund was made. The final build was checked through the title, character, roster and Unlocks flows. The run checks below used earlier builds from the same pass.

| Check | Evidence from this pass |
| --- | --- |
| Title | On the lower screen, Play has the metal frame at rest. Tapping it opened Fox. Unlocks opened the character grid. Once the leaderboard loaded above, Play stayed first below. |
| Character selection | R1 moved from Fox through Sir Oofie to Calcium. Fox’s description, weapon and passive moved below. Opening Roster with X restored the details above. Tapping Calcium showed the requirement of 1,000 skeletons and the current count of zero. Hidden slots disclosed no names or equipment. Choosing Fox advanced to Forest and Tier 1. |
| Unlocks | The game revealed two requirements for Athena and two for Noelle on page two. The Weapons tab cleared the character selection. Selecting Firestaff showed its description below and useful stats above. The lower Back button returned to the title with seven silver remaining. |
| Stage | Requirements showed the two locked maps’ conditions. Controller B returned to the same stage. |
| Level up | The lower panel drew three matching offers. Inventory and stats stayed visible above. Game UI restored the upper picker. With the picker hidden again, tapping its old position neither took a card nor opened a tooltip. |
| Input | Moving down highlighted the second card. Up then A selected Firestaff and restored the map. In another run, tapping Take in Compare also upgraded Firestaff. Controller checks used Android gamepad key events sent to the game. |
| Display handoff | Clock took the bottom display mid-choice. All three cards appeared above. They moved back below after Clock closed and the game regained focus. |
| Banish | Temporary tools in the preview supplied charges. An owned Firestaff was ineligible. B closed Compare first, then canceled Banish without a selection. Banishing a new tome resumed play without equipping it. |
| Cost | The second Banish displayed 5 gold. Banishing Regen Tome took the balance from 21 to 16 and returned to the map. Reroll took 5 gold from a balance of 9. The 25-gold action was disabled with 4 left. |
| Combat | Forest showed live enemy positions and density. The three-boss case and effect timing only used samples on Arch. |

Temporary charge, XP pickup and run-stat test packages were removed from the isolated preview and the player was restarted. Only the pre-existing map scanner folder remained.

A chest uses the game’s direct Banish handler. The chest and merchant controls were exercised with sample data. The live chest action, merchant purchase, shop confirmation, refund and boss timers still need device checks. The final preview skips leaderboard submission. The earlier base player could queue a score after a run ended. Delivery of any earlier score was not verified.

## What was running

| Build | What it established |
| --- | --- |
| Earlier Bonk Duo, installed copy | Reference for behavior and save backup. The progression and stats files matched the pre-test backup after the tests. |
| Earlier Bonk Duo, separate test installation | A fresh manual ZIP reached Forest and game over. It supplied a baseline for comparison. |
| Earlier OpenDS import test | Android folder authorization, ZIP and OBB selection, validation, conversion, restart and source selection. This test stopped at Play. |
| OpenDS panel probe | Independent ARM64 library, Android host and simulated game state. No game engine or player save. |
| OpenDS private Unity player | A separate preview package with its own files and a disposable profile. All five screenshot pairs in the gallery were captured in the running player on the Duo. |

The original installation remains on the device. The temporary interface and panel probes were removed. Device administration was used for deployment, input automation, screenshots and backup. The importer used Android’s file picker and private storage without root or broad storage access.

## Independent player

The Linux and Windows conversions each replaced 63 individual and 248 packed audio clips. They restored the same 373,532,977-byte Android expansion, SHA-256 `a8fd94fa1b325e846e3adbdcf4cb888fba223c28361dd4adce843fad87c2cff1`. The game's data came from local Steam copies and a fresh Unity export. The older dual-screen APK and its native libraries were not used for this build.

- **Manual Android data.** In the Linux preview, selecting the prepared expansion enabled Play. The lower display handled the warning, Play, character selection and Start run. I confirmed Fox on the upper display. During Forest, tapping three landmarks and sorting the route connected them on the live map. An upgrade taken from the lower display moved Firestaff from level 1 to 2. Run, Gear, Pause and the item catalog followed the live state.
- **DroidDeck.** On a fresh installation of the combined preview, [Find in DroidDeck](../docs/shots/setup.png) opened the correct folder. After [Android permission](../docs/shots/droiddeck-folder.png) the launcher prepared the installed Windows copy in about three minutes. Its on-device SHA-256 matched both host builds above. After a force-stop and restart the [Game tab](../docs/shots/game-ready.png) still identified DroidDeck and enabled Play. Starting from that data reached Forest again. The [pause screen](../docs/shots/pause-bottom.png) separated the map destinations and correctly excluded the weapon count from the menu. On another launch the stage displayed the prior run. Map below left the pause statistics visible on top. Map on top opened the full game map.
- **Live labels.** In the first build the inline stat arrow appeared as a missing character. The game uses a TextMesh Pro sprite for that glyph. The combined build showed the direction of every change and only one New label on each offer. [Comparing Agility Tome and Firestaff](../docs/shots/compare-preview.png) showed the same values as the upper screen. Tapping Take for Firestaff was reflected in [Gear](../docs/shots/gear-preview.png) as level 2.
- **Build boundary.** The generic runtime passed the APK audit. The private test player deliberately contains a conversion template, so it is ineligible for release. Separate checks verified its package ID, test signature, archive integrity, fonts and attribution, native library and managed bootstrap. The build uses a local test key. No public signing key or player files are in the repository.

## Earlier launcher-only import results

DroidDeck had the Windows Steam build 21750826 of app 3405340. All 39 required files matched the inventory, covering 404,514,466 bytes. The Windows and Linux data folders also passed validation on the build host.

1. **DroidDeck folder.** On an empty installation, choose Find in DroidDeck and authorize Megabonk_Data. Verify the installation and prepare it. Force-stop and reopen. The ready state, Play and both manual choices remained available. The separate provider probe could read the files again after process death.
2. **Prepared Android data.** Remove the test app’s data and its prepared bundle. Import an existing compatible OBB through the file picker without a folder grant. This path accepts a prepared file without running conversion.
3. **Manual ZIP.** Start empty again and select the Steam ZIP directly from local storage. No previous folder authorization or Steam sign-in was needed.

All three produced the same 357 MiB bundle. Its SHA-256 was `5e57197c6ed213095b3dc66fb518b9d1cfd6318d8961baed50a7a187383e445d`. The earlier reference import produced the same digest. No player data is included here.

The earlier launcher-only test used the converter compiled from source and matching conversion templates from an earlier local test build. These templates are excluded from public artifacts. A reproducible, distributable preparation path is a release requirement. The experiment covers this Steam version and the tested OBB. Repeat with a prepared ZIP, removable storage, revoked access, an interrupted conversion and a reboot.

## App identity and update checks

The Duo showed the orange OpenBonk openDS wordmark in the circular system icon and the golden dual-screen illustration on the Game tab. The preview’s Updates page does not offer public APKs. Both update paths and the download check use the same [package and release policy](../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherUpdatePolicy.java). The published feed inspected on 30 December still pointed at an upstream OpenBonk build. The production policy rejected that response. The empty OpenDS manifest in this checkout returned no release. An actual signed update still needs an end-to-end test.

## How the earlier library informed OpenDS

The earlier native library was inspected with Ghidra, including decompilation of its 12 public entry points and selected helpers. The Android renderer and its callers were also examined with JADX and compared with paired captures. Map controls, page transitions, selection feedback, type and icon presentation live largely in the Android layer. Matching the native calls alone leaves those behaviors untested. The table maps entry points to responsibilities. See the [feature comparison](PARITY.md) for missing behavior, evidence limits and test cases. OpenDS uses its own interfaces and source. No decompiler output, original library or binary patch is included. This is compatibility research, with no claim of clean-room provenance.

| Earlier entry | Responsibility | Where to verify it in OpenDS |
| --- | --- | --- |
| `version` | Return the revision of the active rows (0x31360) | [Choice tokens](unity/OpenDsChoices.cs) and [confirmation invalidation](android/OpenDsPages.java) |
| `explored` | Check visibility of a world position | [Grid lookup](native/survey.c), including bounds |
| `survey` | Filter and order discovered targets | [Survey](unity/OpenDsSurvey.cs) and native distance tests |
| `landmark` | Associate positions with usable map targets | [Route state](android/OpenDsRoute.java), including vanished targets |
| `clouds` | Accept the noise texture for map interference (0x458a8) | The [run loop](unity/OpenDsRun.cs) still suppresses the panel during Desert storms. See [map capture and interference](REFERENCE-NATIVE.md) for the missing behavior. |
| `render` | Present the map, heading and player direction | [Readback](unity/OpenDsController.cs) and [compass](android/OpenDsCompass.java) |
| `scene` | Change the lower view when the game changes state | [Game loop](unity/OpenDsRun.cs) and [panel pages](android/OpenDsPages.java) |
| `updateHome` | Check whether an update prompt is safe on the title screen (0x41528) | OpenDS checks its own [launcher update policy](../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherUpdatePolicy.java). It does not reproduce the in-game prompt. |
| `rows` | Offer the current window’s available actions | [Choices](unity/OpenDsChoices.cs) and touch/controller presentation |
| `equipment` | Show equipped levels and quantities | [Inventory snapshot](unity/OpenDsSurvey.cs) |
| `catalog` | Inspect entries and plan items | [Requested details](unity/OpenDsDetails.cs) and local item plans |
| `summary` | Show run information and past results | [Run details](unity/OpenDsDetails.cs) and [history](android/OpenDsHistory.java) |

## Launcher and lower-screen recheck

The [Game tab](../docs/shots/game-ready.png), [Controls](../docs/shots/controls.png) and [Settings](../docs/shots/settings.png) used the same landscape layout on the Duo. Injected Android LT and RT events changed tabs in both directions. In the emulator, 24 layout checks across 1280 × 720, 1280 × 960 and 1920 × 1080 found no vertical scrolling on the tested pages. Axis injection and unit tests covered mixed trigger events and wraparound. A physical trigger press still needs a human check.

The earlier launcher test APK installed over the preview and matched that build byte for byte (SHA-256 `b46ffcf679bc47c3d6f91c29794db4915a4488e06d8a19edaa02b4461a4e73af`). The prepared expansion was unchanged (`a8fd94fa1b325e846e3adbdcf4cb888fba223c28361dd4adce843fad87c2cff1`). Six UI textures matched the local Unity export. Archive and DEX checks found no reference library, comparison activity or captured map. The release audit rejects the private game textures and replay inputs.

On the Duo, Play opened the game from the existing DroidDeck data. The lower screen showed the Firestaff catalog and stage picker. In Forest, tapping the shrine and chest and long-pressing a third spot produced the [three-stop map](../docs/shots/run-bottom.png) and [ordered list](../docs/shots/route-bottom.png). The real [offers](../docs/shots/offers.png) included Firestaff, Evasion Tome and Flamewalker. Replacing Evasion Tome with Flamewalker in [Compare](../docs/shots/compare-preview.png) left Firestaff selected. Taking Firestaff raised it from level 1 to level 2 in [Gear](../docs/shots/gear-preview.png). The screenshots in the tour are device captures.

The [Arch replay](preview/README.md) used one recorded Forest camera frame for both map views. Additional sample records exercised the title, chest, character picker and Unlocks. A first Buy press armed confirmation. Selecting a different entry removed it, and a matching second press in the replay marked the entry as owned. It exercised map navigation, a waypoint on the rim, pause, item selection, changing one comparison slot, and returning from a page without reference data. The earlier Android view runs with fixture callbacks. No game, save or reference ARM64 code is running in this test. See the [Android inventory](REFERENCE-PANEL.md) and [native inventory](REFERENCE-NATIVE.md) for evidence and outstanding tests.

## Lower-screen rendering and input

The [live map](../docs/shots/map-preview.png), [route](../docs/shots/route-preview.png), [run](../docs/shots/run-preview.png), [gear](../docs/shots/gear-preview.png) and [catalog](../docs/shots/catalog-preview.png) came from the game. The [orientation test](../docs/shots/stage-map-test.png) uses generated terrain. The separate probe checks below isolate behavior without Unity.

- **Type.** The [author’s distribution of Alagard](../docs/fonts/ALAGARD.txt) matched the font in both desktop installs and the prepared Android expansion byte for byte. The archive test compares all 13,544 bytes and checks the credit. The [launcher](../docs/shots/setup.png) and the panel probe used it before any game import. The real game displayed it in both menus and combat.
- **Map.** With an east-facing camera, the hidden western strip appeared at the bottom. With north up, the player appeared 16 metres east and south of the origin facing east. Switching views retained both stops. Injected Select + Y and Select + B opened and left Route.
- **Choices.** Injected D-pad and confirm presses changed the stage from Forest to Desert. The tier selector responded. A disabled reroll stayed disabled. Taking an offer after comparing two produced one command. Pause allowed map inspection and return.
- **Inventory.** The test catalog paged correctly. A local plan held a weapon, tome and item together. A generated image replaced the fallback in the list and detail pane.

The live game still needs further checks for map timing, prices, enemy and boss details, encounter layouts and controller input. Some actions still depend on the visible label in the active window.

## Sharing the lower display

- The installed DualKit 0.1.35 reported keyboard visibility. It did not report Clock, and the old presentation obscured that app.
- With that same keyboard version, the Android focus fallback let Clock appear. On returning to the game, **Use lower screen** restored the map on request. The operating system’s focus signal cannot identify every app already open on another display.
- A local DualKit build with the secondary display change in local revision `e3612ee` was tested on the same Duo. The version label was unchanged. The signing certificate, permissions, dictionaries and native components matched the installed build. This test does not establish support in the published 0.1.35 build.
- With the updated service, launching Clock on the lower display released the stage map. Refocusing the upper app left Clock visible. After closing Clock and its successor keyboard, the map returned automatically. The two 1280 × 960 panel captures matched pixel for pixel, including the selected landmark. Reversing launch order also left Clock visible. The single-screen probe created only the upper window.

The Clock test was repeated with the game font loaded and two route pins on the map. All 1,228,800 pixels matched after Clock closed. The test covered one ordinary app and synthetic gameplay. It did not exercise every OEM display policy, a disconnected service, a physical controller or the live Unity player.

## Local checks

See the [build and test commands](README.md). The host checks cover the native ABI and dependencies, exploration, route order, compass clearance, display policy, folder inventory, ZIP limits, prepared-file transaction recovery, Steam identity and conflicts, and rejection of incompatible release packages. The Java launcher was compiled with its Android and Steam dependencies. A separate Roslyn check of the adapter and changed game scripts used Unity references and the pinned localization package. Two clean archives built identical panel probe contents before signing, including the DEX and both ARM64 libraries. The current archive bundles Alagard, its credit, Jersey 10 and the fallback license. Unity 2023.2.22f1 built the ARM64 IL2CPP runtime and exported the Android Gradle project. The runtime passed the APK audit, including the two typefaces and credits. Its .obb is an intermediate file for conversion.

The browser check exercises the five screenshot pairs, keyboard navigation, all six lower-panel previews, enlargement, Escape, setup links, images and page width across seven phone, handheld, tablet and desktop sizes. Run `node opends/tests/site.cjs` with Playwright and Chromium available. The broader tools suite passed 578 of 579 tests, including all 54 audio checks. The existing Pikachu package reproducibility test also failed by itself on the unmodified starting revision `9fed3c5`.

## Release checks still open

- Verify a second clean Unity 2023.2.22f1 export, provenance, dependencies, signing, updates and distribution terms. Reject old DS binaries and private templates.
- Test manual Steam ZIP and prepared ZIP imports in the full player, then reboot, reopen offline, restore a disposable profile and verify the save after a full run. Keep the original app and backup intact.
- Exercise setup, rewards, shops, pause, death and restart with the controller and touchscreen, including simultaneous input and rerolls. Repeat with a physical gamepad.
- Verify display removal and return, other lower apps, sleep and resume, and single-screen play with and without DualKit. Check another dual-screen model before listing it as supported.
- Use disposable saves to check Steam conflicts, offline changes and account switching. No live cloud writes or shared DroidDeck save synchronization were tested.
- Measure gameplay on the same hardware and settings for three matched runs per scenario, including crowded scenes, boss fights, Bluetooth audio and screen sharing. Record frame times, memory, CPU, GPU, thermal state, power and audio underruns.

The initial power sample was on the earlier build in Forest. Over 11.73 seconds, 567 distinct frame timestamps yielded 48.24 FPS, with 33.33 ms at both the 95th and 99th percentiles. Eleven unplugged battery samples averaged 4.75 W. This short sample cannot establish sustained performance, battery life or results for OpenDS.
