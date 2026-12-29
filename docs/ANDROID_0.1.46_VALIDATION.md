# Android 0.1.46 controller and keyboard validation

Follow-up to four open reports:

- [#80](https://github.com/martin2844/OpenBonk/issues/80): on a PDP controller
  the triggers turn the camera and the right stick does nothing.
- [#81](https://github.com/martin2844/OpenBonk/issues/81): a USB keyboard works
  in the menus, but sticks on a key or stops responding in a run.
- [#68](https://github.com/martin2844/OpenBonk/issues/68): on a Retroid Pocket 4
  the right stick still does not turn the camera in 0.1.45.
- [#67](https://github.com/martin2844/OpenBonk/issues/67): L3/R3 in the tap/hold
  rules, and a left stick that moves like WASD.

## Causes

**#80.** Android reports Z, RX, RY and RZ from -1 to 1 whatever they are attached
to. 0.1.45 treated that range as proof of a stick and preferred Z/RZ. On an
Xbox-style pad without an Android key layout, Z/RZ are the triggers, which rest
at -1. They held the camera at full deflection and the real stick, RX/RY, was
ignored.

**#81.** A run gave focus to the game surface so it could capture the mouse.
That surface is also a text editor for the on-screen keyboard. Android offers
physical keys to the active keyboard app first while a text editor has focus, so
the app could take whole keys or only their release. The main menu does not focus
the surface before a run, which is why the keyboard worked there.

## Changes

- `OpenBonkControllerAxes` works out the right stick and triggers per controller;
  see [Right stick](CONTROLLER_AND_MOUSE.md#right-stick) for the rules. The pair
  left over now drives LT and RT.
- Events from a device that lists no axes use the layout of the connected
  controller that does, or follow whichever pair moves.
- **Launcher → Controls → Controller sticks** can set the right stick by moving
  it, shows the axis values the app receives, and has the WASD option.
- A plain, empty view owns focus and the captured mouse during a run. It accepts
  no text, so keyboard apps leave physical keys alone.
- Tap/hold rules accept L3 and R3. Settings files saved by older versions remain
  valid and keep the automatic right stick.

## Automated checks

- `tools/android-device-input-check/check.py`: **259 assertions pass**, covering
  the axis rules, triggers, devices without axes, the player's own choice, the
  setup steps, focus and capture, and the earlier keyboard/controller fixes.
- `tools/controller-activators-check`: **38** rule and **34** settings-file
  assertions pass.
- Unity `AndroidDeviceInputCheck.Run` passes with the new trigger and WASD cases.
- `python -m unittest discover -s tools/tests` gives the same result as `main` on
  the build machine: its 71 failures there also occur without this change.

## Emulator checks

The published 0.1.45 and the signed 0.1.46 were run on an Android 14 emulator,
with game data the app converted itself and virtual USB devices created through
Linux uinput. Each comparison used the same script on both versions.

The emulator's ARM translation cannot run two processor instructions in
`libunity.so` and `libil2cpp.so`. For both versions, the emulator used copies of
those libraries with the two instructions replaced by no-ops, and had its VP8
decoder hidden. The signed APKs are not modified.

| Check | 0.1.45 | 0.1.46 |
| --- | --- | --- |
| Xbox-style pad without a key layout: right stick | ignored | turns the camera |
| Same pad, nothing touched after using the triggers | camera spins, looks at the sky | camera still |
| Same pad: right trigger | turns the camera | opens and closes the map |
| Focused view in a run | text editor | accepts no text |
| Test keyboard app that takes D and the release of W: hold D in a run | nothing happens | moves right |
| Same keyboard app: tap W in a run | keeps running | stops on release |
| Same keyboard app: D and W in the pause menu | taken by the app | reach the game |
| Same keyboard app: D and W in the main menu before a run | reach the game | reach the game |

The test keyboard app acts only while a text editor has focus, as keyboard apps
normally do. With Gboard and Android's option to keep the on-screen keyboard while
a physical one is active, 0.1.45 covered the game on the first key of a run;
0.1.46 does not.

Also checked on 0.1.46:

- A generic HID pad with the stick on Z/RZ and the triggers on RX/RY: camera, map
  and movement work, and the camera rests.
- The same pad wired the other way round, which its description does not reveal:
  after setting its stick in the launcher, the camera and triggers work in a run.
- A setup saved for axes that a controller lacks does not affect it, not even its
  reversed directions.
- Tab opens the map, Left Ctrl slides and Space jumps.
- Keyboard in pause, level-up and restart menus; Esc pauses and resumes. A key
  released while the app was in the background is not stuck on return.
- Mouse camera, mouse with keyboard, and a free pointer in menus.
- Typing a value in the settings with the on-screen keyboard, then resuming the
  run: focus returns to the plain view.
- The right stick setup saves RX/RY, ignores a push already under way when the
  dialog opens, and returns to automatic.
- L3 and R3 rules act in a run.
- The touch editor moves and resizes a button and a stick, and the moved button
  still works (#74).
- WASD option, measured on the big map: 40% of the stick's travel moves with the
  option off and does not with it on. While bunny hopping for three seconds, a
  stick 12° off centre drifts to 45° with it off and stays straight with it on.

## Phone checks

Run on a Xiaomi Redmi 12C (Android 17) with virtual USB devices created through
Linux uinput. To leave the phone's own OpenBonk alone, this was a side-by-side
copy: its own app ID and name, no internet permission, and otherwise the same
code, native libraries and game data as the signed APK. The libraries were not
patched as on the emulator.

| Check | Result |
| --- | --- |
| Install, import of the game ZIP, first start, first run | pass |
| Xbox-style pad without a key layout, as in #80: right stick, camera at rest after using the triggers, RT opens the map, left stick, A, Start | pass |
| Xbox-style pad that Android 17 has its own layout for: same checks | pass |
| Generic HID pad, stick on Z/RZ and triggers on RX/RY: same checks | pass |
| Axis layout of a Retroid Pocket 5, stick on Z/RZ and triggers on GAS/BRAKE: same checks | pass |
| Keyboard in a run: D and W stop when released; Space, Tab, Left Ctrl and Esc work; the focused view accepts no text | pass |
| Keyboard only, 5.5 minutes with level-ups, deaths and restarts | keys kept working in runs and menus, no crash |
| Mouse camera | pass |
| Leaving the app with W held | paused on return, key not stuck |
| Right stick setup in the launcher | saves RX/RY and shows the values |
| Touch mode: both sticks, A and pause | pass |
| Starting the app and a run, more than ten times | no crash |

## Signed APK

| | |
| --- | --- |
| Package | `com.megabonk.nativeport.splittest` |
| Version | `0.1.46-beta`, code 48 |
| Size | 64,984,804 bytes |
| SHA-256 | `008a4e00eb97fa613393837f43564dc633b767824521d3f5d3f78d4f478d56f3` |
| Signer SHA-256 | `bb2167e814b376d57c1f6a685a9255953f07efe64a91725e56e59f6cebcd8774` |

- Installed over the published 0.1.45, it left all 55 files in the app's data
  folders identical. The edited touch layout still applied afterwards.
- Earlier candidates with the same native libraries were used for the mouse,
  typing, touch editor, L3/R3 rule and WASD checks above. Later changes were
  limited to the launcher's stick setup and help text, and to how the activity
  applies a saved setup. The controller, keyboard app and update checks were
  repeated on this APK.
- The first candidate crashed once on its first launch, inside the emulator's ARM
  translation. Later candidates then started 20 of 20 times and 0.1.45 10 of 10.

## Coverage limits

- All controllers, keyboards and mice were virtual. No PDP controller, Retroid
  Pocket 4 or Tecno Spark 30C was tested.
- The update over 0.1.45, the test keyboard app, the L3/R3 rules and the WASD
  option were only checked on the emulator.
- #68's cause is not confirmed. The new rules cover pads like the one in #80 and
  devices that list no axes. A handheld's own screen mapping can also take the
  stick before apps see it; the setup dialog helps to tell these apart.
- #81's report does not name the keyboard app. The test app shows how the fault
  happens, not that the reporter's app behaves the same way.
- Opening a value box in the settings gives the text editor focus until the run
  resumes, so a keyboard app can still take keys in that menu. A physical
  keyboard cannot type into those boxes, only the on-screen one. Both are the
  same in 0.1.45.
