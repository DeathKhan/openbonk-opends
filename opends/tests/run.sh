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
    "$ROOT/android/OpenDsPages.java" \
    "$ROOT/interop/DualKitTalk.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherDroidDeck.java" \
    "$ROOT/android/OpenDsPresentation.java" \
    "$ROOT/tests/OpenDsDisplayFinderTest.java"

java -cp "$TMP:$ANDROID_JAR" dev.opends.OpenDsDisplayFinderTest

cc -std=c11 -Wall -Wextra -Werror -I"$ROOT/native" "$ROOT/native/survey.c" "$ROOT/tests/survey_test.c" -lm -o "$TMP/survey"
"$TMP/survey"

if [[ "${OPENDS_CHECK_ANDROID:-0}" == 1 ]]; then
    bash "$ROOT/stage.sh" "$TMP/Assets"
    aar="$TMP/Assets/Plugins/Android/opends.aar"
    unzip -p "$aar" jni/arm64-v8a/libopends.so >"$TMP/libopends.so"
    readelf -d "$TMP/libopends.so" >"$TMP/dependencies"
    grep -q 'SONAME.*\[libopends.so\]' "$TMP/dependencies"
    if grep 'NEEDED' "$TMP/dependencies" | grep -Ev '\[lib(m|dl|c|jnigraphics)\.so\]'; then
        echo 'Unexpected native dependency' >&2
        exit 1
    fi
    nm -D --defined-only "$TMP/libopends.so" >"$TMP/symbols"
    for symbol in opends_version opends_survey opends_explored Java_dev_opends_OpenDsNative_blitRgbaFlipped; do
        grep -q " T ${symbol}$" "$TMP/symbols"
    done
    echo "OpenDS Android library and native linkage passed"
fi
