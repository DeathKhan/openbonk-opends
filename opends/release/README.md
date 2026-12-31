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

## Scope of the December 30 audit

The prepared 0.1.0-alpha.1 candidate passed the native linkage and content checks, Android lint and alignment. Two isolated Gradle assemblies from the same compiled Unity export produced the same entry names. Only libgame and libswappywrapper differed in payload, with matching executable sections. This is not a second clean Unity export. The signed candidate verified with one signer under Android v2 and v3. All 499 signed entries were scanned with no local home path matches. A path scan cannot detect every kind of private data.

The package includes the OpenDS GPL text, DualKit Apache license, font credits and known Steam and texture notices. The OpenDS native host does not require the legacy second-screen libraries. The full APK still uses Unity, game-derived IL2CPP code and metadata, Rewired, artwork and other upstream components. Their provenance and redistribution terms need separate review. The OpenDS license covers the OpenDS module. Keep matching source and build instructions with any authorized binary distribution.

A fresh install accepted a matching OBB through the Android picker. The signed upgrade reused it. New players still need an accessible way to create that data. Score and replay submissions are disabled for the production and test IDs. Some Unity ELF segments use 4 KiB alignment, so ZIP alignment alone cannot establish 16 KiB device compatibility. See the [Duo test record](DUO-CHECKS.md).
