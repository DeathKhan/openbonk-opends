# OpenDS Studio

Open **OpenDS Studio** from the Arch application menu or run `opends-studio`. Choose a scene, pin the current pair, then edit the panel. **Difference** compares the new image with the pinned one. Use **Capture** before navigating away.

| To check | Open | What runs |
| --- | --- | --- |
| Layout, focus, disabled controls, offer transitions | Panel preview | The Android views on a dedicated local emulator, with repeatable sample responses. A local reference APK enables the other renderer. |
| Whether a tap changes the game | Live Unity | The Linux player on a private virtual display and the Android panel connected by a local ADB forward. |
| Display loss, app lifecycle and Android input | Android player | A private x86-64 IL2CPP APK on a second emulator with two Android displays. |
| A failure after the session ends | Replay tests | Saved steps, UI state and images. |

The reference game does not run alongside Unity. Reference screenshots are recorded, and the paired preview uses a renderer with simulated game responses. A blank comparison means the matching capture is unavailable. Compare equivalent progress and locale before drawing conclusions from a visual difference.

The Linux test player is silent by default. Set `OPENDS_STUDIO_AUDIO=1` when you need to check sound. Close the live session after testing.

## Try the leaderboard

In **Live Unity**, select **Leaderboard** under title preview, then tap **Leaderboard** in the bottom row. Page through the scores with the arrows and use **Back** or B to return. Choose **Use save** to restore the game's ordinary visibility rules. Fresh and progressed previews only change the current menu objects. They do not edit run counts. The live page reads the title widget's fetched scores. The panel preview uses sample names.

Open **Live Unity** with a new save to test onboarding. After entering Forest, the scenario selector can open a level-up, chest, merchant, Banish or shrine. These actions affect only the isolated Studio profile. Merchant adds 500 test gold before opening the shop. Banish temporarily supplies tool charges. The live game keeps running between commands.

## Install and check

Read the [workbench guide](workbench/README.md), [Linux player instructions](linux/README.md), [Android emulator setup](android/README.md) and [preview AVD instructions](../preview/README.md). The build requires the user's own prepared game data. Keep the private workspaces, players, screenshots and third-party reference inputs outside the checkout.

From the repository root, run `opends/studio/opends-studio install` once. For repeatable checks, run each command in its indicated mode.

| Command | Prerequisite |
| --- | --- |
| `opends-studio test --unit` | Workbench dependencies only |
| `opends-studio test --presets` | Paired preview open |
| `opends-studio test` | Paired preview open. Keep input idle during replay. |
| `python3 opends/studio/bridge/check_title.py` | Live Unity at the English title. Exercises fallback and reconnection. |
| `python3 opends/studio/bridge/check_settings.py` | English live title. Visits all sections, toggles Camera Shake and restores it, then checks the upper-screen fallback. |
| `python3 opends/studio/bridge/check_unlocks.py` | Live English title dashboard. Checks lower Unlocks, single-screen fallback, and gamepad and touch return to Menu. |
| `python3 opends/studio/bridge/check_dashboard_controls.py` | Disposable live English profile. Claims two quest rewards, activates a build with the D-pad and checks both Unlocks shoulder buttons. |
| `python3 opends/studio/bridge/check_stage.py` | Fresh disposable English live profile. Checks upper character, stage, tier and challenge controls, locked previews, first-frame art, read-only lower details, Back, screen handoff and starting a run. Unlocks stages only in that Studio profile. |
| `python3 opends/studio/bridge/check_pause.py` | Active disposable Forest run. Checks pause controls and confirmations on both displays, map placement, resume and display handoff. |
| `python3 opends/studio/bridge/check_encounters.py` | Fresh English live title with Fox. Uses a disposable Forest run, checks gold and item changes, and consumes queued choices. |
| `python3 opends/studio/bridge/benchmark.py --output /tmp/forest.json` | Fresh English live title. See [workloads and measurements](ARCH-CHECKS.md). |
| `python3 opends/studio/bridge/check_game.py` | English title in a disposable live profile with Fox available. Starts a run, spends test gold and takes items. |
| `opends/studio/android/run.sh verify` | Android player at the fresh English title. Cycles the secondary display and tests Play and Back. |

The quick compiler requires a previous full Linux build. Controller navigation and virtual displays can be exercised here. ARM64 frame timing, thermal behavior, hardware controls and power use require separate hardware measurements.
