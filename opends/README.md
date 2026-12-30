# OpenDS for OpenBonk

The module is still being integrated. Building the native library does not produce an Android app. The screenshots in the [project overview](../README.md) come from a separate Bonk Duo build.

## What the replacement includes

The Android library is built from this tree. It does not load the older dual-screen plugin. Its ABI belongs to OpenDS, so swapping files inside an old APK will not work. Use the matching Unity and Android sources.

- [Native API](native/opends.h) reports the ABI version, checks explored cells and ranks nearby landmarks with camera-relative bearings. The map copier handles RGBA conversion and vertical orientation.
- [Survey](unity/OpenDsSurvey.cs) reads the game’s own fog, world coordinates, health, inventory and run data. [Choices](unity/OpenDsChoices.cs) lists visible, interactable buttons and rechecks the target before sending an action. Menus without accessible labels may still require the top screen.
- [Lower panel](android/OpenDsPages.java) offers the map, discovered landmarks, run summary and equipment. The top screen retains the original controls. No private game data or Unity binaries are shipped here.

This is a development build. The native and display tests do not establish feature parity or performance in a full game. Megabonk and Unity remain separate prerequisites.

## How a map frame reaches the second screen

- [OpenDsDisplayFinder](android/OpenDsDisplayFinder.java) ranks available displays, preferring the Retroid Pocket Duo Lite Plus and AYN Thor panel names.
- [OpenDsController](unity/OpenDsController.cs) requests map pixels from Unity and passes the frame and its camera angle to `OnMapFrameReady`.
- [The ARM64 copy routine](native/opends_blit.c) flips RGBA rows and sets the alpha channel for an Android bitmap.
- [OpenDsPresentation](android/OpenDsPresentation.java) draws the lower map and compass and provides zoom and pause controls.

[OpenDsRun](unity/OpenDsRun.cs) watches the active player’s minimap and submits its frames to [OpenDsHost](android/OpenDsHost.java). The host dismisses the presentation while the game is paused in Android, the screen disconnects, or an input panel claims that display. The presentation accepts touch without taking keyboard focus. Zoom crops only the lower view.

## Build the Android and Unity inputs

Run `bash opends/stage.sh` from the repository root before opening the Unity project. It uses Android SDK 36 and an NDK to build the ARM64 Android library, then stages that library and the Unity scripts under `unity/OpenBonk/Assets`. The generated copies are ignored by Git. Make edits here and rerun the command. For an isolated staging check, supply a temporary Assets directory as the first argument.

The [local build guide](../docs/BUILD_QUICKSTART.md) covers the remaining OpenBonk prerequisites. Use a fresh Unity export. Replacing the Java files alone in an older export omits the library and managed code. End-to-end gameplay with this integration still needs testing.

## Optional panel sharing

Android 10 and later can use Panel Actions v1 through the selected keyboard. No DualKit installation, special keyboard selection or root grant is required. OpenDS listens for the occupied display and advertises no shortcuts. If no host responds, the game continues with Android display discovery.

The [Talk client](interop/DualKitTalk.java) comes from [DualKit](https://github.com/DeathKhan/DualKit) at revision `6e55644ea2a3312a22a56374469bdf6459caac09` under the [Apache License 2.0](interop/LICENSE-Apache-2.0).

## Checks

From the repository root with the Android SDK installed, run `bash opends/tests/run.sh`. It checks display ranking, panel ownership and compass angles on the JVM, then uses a host C compiler to check fog bounds, headings and nearest-landmark selection. It does not install an APK or test the game launcher.

To build the ARM64 library with the Android NDK, run `bash opends/native/build.sh`.

To try the display component without Unity, run `bash opends/tests/device/build.sh`. This creates a separately signed **test app** in `opends/native/build/opends-probe.apk`. It contains a two-color orientation chart and sample menu data. It does not run Megabonk. Each build uses a temporary signing key. Uninstall a previous copy of `dev.opends.smoke` before installing a different build.

1. Open the test app on the top screen and tap **Start run** below.
2. Check that the upper half of the circle is gold and east is at the top. Tap **Pause** and verify command 3 in the OpenDsProbe log.
3. Open the text field above with a compatible lower-screen keyboard. The presentation should disappear, then return after the keyboard closes.
4. Remove the test app when finished. It uses a separate package and never opens a game save.

The new code under this directory is licensed under [GPL-3.0-or-later](LICENSE). Upstream files retain their original terms.
