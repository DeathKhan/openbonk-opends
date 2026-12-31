#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
umask 077
here=$(cd "$(dirname "$0")" && pwd)
cd "$here/../../.."
base=${OPENDS_BUILD:-${XDG_DATA_HOME:-$HOME/.local/share}/opends-build}
export OPENDS_STUDIO_ROOT=${OPENDS_STUDIO_ROOT:-$base/studio-linux}
root=$OPENDS_STUDIO_ROOT
src=${OPENDS_WORKSPACE:-$base/game-output/steam/build/workspace}
project=$root/workspace
editor=${UNITY_EDITOR:-$base/unity/Editor/Unity}
case ${1:-} in ""|--quick) ;; *) echo "Usage: build.sh [--quick]" >&2; exit 2;; esac
mkdir -p "$root"
exec 9>"$root/build.lock"
flock -n 9 || { echo "A Studio build is running." >&2; exit 1; }
if [[ ${1:-} == --quick && ! -x "$root/player/OpenDS.x86_64" ]]; then
    echo "A complete Linux build is required." >&2
    exit 1
fi
if [[ -L "$project" || "$(realpath -m "$src")" == "$(realpath -m "$project")" ]]; then
    echo "Studio requires a separate workspace." >&2; exit 1
fi
if [[ -e "$root/player" && ! -x "$root/player/OpenDS.x86_64" && -n "$(ls -A "$root/player")" ]]; then
    echo "Refusing to replace an unrelated player directory." >&2; exit 1
fi
if [[ ! -f "$project/.openbonk-workspace.json" ]]; then
    [[ -f "$src/.openbonk-workspace.json" && -f "$src/Assets/ScenesAndroid/MainMenu.unity" ]] || {
        echo "Missing local Unity workspace with prepared Android scenes: $src" >&2; exit 1; }
    mkdir -p "$project"
    cp -a --reflink=auto "$src"/{Assets,Packages,ProjectSettings,.openbonk-workspace.json} "$project/"
fi
# Never redirect the private build into game data or an Android workspace.
[[ -d "$project/Assets" && ! -L "$project/Assets" ]] || exit 1
assets=$project/Assets
# Addressables rebuilds these bundles for Linux. Unity rejects duplicate sources.
if [[ -d "$assets/StreamingAssets/aa/StandaloneLinux64" ]]; then
    mv "$assets/StreamingAssets/aa/StandaloneLinux64" "$root/steam-localization"
    mv "$assets/StreamingAssets/aa/StandaloneLinux64.meta" "$root/steam-localization.meta"
fi
mkdir -p "$assets/OpenDS/Readback"
echo '{"name":"OpenDS.Readback","allowUnsafeCode":true}' > "$assets/OpenDS/Readback/OpenDS.Readback.asmdef"
cp "$here/StudioBuild.cs" "$assets/Editor/"
cp unity/OpenBonk/Assets/Scripts/Assembly-CSharp/{OpenBonkLeaderboard,LeaderboardUiNew,UpgradeButton,BetterSetting,AndroidPerformanceSettings,AndroidControllerBindings,EncounterUi,MicrowaveItemButton,UnlocksFooter,CharacterMenu,MapSelectionUi,MapGenerationController}.cs "$assets/Scripts/Assembly-CSharp/"
rewards=Assets/Scripts/UI/InGame/Rewards
cp "unity/OpenBonk/Assets/Scripts/Assembly-CSharp/$rewards/"{EncounterData,EffectStat}.cs "$assets/Scripts/Assembly-CSharp/$rewards/"
for file in opends/unity/*.cs opends/studio/bridge/*.cs "$here/StudioInput.cs"; do
    [[ -f $file ]] || continue
    dest=$assets/OpenDS
    [[ $file != */OpenDsController.cs ]] || dest=$dest/Readback
    cp "$file" "$dest/"
done
printf '%s\n' '-define:OPENBONK_BETA_NO_PROBES' > "$assets/csc.rsp"
stage=$(mktemp -d "$root/.build.XXXXXXXX")
trap 'rm -rf -- "$stage"' EXIT
cc -O2 -shared -fPIC opends/native/survey.c -lm -o "$stage/libopends.so"
if [[ ${1:-} == --quick ]]; then
    python3 "$here/quick.py" "$root" "$editor"
    mv -f "$stage/libopends.so" "$root/libopends.so"
    exit 0
fi
export OPENDS_PLAYER_OUTPUT="$stage/player"
export LD_LIBRARY_PATH=$base/legacy/usr/lib:${LD_LIBRARY_PATH:-}
"$editor" -batchmode -nographics -quit -projectPath "$project" -buildTarget Linux64 \
    -executeMethod StudioBuild.Build -logFile "$root/build.log" || {
    grep -E 'error CS|Error:|Exception:|Build failed|error :|: error ' "$root/build.log" | tail -20 >&2
    exit 1
}
grep -q "OpenDS Studio Linux build complete" "$root/build.log"
test -x "$stage/player/OpenDS.x86_64"
test -s "$stage/player/OpenDS_Data/Managed/Assembly-CSharp.dll"
# Leave the working player untouched until the Editor reports success.
if [[ -e "$root/player" ]]; then mv "$root/player" "$stage/previous"; fi
if ! mv "$stage/player" "$root/player"; then
    if [[ -d "$stage/previous" ]]; then mv "$stage/previous" "$root/player"; fi
    exit 1
fi
mv -f "$stage/libopends.so" "$root/libopends.so"
echo "$root/player/OpenDS.x86_64"
