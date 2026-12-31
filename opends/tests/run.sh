#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}"
ANDROID_JAR="${ANDROID_PLATFORM_JAR:-$(ls -1d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1)}"

TMP="$(mktemp -d "${TMPDIR:-/tmp}/opends-test.XXXXXX")"
trap 'rm -rf "$TMP"' EXIT

javac --release 11 -cp "$ANDROID_JAR" -d "$TMP" \
    "$ROOT"/android/*.java "$ROOT"/tests/{Route,Labels,Combat,Offers,Builds,Controls,Heroes,History,LoadingBorder,PlayerArguments,Quest,Shop}Test.java \
    "$ROOT/interop/DualKitTalk.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherDroidDeck.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherGameFolder.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherSteamInventory.java" \
    "$ROOT/tests/OpenDsDisplayFinderTest.java" \
    "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherImportGate.java" "$ROOT/tests/ImportCompletionTest.java"

java -cp "$TMP:$ANDROID_JAR" dev.opends.OpenDsDisplayFinderTest
java -cp "$TMP" com.megabonk.launcher.ImportCompletionTest
java -cp "$TMP" dev.opends.RouteTest
java -cp "$TMP" dev.opends.LabelsTest
java -cp "$TMP" dev.opends.CombatTest
java -cp "$TMP" dev.opends.OffersTest
java -cp "$TMP" dev.opends.ShopTest
java -cp "$TMP" dev.opends.BuildsTest
java -cp "$TMP" dev.opends.ControlsTest
java -cp "$TMP:$ANDROID_JAR" dev.opends.HeroesTest
java -cp "$TMP" dev.opends.HistoryTest
java -cp "$TMP:$ANDROID_JAR" dev.opends.LoadingBorderTest
java -cp "$TMP" dev.opends.PlayerArgumentsTest
java -cp "$TMP" dev.opends.QuestTest
python3 "$ROOT/release/test_duo_audio.py"
# The Android SDK ships throw-only JSON stubs. Reuse the local Gradle cache when available.
json_jar="${OPENDS_JSON_JAR:-$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.json/json" -name 'json-[0-9]*.jar' ! -name '*-sources.jar' ! -name '*-javadoc.jar' -print -quit 2>/dev/null || true)}"
if [[ -f "$json_jar" ]]; then
    javac --release 11 -cp "$TMP:$json_jar:$ANDROID_JAR" -d "$TMP" \
        "$ROOT/tests/JournalTest.java" \
        "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherProfileZipValidator.java" \
        "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherProfileExport.java" \
        "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherSaveCheck.java" \
        "$ROOT/../unity/OpenBonk/Assets/AndroidSplitLauncher/LauncherDroidDeckSaves.java" \
        "$ROOT/tests/DroidDeckSavesTest.java"
    java -cp "$TMP:$json_jar:$ANDROID_JAR" dev.opends.JournalTest
    java -cp "$TMP:$json_jar:$ANDROID_JAR" com.megabonk.launcher.DroidDeckSavesTest
else
    echo "SKIP: set OPENDS_JSON_JAR to run the journal and DroidDeck save tests"
fi
echo "12f1e58f79d18d2ef49d923d801baade892769289bfcb9444769b6a4f7847007  $ROOT/../docs/fonts/alagard.ttf" | sha256sum -c -

cc -std=c11 -Wall -Wextra -Werror -I"$ROOT/native" "$ROOT/native/survey.c" "$ROOT/tests/survey_test.c" -lm -o "$TMP/survey"
"$TMP/survey"

if [[ "${OPENDS_CHECK_ANDROID:-0}" == 1 ]]; then
    bash "$ROOT/stage.sh" "$TMP/Assets"
    # A new panel component must make it into the Unity export as well as the checkout.
    for src in "$ROOT"/unity/OpenDs*.cs; do
        target="$TMP/Assets/OpenDS/${src##*/}"
        if [[ "${src##*/}" == OpenDsController.cs ]]; then
            target="$TMP/Assets/OpenDS/Readback/OpenDsController.cs"
        fi
        cmp "$src" "$target"
    done
    aar="$TMP/Assets/Plugins/Android/opends.aar"
    unzip -p "$aar" assets/opends/alagard.ttf | cmp - "$ROOT/../docs/fonts/alagard.ttf"
    unzip -p "$aar" assets/opends/ALAGARD.txt | grep -q 'Hewett Tsoi'
    unzip -p "$aar" jni/arm64-v8a/libopends.so >"$TMP/libopends.so"
    readelf -d "$TMP/libopends.so" >"$TMP/dependencies"
    grep -q 'SONAME.*\[libopends.so\]' "$TMP/dependencies"
    if grep 'NEEDED' "$TMP/dependencies" | grep -Ev '\[lib(m|dl|c|jnigraphics)\.so\]'; then
        echo 'Unexpected native dependency' >&2
        exit 1
    fi
    nm -D --defined-only "$TMP/libopends.so" >"$TMP/symbols"
    for symbol in opends_version opends_survey opends_explored Java_dev_opends_OpenDsNative_blitRgbaFlipped Java_dev_opends_OpenDsNative_decodePanelTexture; do
        grep -q " T ${symbol}$" "$TMP/symbols"
    done
    # The preview socket and control scripts must never enter the production AAR.
    unzip -p "$aar" classes.jar >"$TMP/classes.jar"
    jar tf "$TMP/classes.jar" >"$TMP/classes.list"
    if grep -E '(^|/)(PanelPreview|LivePanel|ReferenceReplay)(\$|\.)' "$TMP/classes.list" ||
       find "$TMP/Assets/OpenDS" -name 'Studio*.cs' | grep -q .; then
        echo 'Studio component in the production plugin' >&2
        exit 1
    fi
    echo "OpenDS Android library, release isolation and native linkage passed"
fi
