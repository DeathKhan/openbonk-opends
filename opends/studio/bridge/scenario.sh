#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
umask 077
case ${1:-} in saved|fresh|leaderboard|progressed|levelup|banish|merchant|shrine|shrine-art|greed|chest|random|balance|normal|evil|ghost|crypt|microwave|queue|cameraonly|northeast|westnorthwest|setup-controls|pause-controls|quest-ready|quest-state|stages-unlocked|victory|defeat|bench|crowd|boss) ;; *) echo 'Unknown Studio encounter or benchmark.';exit 2;; esac
cd "${XDG_CACHE_HOME:-$HOME/.cache}/opends-panel"
if ! [[ -f live.pid ]] || ! kill -0 "$(cat live.pid)" 2>/dev/null;then echo 'Start a live session first.';exit 1;fi
exec 7>scenario.lock
flock -n 7 || exit 1
rm -f result
echo "$1" > request.tmp
mv request.tmp request
for i in {1..35};do
    if [[ -s result ]];then cat result;echo;grep -Eq '^(Queued |Turned to |Title preview:|Stage fixture:|Shrine art:|Quest fixture:|Setup controls|Pause controls)' result;exit;fi
    sleep .1
done
rm -f request
echo 'No response from the Linux player.';exit 1
