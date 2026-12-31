# What OpenDS puts on each screen

OpenDS keeps the action on the upper screen. The lower screen handles the map, decisions and menus. During run setup, pick your character, cosmetics, terrain, tier, music and challenge on the upper display. The lower display follows the highlighted entry with its details.

This guide covers Alpha 12. The [Duo record](release/DUO-CHECKS.md) and [Arch record](studio/ARCH-CHECKS.md) identify the build and scenario behind each test result.

## Title comparison

OpenDS puts **Play** and the title shortcuts below. The earlier build kept Play above. If another app takes the lower display, the game can reclaim its native controls on top. The [handoff rules](unity/OpenDsFlow.cs) allow a short interval to draw the new menu and restore native controls if the panel never acknowledges it.

Missing a shortcut? The game [checks your run count](../unity/OpenBonk/Assets/Scripts/Assembly-CSharp/Assets/Scripts/Saves___Serialization/Progression/MenuMeta.cs). Unlocks appears after one run, Leaderboards after two unless hidden, Quests after four, quick quests after five and the shop after six. Viewing standings and submitting scores are separate features. The prepared edition disables score and replay submissions.

| Screen | How it works |
| --- | --- |
| Character | The portrait, description, weapon and passive have reserved positions. Locked characters show a silhouette and known requirements. Hidden characters use a generic silhouette. |
| Quests | Choose a category and objective below. Opening the details leaves rewards untouched. **Claim** asks the game to recheck eligibility and refresh the list. **Back** returns to the list, then the title. |
| Settings and Language | Use the lower panel to change options or page through languages. **Game UI** hands settings back to the upper display. |

## Map and panel artwork

**Heading up** is the default. The map and compass turn with your character. Moving the camera alone leaves them steady. For a fixed compass and a turning blue arrow, choose **Settings → Panel → Map orientation → North up**. During a run, start from **Pause → Panel**. The stage overview stays north up.

The [map renderer](android/OpenDsPresentation.java) keeps the game’s player arrow, drops and landmark sprites in the nearby map. OpenDS draws the compass letters, highlights north in gold and overlays the route. A private export matched the earlier build’s decoded pixels for `MinimapBorder`, `MyButton`, `MyButtonNew`, `BorderOnly` and `BorderWindow`. The [art loader](android/OpenDsGameArt.java) has fallbacks when those exports are unavailable. The [prepared APK](release/README.md) omits private panel textures.

Open **Route** for the full list of discovered places. The map labels the current destination. Tap a discovery or hold the map to add a waypoint, up to six stops. [Discovery](unity/OpenDsSurvey.cs) respects the game’s exploration mask. The list distinguishes free, ghost and corrupt chests, shows live prices and gold shortfalls, and identifies Balance, Challenge, Charge, Cursed, Greed, Magnet and Moai shrines. Microwaves show a price or **Collect**. Crypt entrances show key progress, and final portals and bosses have distinct labels.

Blind challenges and active Desert storms can hide the map. The lower panel can still show run information, pause controls and rewards without a working map camera.

## Upgrades and run history

Upgrades open in columns by default. Rows use the same choices. **Hide comparison** removes the calculated changes and [build advice](BUILDS.md) while keeping the original stats. The game decides when Skip, Refresh and Banish are available. [Selection checks](unity/OpenDsChoices.cs) reject a stale choice after a reroll.

The lower report opens run details, the timeline and **Save build**. History keeps up to 20 runs, including eight favorites. A saved build copies gear preferences. It cannot restore a run.

## Installation, saves and updates

The public APK accepts a matching OBB or prepared `OpenBonk-data.zip`. A queued Steam ZIP supplies text and textures. The separate converter build can read an approved DroidDeck folder and create an OBB. It does not run the game directly from that folder.

**DroidDeck save transfers.** Alpha 12 adds **Game → Save profile → Sync DroidDeck saves**. Choose Megabonk’s Saves folder, then confirm the direction of the copy. The launcher backs up existing progress and checks exports for compatibility with the unmodded game. The transfer tests use disposable saves, and the button was verified on the Duo. [Player instructions](https://deathkhan.github.io/openbonk-opends/install/opends.html#droiddeck-saves) · [DroidDeck save tests](tests/DroidDeckSavesTest.java).

OpenDS also supports profile ZIPs and optional Steam Cloud sign-in. The [Steam Cloud checks](../tools/tests/LauncherSteamCloudPlanCheck.java) cover conflicts, stale decisions and separate local and cloud backups. End-to-end Steam account recovery remains unverified.

The launcher reads the [OpenDS update feed](../updates/android.json). A GitHub prerelease can exist without being offered by the updater. See the [release checks](release/README.md) for package and signing requirements.

## What still needs hardware testing

The Arch rig can move the character and camera independently, check menu transitions and replay identical frames. It cannot establish physical controller latency, headphone behavior or handheld battery life. Longer checks still need to cover boss victory, deep sleep, losing a display mid-encounter and a second dual-screen Android family.

Intermittent audio breakup cleared after a restart. No cause has been confirmed. Reproduction should record the audio output, thermal state and frame timing together before changing audio settings.

## How the comparison was made

The [Android behavior inventory](REFERENCE-PANEL.md) and [native review](REFERENCE-NATIVE.md) cover the earlier Bonk Duo 0.1.45-beta build. The [verification record](VERIFICATION.md) describes the 12 native entry points and the limits of the analysis. The [paired replay](preview/README.md) feeds both panels a recorded frame. It cannot verify game-side spending or save writes.

| Reference input | SHA-256 |
| --- | --- |
| APK | `be1c3745345c5cae48dd62c4c33bdfa33b187c44a1b933e78f58c004dfb919fe` |
| ARM64 library | `c391be041355ba1b2773f9110942016926e70aa132c034355bf1f72a4ba914ed` |

OpenDS builds without either reference binary or the analysis projects.
