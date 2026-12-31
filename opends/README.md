# Building the OpenDS integration

For rapid iteration on Arch, open [OpenDS Studio](studio/README.md). It includes a paired panel preview, Linux Unity with a live Android panel, and a full two-display Android emulator.

OpenDS has three parts. The [ARM64 library](native/opends.h) handles map pixels, fog queries and distance sorting. The [Unity adapter](unity/OpenDsRun.cs) reads the active game scene and validates actions. The [Android host](android/OpenDsHost.java) displays a non-focusable panel, handles touch and controller input, and coordinates with an optional keyboard. These parts are built together. Building the game requires neither the previous dual-screen APK nor its plugins.

## Build from source

Use a private workspace for the player’s game, converter output, Unity export and signing material. Install the Android 36 SDK, build-tools 36, a Linux Android NDK, JDK, a host C compiler, binutils, Python and zip/unzip. The full game also uses a licensed Unity 2023.2.22f1 editor with Android support, the matching SDK, NDK and Java tools, AssetRipper, the pinned Python dependencies and compatible local Steam inputs.

Run these from the OpenDS checkout.

```sh
export ANDROID_HOME="$HOME/Android/sdk"
bash opends/tests/source/run.sh
OPENDS_CHECK_ANDROID=1 bash opends/tests/run.sh
python3 opends/tests/release.py
bash opends/stage.sh
```

Staging produces an Android archive containing the display classes, ARM64 library, font and package-visibility queries. It places the C# adapter and a separate unsafe readback assembly in Unity’s Assets directory. Re-run staging after an edit. Generated copies are ignored by Git. The Android archive alone cannot launch a game.

Use a fresh workspace and Android export for a private game build, with a test application ID such as `dev.opends.megabonk.preview`. Provide both Steam installations to build a converter for Windows and Linux game files. Run the launcher builder with `--check` to verify the prerequisites before the export. [Toolchain setup](../docs/BUILD_QUICKSTART.md) · [Build the personal DroidDeck installer](release/README.md#personal-droiddeck-installer)

### Test a build with the local converter

On a fresh test installation, finish downloading Megabonk in DroidDeck. In the OpenDS personal installer, choose **Install from DroidDeck** and grant Android read access to **Megabonk_Data**. If Android opens elsewhere, select DroidDeck in the picker sidebar and open **steamapps → common → Megabonk → Megabonk_Data**. Wait for **Game files: ready**, relaunch, and confirm that **Play** still works.

To exercise manual input, use **Choose game folder** for a copied installation or **Megabonk game files ZIP** for a ZIP containing **Megabonk_Data** at the top level. For a ZIP over 1 GiB, run the [Steam ZIP tool](../tools/create-launcher-steam-zip.py) with its [file list](../tools/launcher-steam-inputs.json) alongside it. Pass your compatible game data folder and a new output ZIP path. [Fresh install and Forest run on the Duo](release/DUO-CHECKS.md#personal-installer-from-droiddeck-31-december-2026)

## How a run works

- [OpenDsController](unity/OpenDsController.cs) pairs asynchronous readback with the camera origin, heading, view size and player facing from the same frame. The stage option uses an existing square world texture when available. It does not enable another camera. Only one map frame may be awaiting a draw. When the panel is absent or displaying a menu, readback stops. The upper minimap stays visible until a lower frame has drawn.
- [OpenDsSurvey](unity/OpenDsSurvey.cs) sends discovered interactables, the game’s exploration grid and run data. The [map](android/OpenDsPresentation.java) applies the grid in world coordinates. Zoom and pan move the image and pins together. Labels occupy a ring outside the map. North remains gold regardless of heading.
- [OpenDsGameFont](android/OpenDsGameFont.java) supplies the same Alagard typeface to the launcher and lower panel from the Android archive. It is available before a game is imported. Instructions and editable fields use Android’s reading font. The panel falls back to Jersey 10 if Alagard fails to load.
- [OpenDsPreviews](unity/OpenDsPreviews.cs) requests icons for visible choices and equipment from the running player, with at most two 64 × 64 readbacks outstanding. Each Android presentation caches at most 80 live images in memory. Local symbols cover missing previews.
- [OpenDsChoices](unity/OpenDsChoices.cs) scopes actions to the current window and rechecks the selected button, label, state and generation before submitting on the game thread. [OpenDsDetails](unity/OpenDsDetails.cs) reads the catalog and run details only when requested. Item plans and the last 20 run timelines are stored separately from game saves.
- [OpenDsDisplayFinder](android/OpenDsDisplayFinder.java) uses known handheld panel names for Auto. Generic displays require an explicit selection. The optional [Panel Actions client](interop/DualKitTalk.java) listens to the selected keyboard. It comes from [DualKit](https://github.com/DeathKhan/DualKit) revision `6e55644ea2a3312a22a56374469bdf6459caac09` under [Apache 2.0](interop/LICENSE-Apache-2.0). Without that signal, Android display discovery still works. Recent development builds also report an occupied panel for clients that request no keyboard actions. Android’s top-resumed callback is the fallback. After an ambiguous focus loss, allow the user to reclaim the panel from the game menu or with Select + Y.
- [LauncherDroidDeck](../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherDroidDeck.java) uses Android’s folder picker and persists a read grant. [LauncherGameFolder](../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherGameFolder.java) checks every required file against the versioned inventory and stages a private archive for the same transaction as a manual ZIP. No rooted filesystem access or Steam session is used for folder import.

## Test without Unity

For rapid layout changes, [preview the lower screen on Arch](preview/README.md). Run OpenDS alone with a sample map or compare both Android views using a local reference APK. The [panel inventory](REFERENCE-PANEL.md) and [native behavior notes](REFERENCE-NATIVE.md) describe what to check on a handheld.

For the device probes, run the following from the repository root.

```sh
bash opends/tests/device/build.sh
bash opends/tests/source/build.sh
bash opends/tests/source/run.sh /path/to/linux/Megabonk_Data /path/to/windows/Megabonk_Data
```

To include upgrade comparison, an exploration mask and a simulated stage camera, start the installed panel probe with these flags.

```sh
adb shell am start -S -n dev.opends.smoke/.Probe --ez offers true --ez fog true --ez stage true
```

The panel probe is `dev.opends.smoke`. By default it generates a forest pattern and uses the same packaged font as the launcher. Add `--ez pattern true` to show two color bands for testing camera rotation. No game data is needed.

Tap **Start run** and, if enabled, compare and take an upgrade. Try both **Stage map** and **Nearby map** under Route. Zoom, pan, add two stops and sort them. Open **Run → Builds**, customize a preset and inspect the [build controls](BUILDS.md). Tap the upper text field with the keyboard pinned below, then dismiss it to check panel return. The probe simulates the terrain, inventory, preview icons and run data. The source probe is `dev.opends.sourcecheck`. Approve only the data directory, wait for the verified file count, force-stop and reopen. It never launches the game. Both probes use disposable signing keys. Remove only the test packages when finished.

The [verification record](VERIFICATION.md) separates device results from the open release checks. See [feature coverage](PARITY.md) for differences from the earlier build. Run `python3 tools/audit_opends.py /path/to/candidate.apk` before publishing. This checks package contents and native linkage. The update workflow separately requires the production app ID, an increasing version code and the configured release certificate. No signing key is stored here.

## Distribution

The new OpenDS source is [GPL-3.0-or-later](LICENSE). See the [Alagard credit and usage terms](../docs/fonts/ALAGARD.txt), [Jersey 10 license](../docs/fonts/OFL.txt), [upstream notices](../third_party) and [DualKit license](interop/LICENSE-Apache-2.0). Unity, AssetRipper, Steam dependencies, the game, conversion templates and existing artwork have their own terms. Inventory and review them before distribution. An independent panel implementation does not make the commercial game or Unity open source.
