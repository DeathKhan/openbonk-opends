# Pocket Duo Lite Plus checks

## Alpha 16 on the Pocket Duo Lite Plus

On 31 December 2026, signed ARM64 `0.1.0-alpha.16` (version code 16, release certificate `91:B6`, SHA-256 `bd2f790ac1a732722228e983f18cc5ef56f5d13fed0f2c5a7214299ade783130`, 49,744,401 bytes) installed over the existing OpenDS package on the muted Pocket Duo Lite Plus with all existing saves and prepared DroidDeck data intact.

- **Instant Unlocks navigation & detail sync**: `OpenDsChoices.UnlockText` now computes every unlock entry's description, unlock requirement, stat progress, and prerequisite purchase text upfront, and `OpenDsPages.selectUnlock` updates the focused tile, highlight corners, detail icon, and detail text in place without tearing down the layout or churning command tokens. Verified live on the Duo across both touch (`Fox → Sir Oofie → Calcium`) and physical gamepad D-pad (`Calcium → CL4NK → Ogre`), confirming zero highlight glitches and immediate same-frame text and icon updates.
- **Vulkan multithreaded rendering & hidden map camera suppression**: `prepared.sh` enables `gfx-disable-mt-rendering=0` with `job-worker-count=3` and `background-job-worker-count=2` (native Vulkan graphics jobs kept off), verified live via `simpleperf` (`UnityGfxDeviceW` active). `OpenDsRun` and `OpenDsController` suppress Megabonk's hidden 60 Hz `MapCamera` and `MinimapCamera` while the 20 Hz `OpenDS map camera` drives the lower display cleanly, verified on both screens in Forest Tier 1.
- **Single-Steam-copy DroidDeck builder**: Updated the local DroidDeck builder (`droiddeck.py`, `rebuild-unity-localization.py`, `LocalizationBundleExport.cs`, `audit-apk-local-data.py`) to build from a single Steam copy (Windows or Linux) without requiring both depots, fixing empty-marker handling in `audit-apk-local-data.py` (`0 incomplete entries`) and adding pinned `StandaloneWindows64` localization inputs.

## Alpha 15 on the Pocket Duo Lite Plus

On 31 December 2026, **Install from DroidDeck** opened the installed Windows game's folder on a Duo with an empty test profile. After Android granted access, the installer produced the 373,763,465-byte game data file in 3 minutes 21 seconds. Windows and Linux installations tested separately on Arch produced the same SHA-256, `ef8c792656b0b0c844a4b8394ae18b89872da7ffbbf41c7a367da8c2a83116c1`. A second clean test selected an older compatible OBB through **Import prepared Android data** and entered Forest.

In the second test, a fixture opened the game's Greed shrine during a run. The Duo's lower display showed the game's gold coin beside both payouts and its skull beside the difficulty cost. On Arch, all three icons were present on the first captured offer frame, and accepting an offer added the displayed amount to the player's gold. The 31 supported effects use 26 images from the player's game and five OpenDS fallback drawings.

The signed `0.1.0-alpha.15.personal` upgrade had SHA-256 `705e7a5dc1d76da41b4268a73408cea3bd306e0c6bf7e765c39a0829b58daf22`. On the existing installation, all six saved files kept their checksums, the previous OBB migrated byte for byte, and Play returned to the two-screen title dashboard. All 80 packaged converter files matched the fixture build. The signed installer passed the Duo rendering checks and a scan of 2,686 entries across three archives for build-machine paths.

An Android emulator on Arch exposed a crash after the player approved the DroidDeck save folder. After the fix, the release launcher imported a disposable game's progression and stats through DroidDeck's document provider, exported both to an empty account, and recognized the identical saves after restarting. Both files matched byte for byte in each direction. On the physical Duo, the prompt offered both directions for differing saves. Cancel and a return to the title left the existing profile intact. These checks exercised local DroidDeck storage and used no Steam account.

The Linux build command was also run from an empty output directory with the player's two Steam installations and the installed development tools. It rebuilt the Android player, shader bundles and installer in 28 minutes 46 seconds. Its Windows and Linux imports both produced 373,763,453 bytes with SHA-256 `08eeaed1c8394b3694c0f251f0e1ebc76eb48c3532118bb488edc687e55b9bfb`. Each Unity export was checked against its own expected file.

A fresh test installation with that export's 117 asset entries and matching native executable sections used **Install from DroidDeck** on the physical Duo. Folder approval to verified data took 3 minutes 24 seconds with the installed DroidDeck 0.9.0. Play opened character selection, stage selection and Forest, with the game above and its active map below. The test app was then removed and the regular game returned to the title with the same six save files.

The personal installer includes the ARM64 game code, its matching metadata and two conversion templates. Players can build it on Linux from their own files. A public download that prepares the game solely from a normal DroidDeck installation still needs a distributable source for those Android components.

## Personal installer from DroidDeck, 31 December 2026

A clean installation of the personal ARM64 build `0.1.0-alpha.13.droiddeck` started with Play disabled. **Install from DroidDeck** opened the installed Megabonk folder in Android's picker. After folder approval, the Duo prepared the data and enabled Play. With a fresh profile, Fox entered Green Forest with gameplay on the upper display and the live map below. The device was muted.

The 373,763,465-byte Android data file had SHA-256 `3cbee7fdd4c73dcaf088bad26d513dffecce0ae1fe29576a50928dd7bcf7723b`. Separate conversions of the Windows and Linux Steam copies on Arch produced that same file. All 19,156 nonempty translations and 1,127 shared localization keys came from the selected game files. A separate build of Unity's post-processing package supplied 24 shaders and 12 compute shaders that matched the Android player byte for byte.

Installing the new APK over an existing personal install also enabled Play with the previous Android data. The compiled game code and its metadata matched the previous personal build. Manual prepared-data and ZIP imports remain available. The public Alpha 12 download still uses the prepared-data setup described below.

### Reading scenes from the installed game

A fresh personal test build read 758,162 bytes of native component fields from three scenes in the player's game. These span 48,519 ranges per Steam platform and include zero-valued fields and alignment. The complete Linux and Windows conversions on Arch each produced the 373,763,465-byte Android file with the SHA-256 above.

On the muted Duo, **Install from DroidDeck** opened the existing Windows game folder. Starting from empty app data, the converted file and its companion ZIP were ready 246.5 seconds after folder approval. Play opened the title, character picker and stage picker. A fresh Fox profile entered Green Forest on top with the map below.

The test APK still contained 97,125 nonzero bytes in inline texture payloads and 100,803 in animation sample arrays in its Windows conversion data. These counts exclude shaders, the compiled game in `libil2cpp.so` and the player's `global-metadata.dat`. The public APK content check rejected the private conversion data.

Using the desktop scenes directly with the Android player also failed before the title. Of 548 managed component types referenced by the Windows data, 504 had a matching serialized layout in the Android player. Three were missing, 16 had no comparable layout in the Android scenes, and 25 had a different layout. The tested converter keeps the Android layouts and obtains compatible field values from the installed game.

### Player-sourced textures and clips on Arch

Both supported Steam installations produced the same 373,763,465-byte file, SHA-256 `ef8c792656b0b0c844a4b8394ae18b89872da7ffbbf41c7a367da8c2a83116c1`. All 95 previously outstanding clips matched on frame times, channels, events and clip settings. They now use the complete animation from the player's game. The converter also reads 147 complete texture mip chains (354 mip levels) from the player's installation. A scan of each platform's packaged template found zero retained nonzero bytes across 1,157 inline textures and 229 animation arrays, with zero skipped objects. Those counts cover the two audited asset classes.

The ARM64 installer uses the same compiled game library and matching metadata as the earlier personal build. The player's desktop game library is x86-64. The Android runtime and additional Unity resources are still part of the personal package.

A fresh x86-64 Android install on Arch opened `Megabonk_Data` through the current DroidDeck file provider. The test packaged the provider separately and placed the Windows game in its private library folder. After Android's folder approval, OpenDS produced the file above in about 62 seconds. All 4,463 converted texture mip levels matched the reference converter. Play started a Fox run in Green Forest with combat above and the live map below. This timing is for the Arch emulator.

The two-display test checked Character and Stage against their approved captures, including the zoomed character, upper-left controls and read-only details below. Selecting on top and tapping the lower summaries kept both screens in the expected flow. Both upper Back buttons worked, and disconnecting and reconnecting the lower display restored the title controls.

### Battery use on the Pocket Duo

The Pocket Duo Lite Plus ran on battery with both displays at the same low backlight setting, audio muted and screen sharing off. Each trial started from the same Fox profile. A test installation used the public Alpha 12 player or one of the two personal builds with its matching game data. The trials ran in one order and then in reverse. Android reported thermal status 0 throughout.

Character select was sampled for about 19 seconds per trial. Each Forest sample covered about 10 seconds early in a stationary Tier 1 run, with the live map below. Watts are whole-device battery current times voltage, integrated over time. FPS comes from upper-screen presentation timestamps. The table gives two-trial means and the individual Forest power readings.

| Player | Character select | Green Forest | Forest trials | Forest FPS |
| --- | ---: | ---: | --- | ---: |
| Public Alpha 12 | 2.62 W | 4.02 W | 4.17 / 3.87 W | 52.9 |
| Previous personal installer | 2.63 W | 4.18 W | 4.12 / 4.24 W | 52.3 |
| Updated personal installer | 2.64 W | 4.04 W | 4.07 / 4.02 W | 49.8 |

Terrain and enemy spawns varied even with the same character and stage. These short runs measure early gameplay at this brightness. Sustained combat and streaming need separate measurements.

#### First-time preparation from DroidDeck

Both personal installers prepared the same Windows Steam installation through Android’s folder picker on the unplugged Duo. Each started with empty OpenDS data. Timing began at folder approval and ended when the Android data file and accompanying Steam ZIP were committed, before pressing Play. Both checksums matched the output expected for that converter, and both launchers enabled Play. The updated installer ran first.

| Installer | Time | Mean device power | Battery energy |
| --- | ---: | ---: | ---: |
| Previous | 3 min 14 s | 1.84 W | 0.099 Wh |
| Updated | 4 min 05 s | 1.80 W | 0.123 Wh |

Battery temperature at the start and end of the conversions was 28 °C. Android reported thermal status 0 at each endpoint. These are single measurements of setup on this handheld.

### Alpha 14 shrine and selector checks

The signed personal update installed on the Pocket Duo Lite Plus with all six existing save files intact. On the upper screen, the focus fill moved between Fox and Sir Oofie and between Forest and the locked Desert. Each previous choice returned to its ordinary background. The Arch rig measured three pixels of corner travel on each screen at 1920 × 1080 above and 1280 × 960 below. The lower cursor stayed still with Android animations disabled.

A separate installation of the same personal player and converter started on the Duo with empty app data and no prepared game files. **Install from DroidDeck** opened the installed Windows game's `Megabonk_Data` folder. About 3 minutes 26 seconds after folder approval, the Android data matched `ef8c792656b0b0c844a4b8394ae18b89872da7ffbbf41c7a367da8c2a83116c1` and the companion ZIP was present. Play opened a fresh Forest run with the live map below. The GitHub Alpha 12 launcher requires prepared data on first use. The Alpha 14 installer release on GitHub has source only.

On Arch, Balance displayed each stat gain with its sacrifice. B dismissed the offers. Charge displayed the rarity of all three rolls. Selecting the Greed trade paid the displayed 15 gold. All three Moai item images were present on the first published frame. Opening a ready quest and backing out preserved its reward. Separate touch and gamepad claims in a disposable profile each paid exactly once.

## Alpha 12

30 December 2026 · Pocket Duo Lite Plus

The signed ARM64 APK (`12h`) installed over the existing OpenDS app and reused its prepared Android data. The installed package reported version code 12, uses the release certificate ending in `91:B6`, and matched SHA-256 `ad2d8193d7008de708bc309bd87b54e385ce34dab36d934924ff5196e0cdc6b3`. Both Arch and handheld testing were muted.

The APK with that published digest contains the DroidDeck save importer. It omits the game-data converter class and its templates. The folder-to-play test under [Installation](#installation) used a separate private APK. A fresh first run using only an installed DroidDeck copy is still outstanding for the public release.

- **Arch Studio rig**: Fresh muted Forest run passed both `check_stage.py` and `check_pause.py` (including the Map button before/after focus pixel check confirming only the four bright focus corners changed, and `DPAD_DOWN → Map`, `DPAD_RIGHT → Settings`, `DPAD_DOWN → Exit`).
- **Native Megabonk borders (top & bottom)**: Upper Character and Stage controls (`Hat`, `Tier 1–3`, `Challenge`, `Back`, `Continue`, `Start run`) render Megabonk’s `MyButton`/`MyButtonNew` + `BorderOnly` 9-slice sprites instead of procedural flat lines. On the lower display, `OpenDsPreviews.PanelSkin` streams `MyButton`, `MyButtonNew`, `BorderOnly`, `BorderWindow`, `MyButtonOverlay`, and `ShinePixel` from the player’s own loaded game assets at runtime so even the public prepared-data APK renders genuine Megabonk pixel-art borders on `Resume`, `Map`, `Settings`, `Restart`, `Exit`, and the footer tabs with zero game textures bundled in the APK.
- **Physical Duo D-pad & ownership**: Fox and Forest opened with upper-left controls, live character on the right, and passive details below. Pausing left stage, inventory, and stats above with one action list below (`Resume` had no blue fill; `Exit` kept its destructive red tint with matching pixel border). Gamepad `Down` from `Resume` focused `Map`, `Right` reached `Settings`, `Down` reached `Exit`, and `Exit` opened a single confirmation below with `NO` selected.
- **DroidDeck & saves**: All 39 expected Windows game files in DroidDeck matched pinned sizes and digests via `com.droiddeck.launcher.documents`. Implemented `LauncherDroidDeckSaves` (`Sync DroidDeck saves` under Save profile, preserving manual ZIP import/export) using Android SAF hinted at `compatdata/3405340/pfx/drive_c/users/steamuser/AppData/LocalLow/Ved/Megabonk/Saves`, with 3-way SHA-256 conflict detection, `LauncherSaveCheck.requireVanilla` guard on export, and 5-backup retention — verified in `DroidDeckSavesTest` on a disposable profile and confirmed live in the `12h` launcher UI. Direct public Windows→Android game-data conversion remains gated on private templates.

## Alpha 10

The signed version-code 10 APK installed over the existing OpenDS package and reused its game data. The installed APK matched SHA-256 `414e513fd474de2880b33400efe4c88bc985ba698375aac817b91165cf9078d8`. It uses the existing release certificate ending in 91:B6. The game was muted for these tests.

- The cold launch recording passed from the first visible Forest scene through 916 frames. The upper title buttons did not appear in that interval.
- Three Language round trips passed 716 upper frames. Lower captures confirmed each language page opened.
- Twelve injected LB/RB presses passed 536 upper frames while paging Quests. The lower list stayed active. Settings and Quests retained the larger centered logo and animated line above.
- The progressed title fit Builds, Leaderboard and History above gesture navigation. Existing data reached the ready state and Play entered character and stage selection. A real Forest defeat kept the lower report with run details and Save build while Confirm stayed above.

An unplugged stationary Forest sample, including the first upgrade transition, covered 22.5 seconds after the first two seconds were excluded. It averaged 55.24 presented FPS, 33.33 ms p95 frame interval and 4.05 W of whole-device battery power. Battery temperature was 25 °C and thermal status remained 0. RSS changed from 901 to 927 MiB. This randomized run included a menu and had audio muted. The sample is not a continuous gameplay benchmark and cannot establish a power improvement over earlier runs.

These recordings check the sampled transitions. They do not measure physical controller latency or cover every loading scene. The earlier checks below are retained with their original build numbers. After publication, the on-device Updates tab read the OpenDS feed and showed version 0.1.0-alpha.10 as up to date.

## Installation

The prepared edition installed alongside the preview. Android’s picker accepted a compatible OBB on a clean alpha 1 installation. The signed alpha 2 update reused the same data without another picker step. The preview upgrade retained the existing save archive byte for byte before launch. The packages have separate saves.

Alpha 3 reused the same OBB again. In a separate clean private installation, Find in DroidDeck opened Megabonk_Data in Android’s picker. After approval the converter produced an OBB with the same SHA-256 as the manual import. The launcher still reported ready after force-stop and relaunch. That private converter is absent from the signed prepared edition.

These checks do not establish cloud round trips, public update delivery or the right to ship the player. The public release feed remains unchanged. No Steam credentials were entered.

## Gameplay

The preview reached level 7 and the Stone Golem encounter in Fox Forest. The run ended at 3:05 with 276 kills. The report and timeline showed the encounter and upgrade history. D-pad and confirm events selected Firestaff, verified in the inventory. Both layouts were exercised. Screen off and wake returned to the paused page in the same process. This was a short sleep test with injected controls. Physical input feel, deep sleep, boss victory and endgame remain unverified.

The signed alpha 2 reached gameplay. Opening another app below returned the map to the top display. Returning the lower screen to Home restored the panel.

## Unplugged samples

SurfaceFlinger presentation timestamps for the upper game surface were deduplicated across polling windows. Power is mean whole-device battery current times voltage. Samples include UI and gameplay transitions. They do not isolate rendering cost.

| Build and sample | Seconds | FPS | 95th percentile frame interval | Watts |
|---|---:|---:|---:|---:|
| Preview, early forest | 78 | 59.0 | 16.7 ms | 5.13 |
| Preview, combat | 47 | 49.4 | 33.3 ms | 5.39 |
| Preview, mid-run | 73 | 49.0 | 33.3 ms | 5.26 |
| Preview, dense combat | 69 | 46.2 | 33.3 ms | 5.34 |
| Preview, Golem and run end | 42 | 44.3 | 33.3 ms | 5.14 |
| Alpha 2, display handoff | 29 | 48.4 | 33.3 ms | 5.32 |

Android reported moderate thermal pressure during the later preview samples. Battery temperature rose from 26 to 28 °C. This run did not sustain 60 FPS.

## Alpha 3 and DualKit

On the Duo, a 960 × 540 recording showed the first level-up transition. The stats and inventory appeared around frame 1173 of 1782. The center stayed clear throughout the sampled transition. The lower panel showed Shield Tome, Firestaff and Size Tome. The upper picker still appeared when another app occupied the lower screen.

Selecting Restore both screens returned from Settings to the Forest stage selector. Repeating with Termux and the keyboard visible during level-up returned to the same three offers at 0:22. The top task stayed in place. These checks used the companion-aware DualKit build. Older hosts can still release the display through lower Home.

The signed prepared alpha 3 APK has SHA-256 `0189e8d8dc30cd10bf6300accea3acf71e9ff055485a19d0d5edc327d029e45b`. This is a private test artifact.

## Alpha 7–9 follow-up

The unplugged early Forest comparison used distinct runs, 20 polls each, with the initial two seconds excluded from the display interval calculation. Both began at thermal status 0 and a battery temperature of 32 °C. Alpha 7 measured 52.76 FPS, 33.33 ms p95 and 4.95 W. Alpha 8 measured 57.68 FPS, 16.67 ms p95 and 5.11 W. Spawns differed, so these are observations rather than evidence of a power saving. A later session reached severe thermal status. The game's speaker stream and shared output reported zero underruns when inspected. Restarting cleared the reported glitch. Its cause is unknown.

Alpha 8 recordings covered Settings and Language with 169 and 177 frames respectively. The earlier language capture failed the same flash detector. These results do not establish every chest, quest, upgrade or resume transition is free of flashes.

The signed Alpha 9 candidate recognized the existing game data. Opening Quests showed the lower category list, objective progress and sort control. The upper screen showed the scene with no duplicate quest menu. Back restored the title. Fox, Calcium and the hidden character used matching portrait and description origins. The focused entry used a plain outline. The first Alpha 9 layout clipped the bottom shortcuts on a progressed save with five title rows, so the subsequent build reduced the height of those rows.

The first shortcut correction in Alpha 9 matched SHA-256 `11bc77fe86cfb3839f9b31d6dab79c15dd45952d94e0c5ae0f4762100c65ac73`. On the progressed Duo save the complete Builds, Leaderboard and History row fit above the gesture bar. Opening Builds showed presets on the lower screen while Play and the other title controls remained hidden above. These still captures do not establish transition timing.

### Lower menu ownership

The earlier Alpha 9 flashed the native title at frame 180 after closing Language. A full-window detector missed this. The utility-column check caught it at 75.38% coverage. Another recording caught upper Quests at frame 32 during shoulder paging. With stable ownership, three Language round trips passed 718 frames and twelve injected gamepad shoulder presses passed 538 frames. These checks preceded the larger logo change. The automated input used Android's gamepad source. It cannot measure the feel of the physical switches.

### Centered title candidate

The installed signed build matched SHA-256 `66f81ef34621c5769072b0b556869b94df488026189c348556d75a5bee6a2338`. The upper display kept the enlarged logo and animated line on the title, Settings and Quests. All three Language round trips were verified by lower captures. The 716 upper frames passed both checks. A further 538 frames passed while paging Quests with LB and RB. The upper buttons were visible in a separate cold-start capture during the initial dark fade, before the panel took over. These checks do not cover a cold start without any native buttons.

## Earlier Alpha 11 candidate

The Duo showed three aligned map cards, tiers, music and the Back, Challenges and Start row below. The upper display kept Fox in the scene with the selected map's description and records. Desert's locked preview showed the game's actual requirement and replaced Start with Back to Forest. Back returned to the native character screen. Starting Forest removed both preview panels and restored gameplay and the lower map. The lower screen did not offer Challenges on this save because the game had not unlocked them. Challenge selection and removal were tested separately on the disposable Arch profile.

The final signed Alpha 11 APK has SHA-256 `80df2da57ea5719f62f253e525dce34989006f1b58bc7bc1314c344378926871`. It uses the same Bonk Duo certificate and reuses the existing prepared data. These checks cover this menu flow. They do not establish full-run performance or flash-free transitions throughout the game.

## DualKit display controls on the Retroid Pocket Duo Lite Plus

Tested DualKit 0.1.36 with OpenDS `0.1.0-alpha.13.dualkit`. Both APKs were signed and installed over the previous versions.

- Started with **Auto** and selected **Use top only** on the OpenDS switcher row. Forest kept its tier and switched to its full upper-screen controls. **Use both screens** restored the stage details below.
- Started with **Single screen** and used **Use both screens** on the title screen. The lower menu appeared in the same game activity. Switched back to top only, brought Clock forward below, and selected Sir Oofie above. **Use both screens** restored Sir Oofie’s weapon and passive below. The game task stayed the same and Clock’s stopwatch remained in recents.
- Confirmed the switcher override lasted for the session. The launcher still had **Single screen** selected after exit. Restored **Auto**, relaunched, opened Clock below, and tapped the game name to bring the title menu back.
- Measured the Back label on both the Character and Stage pickers at x = 150.5 on the 1920-pixel-wide upper display. The button center was x = 151.5. Tapping the center on each picker returned to the previous menu.
