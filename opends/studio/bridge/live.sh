#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
umask 077
cd "$(dirname "$0")/../../.."
cache=${XDG_CACHE_HOME:-$HOME/.cache}/opends-panel
base=${OPENDS_BUILD:-${XDG_DATA_HOME:-$HOME/.local/share}/opends-build}
root=${OPENDS_STUDIO_ROOT:-$base/studio-linux}
mkdir -p "$cache"
exec 8>"$cache/live.lock"
flock -w 5 8 || { echo "A live session is already running." >&2; exit 1; }
if [[ ! -x "$root/player/OpenDS.x86_64" || ! -f "$root/player/OpenDS_Data/Managed/Assembly-CSharp.dll" ]] || [[ -n $(find opends/unity opends/studio/bridge opends/studio/linux unity/OpenBonk/Assets/Scripts/Assembly-CSharp/{OpenBonkLeaderboard,LeaderboardUiNew,UpgradeButton,BetterSetting,AndroidPerformanceSettings,AndroidControllerBindings,EncounterUi,MicrowaveItemButton,UnlocksFooter,CharacterMenu,MapSelectionUi,MapGenerationController,Assets/Scripts/UI/InGame/Rewards/{EncounterData,EffectStat}}.cs -name '*.cs' -newer "$root/player/OpenDS_Data/Managed/Assembly-CSharp.dll" -print -quit) ]];then
    bash opends/studio/linux/build.sh --quick || bash opends/studio/linux/build.sh
fi
adb=("${ANDROID_HOME:-$HOME/Android/sdk}/platform-tools/adb" -s emulator-5584)
check(){ [[ $("${adb[@]}" emu avd name |head -1|tr -d '\r') == OpenDS_Panel ]]; }
PYTHONPATH=opends/preview python3 -c 'import panel;panel.CACHE.mkdir(parents=True,exist_ok=True);panel.connect()'
check
restore(){
    trap - EXIT INT TERM
    set +e
    for pid in ${monitor:-} ${player:-} ${watch:-};do kill "$pid" 2>/dev/null;wait "$pid" 2>/dev/null;done
    if check;then
        if [[ -n ${forward:-} ]];then "${adb[@]}" forward --remove tcp:35884;fi
        "${adb[@]}" shell am force-stop dev.opends.preview
        "${adb[@]}" shell wm size 2560x960
    fi
    rm -f "$cache/live.pid"
    rm -f "$cache/request" "$cache/result"
}
trap restore EXIT
trap 'exit 130' TERM INT
export OPENDS_STUDIO_CONTROL="$cache"
rm -f "$cache/request" "$cache/result"
# A hard stop can leave the ADB mapping alive. With the Studio lock held,
# reclaim only this verified panel's exact stale mapping.
if "${adb[@]}" forward --list | grep -qx 'emulator-5584 tcp:35884 localabstract:opends.studio'; then
    "${adb[@]}" forward --remove tcp:35884
fi
echo $$ > "$cache/live.pid"
"${adb[@]}" forward --no-rebind tcp:35884 localabstract:opends.studio
forward=1
# adb restarts discard forwards. Only ever restore ours to the verified AVD.
(
    while sleep 2; do
        if check && ! "${adb[@]}" forward --list | grep -q '^emulator-5584 tcp:35884 localabstract:opends.studio'; then
            "${adb[@]}" forward --no-rebind tcp:35884 localabstract:opends.studio || true
        fi
    done
) 8>&- &
monitor=$!
args=()
textures=$base/game-output/steam/build/workspace/Assets/Texture2D
if [[ -d "$textures" ]];then args+=(--textures "$textures");fi
python3 -u opends/preview/panel.py --live --watch "${args[@]}" >"$cache/live-panel.log" 2>&1 8>&- &
watch=$!
bash opends/studio/linux/run.sh 8>&- &
player=$!
wait -n "$player" "$watch"
