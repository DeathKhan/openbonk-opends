# Prepared-data ARM64 candidate

This edition accepts a compatible prepared Android OBB or OpenBonk-data.zip. A queued Steam ZIP can supply text and textures. It cannot prepare a playable installation by itself. Direct DroidDeck preparation and standalone Steam ZIP conversion depend on private conversion templates and remain confined to the private build.

## Build and check locally

Start with a trusted, freshly compiled ARM64 Gradle export containing the launcher and matching SplitExpectedData. The script reuses its IL2CPP and metadata, so rebuild the Unity player after changing C# or game data. Keep both trees outside the checkout. Use a new output directory and the [developer prerequisites](../README.md), rsync, offline Gradle dependencies, JDK 17 and Android build-tools 36. Set OPENDS_GRADLE_JDK, OPENDS_UNITY_ANDROID and OPENDS_BUILD_TOOLS to override local tool paths.

Set `compiled_gradle` to the compiled OpenDS player export and `prepared` to a new output directory. The example uses version code 13. The packaging check requires a version code above the one in the Android update feed.

```sh
bash opends/release/prepared.sh "$compiled_gradle" "$prepared" 13 0.1.0-alpha.13.droiddeck
python3 opends/release/test_check.py
python3 opends/tests/release.py
```

The script assembles an unsigned APK in isolation, removes local home prefixes from native libraries, verifies that executable sections are unchanged, aligns the APK and runs a pre-signing check. It omits diagnostic assets, the conversion generator and native texture converter, private panel textures and unused storage permissions. The notices viewer reads the OpenDS library’s bundled texts.

Sign the aligned candidate separately using the established release key. Set OPENDS_RELEASE_CERT_SHA256 from the trusted release record independently of the candidate. Before upload, run

```sh
python3 opends/release/check.py "$signed_apk"
```

The signed check requires a single matching signer, the production ID, a version code above the currently advertised release, ARM64 and the expected content. It rejects the preview, private templates, missing notices, debug builds and unexpected storage or phone permissions. It reads the local update index and does not publish. The existing update workflow separately validates the published file before advertising it.

## Personal DroidDeck installer

On the handheld, **Install from DroidDeck** opens the installed game's folder. Approve it once. OpenDS checks the files, prepares the Android data and enables **Play**. The Game tab also accepts a Steam ZIP or a prepared Android import. Saves can be brought across separately with **Sync DroidDeck saves**.

<a id="build-and-verify-both-platforms"></a>

### Build from your Steam installation

On Linux x86-64, install the [build prerequisites](../../docs/BUILD_QUICKSTART.md#prerequisites) and activate the project's Python environment. Set `game` to the installed Megabonk folder containing `Megabonk_Data`. The builder detects the Windows or Linux Steam version and verifies the resulting installer against that copy.

```sh
python opends/release/droiddeck.py \
    --game "$game" \
    --unity "$unity" --assetripper "$ripper" --json-jar "$json_jar" \
    --keystore "$keystore" --alias "$key_alias" --output "$new_build"
```

The key alias must belong to your existing Android signing key. Signing prompts for its password. To verify an upgrade against a known certificate, set `OPENDS_RELEASE_CERT_SHA256` to its SHA-256 digest. Omit the two signing arguments to create an unsigned APK. Set `OPENDS_GRADLE_JDK` to JDK 17 when overriding Unity's Java installation and `ANDROID_HOME` to the Android SDK. Add `--check` to validate the inputs before starting the build.

The signed result is `installer/OpenBonk-OpenDS-personal.apk` inside the output directory. Its checksum appears after the installer reconstructs the expected Android data from the Steam files. The command also checks the Duo rendering profile and scans the final libraries and conversion archives for paths from the build machine.

To make one installer that accepts either Steam version, use `--game "$linux_game" --windows-game "$windows_game"`. The builder verifies each import separately. A completed conversion can be reused with `--converter`. Use `--player` for a newer compiled player and `--programs` for previously built Unity post-processing bundles.

This produces a personal APK with the Android-compiled game runtime, its matching metadata and conversion templates. The public APK and the personal installer have different first-run requirements.

### Individual build stages

Start with the OpenDS checkout, Python environment and staging step in the [Linux setup guide](../../docs/BUILD_QUICKSTART.md#build). Set `linux_game` and `windows_game` to the Steam install folders containing `Megabonk_Data`. Set `ripper`, `unity` and `json_jar` to the tools listed under [prerequisites](../../docs/BUILD_QUICKSTART.md#prerequisites). Choose four new directories outside the checkout for `converter`, `prepared`, `engine` and `personal`.

To check the inputs before the long export, add `--check` to the first converter command. When Gradle needs to fetch missing dependencies, add `--gradle-online` to the build.

```sh
export OPENDS_PYTHON="$PWD/.venv/bin/python"
opends/local/source-converter.sh --game "$linux_game" --windows-game "$windows_game" \
    --assetripper "$ripper" --unity "$unity" --json-jar "$json_jar" \
    --application-id dev.opends.conversionresearch --output "$converter"

player="$converter/dual-launcher/gradle"
bash opends/release/prepared.sh "$player" "$prepared" 15 0.1.0-alpha.15.personal --duo-rendering

postprocessing_package="$converter/steam/build/workspace/Library/PackageCache/com.unity.postprocessing@3.4.0"
"$OPENDS_PYTHON" tools/build-independent-postprocess-study.py --unity "$unity" \
    --package "$postprocessing_package" --output "$engine" --vulkan-pretransform --include-compute --verify-pinned

converted_data="$converter/research/canonical/final.obb"
opends/local/droiddeck.sh "$prepared/gradle" "$player" "$personal" \
    --unity-programs "$engine/bundles" "$converted_data"
```

`--duo-rendering` selects threaded rendering, supplies worker counts of three foreground and two background workers when the export has no counts configured, and sets the Unity mixer to 48 kHz with 512-sample blocks. The launcher recognizes the Retroid Pocket Duo Lite Plus at startup and gives Unity's main thread cores 3–7 and its graphics and job workers cores 3–6. Explicit Unity startup affinity arguments take precedence.

Both packaging paths check the compiled minimap, ARM64 blitter, Unity settings and launcher arguments in the finished Duo-profiled APK. To repeat the check on a signed download, run `python3 opends/release/check_duo_profile.py path/to/installer.apk`.

The quest dashboard and locked portraits also need the matching compiled Unity player. The prepared and DroidDeck packagers check the export for the quest visibility and silhouette methods before staging the Android menu.

The Unity step builds the post-processing programs from package 3.4.0 in an empty project. The packager checks the resulting binaries against the Android player's shader objects and stores each match once.

The packager also finds the original Steam inputs and Android scenes in a standard converter export. If you keep these in separate directories, pass `--steam-scenes "$converted_data" "$converter"` to the same command. At installation, OpenDS takes matching scene fields from the player's chosen game folder. It preserves the Android version of any field that changed in the port.

**Updating an earlier personal build.** Use its prepared player as the first argument. For an update that switches clips and textures to the player's copy, add the following arguments to the packaging command. The packager repeats the conversion from the earlier data, verifies every retained archive entry and keeps the earlier data checksums for existing players.

```sh
--player-assets "$previous_final_obb" "$converted_data" "$linux_game/Megabonk_Data" \
    "$converter/research/texture-study/report.json" "$converter/research/native/libopenbonk_texture.so"
```

For updates that only repack equivalent data, use `--equivalent-data "$previous_final_obb" "$converted_data"`.

Sign the APK with your Android keystore. An in-place update requires the same signing key as the installed app. To install beside the public APK, add `--test` to `droiddeck.sh` and use a separate output directory. That installation has its own saves, game data and folder permissions.

```sh
signer="$ANDROID_HOME/build-tools/36.0.0/apksigner"
"$signer" sign --ks "$keystore" --out "$personal/OpenBonk-OpenDS.apk" \
    "$personal/OpenDS-DroidDeck-personal-unsigned.apk"
"$signer" verify --verbose "$personal/OpenBonk-OpenDS.apk"
```

On the handheld, choose **Install from DroidDeck**. Android opens the game folder for approval on first use. If an older DroidDeck build opens the file picker at its home screen, browse to the installed game's `Megabonk_Data` folder in DroidDeck. OpenDS verifies the installed files and prepares them on the device. **Play** becomes available when preparation finishes. The manual ZIP and prepared Android data imports are also available.

The personal installer reads translated text, animation samples and texture mipmaps from the player's selected Steam installation. It checks the supported game version before conversion. The Android player still includes compiled game code, its matching IL2CPP metadata and other Unity resources. Public Alpha 12 accepts prepared Android data. [Alpha 15 handheld and Arch checks](DUO-CHECKS.md#alpha-15-on-the-pocket-duo-lite-plus)

## Scope of the December 30 audit

The prepared 0.1.0-alpha.1 candidate passed the native linkage and content checks, Android lint and alignment. Two isolated Gradle assemblies from the same compiled Unity export produced the same entry names. Only libgame and libswappywrapper differed in payload, with matching executable sections. This is not a second clean Unity export. The signed candidate verified with one signer under Android v2 and v3. All 499 signed entries were scanned with no local home path matches. A path scan cannot detect every kind of private data.

The package includes the OpenDS GPL text, DualKit Apache license, font credits and known Steam and texture notices. The OpenDS native host does not require the legacy second-screen libraries. The full APK still uses Unity, game-derived IL2CPP code and metadata, Rewired, artwork and other upstream components. Their provenance and redistribution terms need separate review. The OpenDS license covers the OpenDS module. Keep matching source and build instructions with any authorized binary distribution.

A fresh install accepted a matching OBB through the Android picker. The signed upgrade reused it. New players still need an accessible way to create that data. Score and replay submissions are disabled for the production and test IDs. Some Unity ELF segments use 4 KiB alignment, so ZIP alignment alone cannot establish 16 KiB device compatibility. See the [Duo test record](DUO-CHECKS.md).
