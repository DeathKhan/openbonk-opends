# OpenDS Studio on Arch

Open **OpenDS Studio** from the desktop menu or run `opends-studio`. The source selector in the top left switches between the paired panel preview, the Linux player, the full Android player and your saved comparisons. The workbench only talks to two named local virtual devices. It does not discover handhelds.

## Set up

Use the [panel setup](../../preview/README.md) to create the preview AVD. The workbench needs Python 3, PySide6, Pillow, NumPy and python-xlib. Use xdotool for the isolated Linux player and SDL2 for optional gamepad navigation. The Android SDK defaults to `~/Android/sdk`.

From the repo root, run:

```sh
opends/studio/opends-studio install
opends-studio test --unit
opends-studio preview
```

The installer creates a symlink in `~/.local/bin` and an application entry in your local data directory. It creates the user service `opends-panel-preview.service` only if absent. The service watches the lower panel's sources. It uses the following optional private files if present at installation:

| Input | Location under the local data directory |
| --- | --- |
| Earlier Android renderer | `opends-panel/source/Bonk-Duo.apk` |
| Forest camera sample | `opends-panel/forest/` |
| Prepared game textures | `opends-build/game-output/steam/build/workspace/Assets/Texture2D/` |

See the panel setup for the supported reference version and camera file formats. If you provide these files later, add the matching arguments to your own service and reload the user manager. Keep private game files, saves and captures out of the checkout. You can use the panel without any reference APK. The branching checks require the paired renderer.

## Pick the appropriate source

| Source | What you can test |
| --- | --- |
| Panel preview | Use the scene list, then click the lower OpenDS screen. Both lower panels consume sample data. The upper screens are historical captures. A rebuild returns to the last recognized scene preset. Small selections within that preset may reset. |
| Live Unity | Choose an existing Unity save or **New save** before switching. This runs the isolated Linux player with an Android lower panel. Click either OpenDS screen. Use WASD to move, Escape for Unity, arrows and Enter for the lower panel. At the title, **Temporary title preview** lets you compare Fresh, Leaderboard and Progressed without changing the save. **Use save** restores normal progression. Once a run starts, choose Level up, Chest, Merchant, Banish, Moai shrine or Greed shrine and click **Trigger during run**. |
| Android player | Build and launch the development APK on a separate AVD. Click either display. Use **Disconnect lower screen** and **Connect lower screen** to check fallback. Select a recorded reference scene to see the comparison. |
| Recorded screens | Inspect archived comparisons without launching a game. Fresh and progressed title captures are separate. |
| Replay tests | Play, pause, scrub or use left and right to step through a recorded run. Inspect state for the exact command, button bounds and any failed assertion. |
| Saved captures | Review the current user's snapshots and compare them with a pinned baseline. |

Use **E** for the sample run report and **J** for history. Press **M** to clear combat and return to the map, then **B** to cycle through the boss, crowd and clear map.

**Enlarge** or right-click any pane to inspect it at full size. **Restore** or Escape returns to the previous layout. **Pin current OpenDS** freezes both OpenDS images on the left while you make changes on the right. **Difference** multiplies per-channel absolute changes by three and only compares identically sized images. Animations, camera movement and run progress also change pixels. Missing reference images stay empty.

**Inspect state** outlines reported lower-panel controls where state is available. On the live English title it checks a private fresh-save Play glyph against the center of the upper image at different menu heights. The workbench warns when the same label appears in both places. This is a visual check for a known layout, not a general text recognizer. The standalone title test separately checks display loss, fallback and restoration.

## Command line

```sh
opends-studio live
opends-studio android --attach
opends-studio test --presets
opends-studio test --flow banish
opends-studio test
opends-studio replay /path/to/recorded-flow
opends-studio capture --source live
opends-studio capture --source android --scene Title
opends-studio compare /path/to/capture --report
opends-studio compare /path/to/capture
```

Use `--attach` with `preview`, `live` or `android` to connect without starting a build. Closing a workbench that started Unity stops that session. Closing an attached window leaves the external session running. The Android emulator and the preview service can remain open.

Captures and per-session logs live under `~/.cache/opends-studio/`. Test traces live under `~/.cache/opends-panel/flows/`. The cache and data directories honor XDG settings. Set `OPENDS_CAPTURES` to use an alternate private screenshot folder. The current archive filenames are listed in [sources.py](sources.py). Both screens are sampled independently, so a capture during a transition may mix adjacent frames. Use emulator screenshots for visual checks and game logs for timing.

## Test boundaries

The dedicated preview AVD is `OpenDS_Panel` on port 5584. Full Android uses `OpenDS_Studio` on port 5586. Every workbench ADB command verifies its expected emulator identity. The Linux window must belong to the recorded player process on an isolated local X display. The workbench never forwards controls to the user's regular X display.

The controller support maps SDL navigation and face-button presses to Android key events. It does not emulate analog input hardware. The live source does not run the reference game. Its left-hand recordings supply the available matching scenes. No other game's executable is needed to run the OpenDS player.
