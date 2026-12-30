# OpenDS for OpenBonk

The module is still being integrated. Building the native library does not produce an Android app. The screenshots in the [project overview](../README.md) come from a separate Bonk Duo build.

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

From the repository root with the Android SDK installed, run `bash opends/tests/run.sh`. It checks display ranking, panel ownership and compass angles on the JVM. It does not install an APK or test the game launcher.

To build the ARM64 library with the Android NDK, run `bash opends/native/build.sh`.

The new code under this directory is licensed under [GPL-3.0-or-later](LICENSE). Upstream files retain their original terms.
