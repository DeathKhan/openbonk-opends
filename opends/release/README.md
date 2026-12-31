# Prepared-data ARM64 candidate

This edition accepts a compatible prepared Android OBB or OpenBonk-data.zip. A queued Steam ZIP can supply text and textures. It cannot prepare a playable installation by itself. Direct DroidDeck preparation and standalone Steam ZIP conversion depend on private conversion templates and remain confined to the private build.

## Build and check locally

Start with a trusted, freshly compiled ARM64 Gradle export containing the launcher and matching SplitExpectedData. The script reuses its IL2CPP and metadata, so rebuild the Unity player after changing C# or game data. Keep both trees outside the checkout. Use a new output directory and the [developer prerequisites](../README.md), rsync, offline Gradle dependencies, JDK 17 and Android build-tools 36. Set OPENDS_GRADLE_JDK, OPENDS_UNITY_ANDROID and OPENDS_BUILD_TOOLS to override local tool paths.

```sh
bash opends/release/prepared.sh "$compiled_gradle" "$new_directory" 1 0.1.0-alpha.1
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

Build the converter from your copy of Megabonk using the [developer prerequisites and supported Steam version](../../docs/BUILD_QUICKSTART.md). The following preset reads localization tables, textures, meshes and animations from the selected game files at install time. It uses the existing Android player conversion rules. On the build machine, set `OPENDS_PYTHON` to the Python interpreter in the conversion environment.

```sh
opends/local/source-converter.sh --game "$linux_game" --windows-game "$windows_game" \
    --assetripper "$ripper" --unity "$unity" --json-jar "$json_jar" \
    --application-id dev.opends.conversionresearch --output "$converter"
opends/local/droiddeck.sh "$prepared/gradle" "$converter/dual-launcher/gradle" "$personal"
```

When upgrading a player made with the earlier converter, its game data can have a different checksum. Pass `--equivalent-data "$previous_final_obb" "$converter/research/canonical/final.obb"` to the second command. The builder checks every retained entry, compares the decompressed Unity localization data, and verifies the Android catalog before accepting removal of desktop duplicates. It keeps the earlier checksum so existing installs and manual imports continue to work. A changed game asset requires a matching player build.

To use Unity's post-processing programs in both platform conversions, build them once from the local Unity 3.4.0 post-processing package in an empty project. Run the following before assembling the personal APK, then pass `--unity-programs "$engine/bundles" "$converter/research/canonical/final.obb"` to `droiddeck.sh`.

```sh
"$OPENDS_PYTHON" tools/build-independent-postprocess-study.py --unity "$unity" \
    --package "$postprocessing_package" --output "$engine" --vulkan-pretransform --include-compute --verify-pinned
```

The builder checks the independent program binaries against the matching shader objects in your Android player. The installer stores each matching program once and uses it while preparing your local game data. The Android-specific programs come from Unity's package.

Sign `$personal/OpenDS-DroidDeck-personal-unsigned.apk` with your existing key. For a clean install test alongside your everyday app, pass `--test` and use a separate output directory. The test app has its own game data, saves and Android folder permissions.

On the handheld, choose **Install from DroidDeck**. Android opens the game folder for approval on first use. OpenDS verifies the installed files and prepares them on the device. **Play** becomes available when preparation finishes. The manual ZIP and prepared Android data imports are also available.

The converter reads translated values by table and entry ID from the selected Steam installation, including tables that Unity renamed between exports. It keeps Android edits when a source value differs. The personal APK still includes partially filled Unity data for other resources. Keep this build in your own library. The [Pocket Duo install test](DUO-CHECKS.md#personal-installer-from-droiddeck-31-december-2026) records the tested Steam inputs and Android output.

## Scope of the December 30 audit

The prepared 0.1.0-alpha.1 candidate passed the native linkage and content checks, Android lint and alignment. Two isolated Gradle assemblies from the same compiled Unity export produced the same entry names. Only libgame and libswappywrapper differed in payload, with matching executable sections. This is not a second clean Unity export. The signed candidate verified with one signer under Android v2 and v3. All 499 signed entries were scanned with no local home path matches. A path scan cannot detect every kind of private data.

The package includes the OpenDS GPL text, DualKit Apache license, font credits and known Steam and texture notices. The OpenDS native host does not require the legacy second-screen libraries. The full APK still uses Unity, game-derived IL2CPP code and metadata, Rewired, artwork and other upstream components. Their provenance and redistribution terms need separate review. The OpenDS license covers the OpenDS module. Keep matching source and build instructions with any authorized binary distribution.

A fresh install accepted a matching OBB through the Android picker. The signed upgrade reused it. New players still need an accessible way to create that data. Score and replay submissions are disabled for the production and test IDs. Some Unity ELF segments use 4 KiB alignment, so ZIP alignment alone cannot establish 16 KiB device compatibility. See the [Duo test record](DUO-CHECKS.md).
