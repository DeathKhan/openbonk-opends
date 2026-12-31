# Preview the lower screen on Arch

Edit the [Android panel](../android/OpenDsPages.java) and see it redraw in the Android emulator without rebuilding Unity or touching a handheld. OpenDS works on its own with a sample map. For a comparison, the earlier Bonk Duo view appears on the left and OpenDS on the right. **Use the right side to control both.** Press **H** for shortcuts.

## Run OpenDS

With the dedicated virtual device set up, run this from the repository root.

```sh
python3 opends/preview/panel.py --watch
```

The script starts `OpenDS_Panel` if needed and installs `dev.opends.preview` on `emulator-5584`. It checks the virtual device name before installing. Keep port 5584 free for this emulator. Saving a Java source file rebuilds and restarts the preview. Omit `--watch` for one build. Ctrl+C stops watching. Close the emulator window separately.

## First-time setup

Use an x86-64 Linux desktop with KVM access, Python 3, a JDK with `javac` and `keytool`, and the Android SDK command-line tools. Set `ANDROID_HOME` to your SDK. The following setup uses the API 35 x86_64 emulator image and compiles against API 36.

```sh
export ANDROID_HOME="$HOME/Android/sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sdkmanager 'platform-tools' 'emulator' 'platforms;android-36' 'build-tools;36.0.0' \
  'system-images;android-35;default;x86_64'
avdmanager create avd -n OpenDS_Panel -k 'system-images;android-35;default;x86_64' -d pixel_5
```

With the emulator closed, set these keys in `~/.android/avd/OpenDS_Panel.avd/config.ini`. Change existing values in place. Use width **2560** for a pair of 1280 × 960 panels or **1280** for one. The script adjusts Android’s logical size when switching modes. Matching the virtual display’s physical width to the mode avoids black bands around the image.

```ini
hw.lcd.width = 2560
hw.lcd.height = 960
hw.lcd.density = 320
hw.keyboard = yes
showDeviceFrame = no
```

If the emulator fails to start, check `${XDG_CACHE_HOME:-$HOME/.cache}/opends-panel/emulator.log`. The default graphics backend is SwiftShader. Set `OPENDS_GPU` before starting the emulator to try another supported backend.

## Compare two panels

Use your own trusted Bonk Duo 0.1.45-beta APK and a Linux Android NDK installed under `$ANDROID_HOME/ndk`. The [adapter](reference/pack.py) checks the SHA-256 hashes of the two supported DEX files. It loads the earlier Android views and selected artwork into a temporary preview APK. A [local x86_64 fixture](reference/fixture.c) supplies the native callbacks.

```sh
python3 opends/preview/panel.py --watch \
  --reference /private/Bonk-Duo.apk \
  --textures /private/workspace/Assets/Texture2D \
  --capture /private/forest
```

Each option is independent. Use `--reference` alone to compare the sample scene. Use `--textures` to load the game rim and button textures from your own Unity export on the OpenDS side. [The importer](../panel_art.py) lists the expected PNG names and dimensions. Missing textures use fallback graphics. In watch mode the preview rebuilds when you change one of these textures.

Both panels share a map frame, viewport and route stops. The preview supplies sample menu choices, equipment and stats. Offers start in columns. Try **M → C → Use rows** and switch back with **Use columns**. Select any card directly with a tap or the D-pad and A. **Hide comparison** keeps the original stats visible and hides the calculated changes, plan matches and shared gear hints. **Show comparison** restores those details. The panel remembers layout and comparison separately across offers and restarts. Then try **M → X → R** to compare a route. The two views can expose different actions. The left side displays a message for pages with no matching replay, such as Plan items or the in-run quest list. The preview runs no game simulation, so test camera movement, combat, saves, performance and actual game actions on the handheld. See the [coverage notes](../PARITY.md).

## Controls

| Input | Action |
| --- | --- |
| M or Escape, R, P | Return to the map, toggle Route, toggle Pause |
| N | Open the main menu. Play opens character selection and Quests opens the sample quest log |
| V, G, U, S | Open Run, Gear, Upgrades or Stage |
| O | Show a closed chest. Tap Open, then press O again to let the reward appear |
| C | Cycle through upgrades, Banish, merchant, chest and characters |
| Click a landmark, hold on the map, X | Toggle a stop, place a waypoint or add the next available landmark |
| Wheel or +/−, then drag or arrow keys | Zoom, then pan |
| T | Rotate the recorded camera 45° while keeping the player and other objects fixed in world space |
| Double-click or 0 | Recenter and reset zoom. The 0 key also restores the original heading |
| B | Cycle through a practice boss with 12 enemies, a crowd of 240 enemies and a clear map |
| L | Show three sample bosses at once. Press again to clear |
| D | Cycle the OpenDS radar through dots, density, nearby directions and off |
| F | Toggle OpenDS exploration shading when a mask is loaded |

The combat scenes use fixed sample positions relative to the player, even on a recorded map. Press **B** for one boss with 620 of 1,000 HP, 12 armor and a fixed attack note. Its two status effects occupy 11% and 7% of the bar. Press **B** again to check that the boss bar disappears and the map expands. A third press clears the crowd and restores your previous radar and boss settings.

Press **L** to check low health and limited space. The first boss has 12% HP left. Poison takes 5% of the full bar and the 10% bloodmark stops at the left edge, leaving only 7% visible. The second boss has no armor or note. The last has 7% HP, including 2% each for bloodmark and poison.

In paired mode both views receive the same positions and boss values. The earlier panel combines density and nearby directions whenever radar is on. Try **B → D → T → +** to compare the density pattern at an angle, then press **0** to check alignment. These are display checks. Sampling frequency and combat timing require a live game.

## Compare the main menu

Press **N**. On the right, choose **Play** to open the character selector. **Back** returns to the main menu. Choose **Quests** to open the sample log, then **Back**. The separate **Quest progress** shortcut shows the same objectives and descriptions in OpenDS. Other game buttons stay in place for layout checks and do not start external apps or change settings.

On the left, the earlier panel draws its own title view with three active sample quests and its original shortcut row. It has no lower-screen Play button. A plain background stands in for the live game camera. Compare the controls and their placement here, then check the live background and game actions on a handheld. **M** returns to the map.

## Replay choices

Press **M** to reset, then **C** to open the first scene. Press **C** again to advance. Use the right panel for actions in paired mode. The left panel receives matching offers, chest rewards, character details and selected Unlocks entries.

- **Upgrades and Banish.** Tap **Banish**, then **Cancel**. The offers should be unchanged. Enter Banish again and compare the cards. Armor is unavailable. Choose Sword or Firestaff to remove that card and use the last banish. The map returns. Press **C** for the next offers and check that the removed card is absent and Banish is disabled. Press **M** for a fresh charge.
- **Merchant.** Armor costs 35 gold against the sample run’s 10. Compare it with a 5-gold item to check the disabled and enabled purchase actions.
- **Chest.** Banish applies directly to the displayed item. Taking, banishing or leaving returns to the map.
- **Characters.** Aster can change hats and proceed to Stage. Rowan has a partially completed requirement. Ember has a price and a link to Unlocks. The hidden character has no disclosed details. Switch among them to check that names, descriptions and actions clear when appropriate.

From **N → Unlocks**, compare Rowan’s requirement and Ember’s price. Tap Buy once, then change the selection. Confirm must disappear. A second matching press simulates owning Ember until you leave this page.

The choices use local sample data. No purchases, unlocks or saves carry over to the game. **U** still opens the three original cards without the extra tools.

## Run branching checks on Arch

Start the paired preview above. Leave its activity in the foreground, then run these commands from the repository root.

```sh
python3 opends/preview/flow.py
python3 opends/preview/flow.py --flow interruption --images
```

The runner finds buttons by their visible bounds, sends real taps and Android key events to the dedicated OpenDS emulator and checks both the reference mode and the OpenDS response. It reads the preview activity through Android’s dump interface. The trace includes touch targets, enabled and selected states, the active cursor, display handoff tokens and submitted commands. A rebuild during a check invalidates the run. Wait for the preview to restart and rerun the command.

| Flow | What it exercises |
| --- | --- |
| unlock | Change selection after the first Buy tap, cancel with Back and confirm a matching purchase in the sample. |
| hero | Browse a locked and purchasable hero, open Unlocks, return to the hidden hero and inspect quests. |
| quests | Track and untrack an active quest, switch to Completed, return to Active and go back. |
| banish | Restore Game UI, reject an owned card, switch layouts before canceling Banish and use the last charge. |
| interruption | Replace the offer while a finger is down. Lifting the finger must submit neither the old choice nor its replacement. |
| controller | Navigate the offer rows, enter the tools, skip owned upgrades during Banish and confirm the selected Armor token. |
| offer_layout | Switch between rows and columns, keep the focused offer and verify the next encounter uses the saved layout. |
| chest_pad | Open with A, check that the reveal has no selectable action, then move between Take, Banish and Leave. |
| opening | Tap Open twice, hold the animation at its empty state and advance the sample clock before taking the reward. |
| layout | Cycle the three pin sizes and move the tool rail to each side. Check the reference settings and OpenDS tap targets, then restore both original choices. |
| rewards | Check a disabled merchant item and use Banish directly on a chest. |

Open the printed `review.html` in a browser. Previous and Next or the arrow keys step through inputs. The first failed assertion opens automatically. Expand a step for the complete before and after states, including hit boxes. Keep the PNGs beside the HTML. Rebuild a report offline with `python3 opends/preview/flow.py --report /path/to/trace-directory`.

The runner prints its private output directory under `~/.cache/opends-panel/flows` (or the configured XDG cache). Each JSONL record contains both sides of one transition. Failures capture a paired PNG automatically. Use `--images` for every step. Keep captures out of public builds. The original renderer receives the same sample records and does not execute native actions. These checks cannot establish how much a real purchase charged or whether Unity hid the upper controls.

## Replay a private map capture

Point `--capture` at a directory containing these files.

- `map-once.png` is a square camera frame with the original linear RGB values and any game sprites already drawn. The preview interprets the pixels as linear sRGB.
- `map-once.txt` starts with the camera and player pose. Use single spaces, headings in degrees and distances in world units. Each following line gives a landmark’s X, Z and name. Include the last field on the first line when using a mask.
- `map-mask.png` is optional. Use a 64 × 64 PNG with transparent explored areas and opaque unexplored areas. The reader reverses the row order and uses 255 minus alpha for each cell.

```text
heading cameraX cameraZ halfExtent playerFacing playerX playerZ worldSize
landmarkX landmarkZ name
```

For a camera centred on the player and facing north, a sample pose and two landmarks look like this.

```text
0 0 0 110 0 0 0 600
-49 32 Chest
65 31 Shrine
```

Keep the reference APK, exported textures and captures outside the checkout. The temporary build directory is cleaned up after installation. The installed preview still contains its inputs on the virtual device. Rebuild with no private inputs to replace it. The cached `preview.jks` is for testing only. Never publish a comparison APK or reuse that key for a release.
