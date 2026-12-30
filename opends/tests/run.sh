#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}"
ANDROID_JAR="${ANDROID_PLATFORM_JAR:-$(ls -1d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1)}"

TMP="$(mktemp -d "${TMPDIR:-/tmp}/opends-test.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT

javac --release 11 -cp "$ANDROID_JAR" -d "$TMP" \
    "$ROOT/android/OpenDsDisplayFinder.java" \
    "$ROOT/android/OpenDsNative.java" \
    "$ROOT/android/OpenDsHost.java" \
    "$ROOT/interop/DualKitTalk.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherDroidDeck.java" \
    "$ROOT/android/OpenDsPresentation.java" \
    "$ROOT/tests/OpenDsDisplayFinderTest.java"

java -cp "$TMP:$ANDROID_JAR" dev.opends.OpenDsDisplayFinderTest
