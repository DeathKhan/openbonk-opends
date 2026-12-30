# OpenDS for OpenBonk

The module is still being integrated. Building the native library does not produce an Android app. The screenshots in the [project overview](../README.md) come from a separate Bonk Duo build.

## How a map frame reaches the second screen

- [OpenDsDisplayFinder](android/OpenDsDisplayFinder.java) ranks available displays, preferring the Retroid Pocket Duo Lite Plus and AYN Thor panel names.
- [OpenDsController](unity/OpenDsController.cs) requests map pixels from Unity and passes the frame and its camera angle to `OnMapFrameReady`.
- [The ARM64 copy routine](native/opends_blit.c) flips RGBA rows and sets the alpha channel for an Android bitmap.
- [OpenDsPresentation](android/OpenDsPresentation.java) draws the lower map and compass and provides zoom and pause controls.

The app still needs to connect these pieces. In particular, the host must subscribe to the frame event, deliver frames to the presentation, and handle display changes and input. Frame rate, battery use and audio need to be measured on an integrated build.

## Checks

From the repository root with the Android SDK installed, run `bash opends/tests/run.sh`. It checks display ranking and compass angles on the JVM. It does not install an APK or test the game launcher.

To build the ARM64 library with the Android NDK, run `bash opends/native/build.sh`.

The new code under this directory is licensed under [GPL-3.0-or-later](LICENSE). Upstream files retain their original terms.
