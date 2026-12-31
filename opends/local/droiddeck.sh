#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Assemble a personal installer from a matching player and local converter export.
set -euo pipefail
umask 077
usage() {
    echo "Usage: $0 PREPARED_GRADLE CONVERTER_GRADLE NEW_DIRECTORY [--test] [--equivalent-data PREVIOUS_OBB CONVERTED_OBB | --player-assets PREVIOUS_OBB CONVERTED_OBB STEAM_DATA TEXTURE_MANIFEST ENCODER] [--unity-programs BUNDLES CONVERTED_OBB] [--steam-scenes CONVERTED_OBB CONVERTER_ROOT]" >&2
    exit 2
}
[[ $# -ge 3 ]] || usage
player=$(realpath -e "$1")
converter_project=$(realpath -e "$2")
out=$(realpath -m "$3")
shift 3
test_package=false
contract_args=()
engine_args=()
scene_args=()
while (( $# )); do
    case $1 in
        --test) test_package=true; shift ;;
        --equivalent-data)
            [[ $# -ge 3 && ${#contract_args[@]} -eq 0 ]] || usage
            contract_args=(--equivalent-data "$(realpath -e "$2")" "$(realpath -e "$3")"); shift 3 ;;
        --player-assets)
            [[ $# -ge 6 && ${#contract_args[@]} -eq 0 ]] || usage
            contract_args=(--player-assets)
            for input in "${@:2:5}"; do contract_args+=("$(realpath -e "$input")"); done
            shift 6 ;;
        --unity-programs)
            [[ $# -ge 3 && ${#engine_args[@]} -eq 0 ]] || usage
            engine_args=("$(realpath -e "$2")" "$(realpath -e "$3")"); shift 3 ;;
        --steam-scenes)
            [[ $# -ge 3 && ${#scene_args[@]} -eq 0 ]] || usage
            scene_args=("$(realpath -e "$2")" "$(realpath -e "$3")"); shift 3 ;;
        *) usage ;;
    esac
done
[[ ! -e $out && "$out/" != "$player/"* && "$out/" != "$converter_project/"* ]] || {
    echo 'Use a new output directory outside both Gradle exports.' >&2; exit 2;
}
cd "$(dirname "$0")/../.."
main=unityLibrary/src/main
converter="$converter_project/$main"
java=com/megabonk/launcher
expected=java/$java/SplitExpectedData.java
python3 opends/release/check_menu_runtime.py "$player/$main/assets/bin/Data/Managed/Metadata/global-metadata.dat"
contract=$("${OPENDS_PYTHON:-python3}" opends/local/installer_data.py "$player/$main/$expected" "$converter/$expected" "${contract_args[@]}")
parts=(assets/openbonk-diagnostic java/com/openbonk/dataprep java/$java/LauncherDiagnosticGenerator.java jniLibs/arm64-v8a/libopenbonk_texture.so)
for part in "${parts[@]}"; do
    [[ -e "$converter/$part" && ! -e "$player/$main/$part" ]] || {
        echo "Expected a prepared player and a local converter with $part." >&2; exit 1;
    }
done
data=$converter/assets/openbonk-diagnostic
[[ -s "$data/generated-audio-template.openbonk" && ( ! -f "$data/dual-platform" || -s "$data/windows/generated-audio-template.openbonk" ) ]] || {
    echo 'The local converter is missing its game data template.' >&2; exit 1;
}
if (( ${#scene_args[@]} == 0 )) && [[ -f "$data/localization-plan.json" ]]; then
    case $converter_project in
        */dual-launcher/gradle) export_root=${converter_project%/dual-launcher/gradle} ;;
        */research/launcher/gradle) export_root=${converter_project%/research/launcher/gradle} ;;
        *) export_root= ;;
    esac
    if [[ -n $export_root && -f "$export_root/research/canonical/final.obb" && -f "$export_root/research/steam.zip" &&
            ( ! -f "$data/dual-platform" || -f "$export_root/windows-research/steam.zip" ) ]]; then
        scene_args=("$export_root/research/canonical/final.obb" "$export_root")
    fi
fi
project="$out/gradle"
mkdir -p "$project"
rsync -a --exclude='build/' --exclude=.gradle/ --exclude=.cxx/ --exclude=symbols/ \
    --exclude="/$main/Il2CppOutputProject/" --exclude="/$main/jniStaticLibs/" "$player/" "$project/"
for part in "${parts[@]}"; do
    mkdir -p "$(dirname "$project/$main/$part")"
    cp -a "$converter/$part" "$project/$main/$part"
done
if (( ${#engine_args[@]} || ${#scene_args[@]} )); then
    engine=analysis/data-conversion/android
    cp "$engine/SteamEnginePrograms.java" "$engine/SteamSceneFields.java" "$engine/SteamLocalizationObb.java" "$project/$main/java/com/openbonk/dataprep/"
    cp "$engine/LauncherDiagnosticGenerator.java" "$project/$main/java/$java/"
fi
if (( ${#engine_args[@]} )); then
    "${OPENDS_PYTHON:-python3}" opends/local/engine_programs.py "$project/$main/assets/openbonk-diagnostic" "${engine_args[@]}" "$converter/$expected"
fi
if (( ${#scene_args[@]} )); then
    "${OPENDS_PYTHON:-python3}" opends/local/scene_fields.py "$project/$main/assets/openbonk-diagnostic" "${scene_args[@]}" "$converter/$expected"
fi
for file in unity/OpenBonk/Assets/AndroidSplitLauncher/*.java; do
    [[ $file == */SplitExpectedData.java ]] || cp "$file" "$project/$main/java/$java/"
done
bash opends/stage.sh "$out/Assets"
cp "$out/Assets/Plugins/Android/opends.aar" "$project/unityLibrary/libs/"
# Older Duo-profiled exports already have the worker limits but still use Unity's default mixer.
unity_data="$project/$main/assets/bin/Data"
duo_profile=false
if grep -Fqx 'gfx-disable-mt-rendering=0' "$unity_data/boot.config" &&
        grep -Fqx 'job-worker-count=3' "$unity_data/boot.config" &&
        grep -Fqx 'background-job-worker-count=2' "$unity_data/boot.config"; then
    duo_profile=true
    python3 opends/release/duo_audio.py "$unity_data/globalgamemanagers"
fi
printf '%s\n' "$contract" > "$project/$main/$expected"
if [[ $test_package == true ]]; then
    # A separate app ID gives the acceptance test its own OBB, saves and folder permissions.
    sed -i -E 's/^( *(applicationId|namespace) )"dev\.opends\.megabonk"$/\1"dev.opends.megabonk.installtest"/' "$project/launcher/build.gradle"
    grep -q 'applicationId "dev.opends.megabonk.installtest"' "$project/launcher/build.gradle"
fi
android=${OPENDS_UNITY_ANDROID:-$HOME/.local/share/opends-build/unity/Editor/Data/PlaybackEngines/AndroidPlayer}
export JAVA_HOME="${OPENDS_GRADLE_JDK:-$HOME/Android/jdk-17}"
tools=${OPENDS_BUILD_TOOLS:-${ANDROID_HOME:-$HOME/Android/sdk}/build-tools/36.0.0}
(
    cd "$project"
    "$JAVA_HOME/bin/java" -classpath "$android/Tools/gradle/lib/gradle-launcher-7.6.jar" \
        org.gradle.launcher.GradleMain --offline --no-daemon :launcher:assembleRelease -x :unityLibrary:BuildIl2CppTask
)
apk="$out/OpenDS-DroidDeck-personal-unsigned.apk"
python3 opends/release/clean_paths.py "$project/launcher/build/outputs/apk/release/launcher-release-unsigned.apk" "$out/clean-raw.apk"
"$tools/zipalign" -P 16 4 "$out/clean-raw.apk" "$apk"
if [[ $duo_profile == true ]]; then
    python3 opends/release/check_duo_profile.py "$apk"
fi
echo "Personal installer, unsigned: $apk"
