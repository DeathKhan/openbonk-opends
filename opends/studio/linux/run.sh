#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Isolated virtual desktop for the native Unity player. Never open a real display.
set -euo pipefail
umask 077
base=${OPENDS_BUILD:-${XDG_DATA_HOME:-$HOME/.local/share}/opends-build}
root=${OPENDS_STUDIO_ROOT:-$base/studio-linux}
cache=${XDG_CACHE_HOME:-$HOME/.cache}/opends-studio
profile=${OPENDS_PROFILE:-default}
[[ "$profile" =~ ^[A-Za-z0-9_-]+$ ]] || { echo "Invalid Studio profile" >&2; exit 1; }
mkdir -p "$cache" "$root/profile/$profile"
exec 9>"$cache/linux-player.lock"
flock -n 9 || { echo "Linux player already running." >&2; exit 1; }
player=$root/player/OpenDS.x86_64
[[ -x "$player" ]] || { echo "Build the Linux player with build.sh first." >&2; exit 1; }
xvfb=$(command -v Xvfb || echo "$root/deps/usr/bin/Xvfb")
[[ -x "$xvfb" ]] || { echo "Install xorg-server-xvfb first." >&2; exit 1; }
export DISPLAY=${OPENDS_DISPLAY:-:95} XAUTHORITY="$cache/linux.Xauthority"
[[ "$DISPLAY" =~ ^:[1-9][0-9]*$ && ! -e /tmp/.X11-unix/X${DISPLAY#:} ]] || {
    echo "Select an unused virtual display." >&2; exit 1; }
record=$cache/linux-window.json
rm -f "$record" "$XAUTHORITY"
touch "$XAUTHORITY"
xauth add "$DISPLAY" . "$(mcookie)"
"$xvfb" "$DISPLAY" -screen 0 1920x1080x24 -nolisten tcp -auth "$XAUTHORITY" -noreset >"$cache/xvfb.log" 2>&1 &
server=$!
cleanup(){
    rm -f "$record"
    # Unity releases its GL context during shutdown. Keep X alive until it exits.
    if [[ -n ${pid:-} ]] && kill -0 "$pid" 2>/dev/null; then
        kill "$pid" 2>/dev/null || true
        for i in {1..50}; do
            kill -0 "$pid" 2>/dev/null || break
            sleep .05
        done
        kill -KILL "$pid" 2>/dev/null || true
        wait "$pid" 2>/dev/null || true
    fi
    kill "$server" 2>/dev/null || true
    wait "$server" 2>/dev/null || true
    rm -f "$XAUTHORITY"
}
trap cleanup EXIT
trap 'exit 130' INT TERM
for i in {1..100}; do
    kill -0 "$server" || { cat "$cache/xvfb.log"; exit 1; }
    if xset q >/dev/null 2>&1; then break; fi
    sleep .05
done
# Recent Xvfb advertises a 1280x1024 output even on a 1920x1080 framebuffer.
if ! xrandr | grep -q ' connected 1920x1080'; then
    xrandr --newmode "Studio1080" 148.5 1920 2008 2052 2200 1080 1084 1089 1125 +hsync +vsync
    xrandr --addmode screen Studio1080
    xrandr --output screen --mode Studio1080
fi
# StudioInput silences the isolated game unless OPENDS_STUDIO_AUDIO=1.
export HOME="$root/profile/$profile"
export XDG_CONFIG_HOME=$HOME/.config XDG_DATA_HOME=$HOME/.local/share XDG_CACHE_HOME=$HOME/.cache
export LD_LIBRARY_PATH="$root:$base/legacy/usr/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
# Use EGL so 3D rendering does not depend on access to the host X session.
gpu=${OPENDS_LINUX_GPU:-auto}
prefix=()
if [[ "$gpu" != software ]]; then
    vgl=$(command -v vglrun || echo "$root/deps/usr/bin/vglrun")
    if [[ -x "$vgl" ]]; then
        if [[ "$vgl" == "$root/deps/"* ]]; then
            export LD_LIBRARY_PATH="$root/deps/usr/lib/virtualgl:$LD_LIBRARY_PATH"
        fi
        if "$vgl" -d egl -c proxy glxinfo -B > "$cache/linux-gl.log" 2>&1; then
            prefix=("$vgl" -d egl -c proxy)
        fi
    fi
    if [[ ${#prefix[@]} == 0 && "$gpu" != auto ]]; then
        echo "VirtualGL EGL unavailable. Check $cache/linux-gl.log." >&2
        exit 1
    fi
fi
"${prefix[@]}" "$player" -force-glcore -screen-fullscreen 0 -screen-width 1920 -screen-height 1080 -logFile "$root/player.log" "$@" &
pid=$!
for i in {1..300}; do
    kill -0 "$pid" || { tail -20 "$root/player.log"; exit 1; }
    win=$(xdotool search --all --onlyvisible --pid "$pid" --name '^OpenDS Studio Player$' 2>/dev/null | head -1 || true)
    if [[ -n "$win" ]]; then
        xdotool windowmove "$win" 0 0 windowfocus "$win"
        python3 - "$record" "$pid" "$win" <<'PY'
import json, os, sys
path,pid,win=sys.argv[1:]
with open(path+'.tmp','w') as file:
    json.dump(dict(display=os.environ['DISPLAY'],pid=int(pid),window=int(win),
                   xauthority=os.environ['XAUTHORITY']),file)
os.replace(path+'.tmp',path)
PY
        break
    fi
    sleep .10
done
[[ -f "$record" ]] || { echo "No Unity window detected." >&2; exit 1; }
while kill -0 "$pid" 2>/dev/null; do
    # Unity changes fullscreen mode during boot. With no window manager the X
    # server can otherwise leave keyboard focus on the root of this private X.
    if [[ $(xdotool getwindowfocus -f 2>/dev/null || true) != "$win" ]]; then
        xdotool windowfocus "$win" 2>/dev/null || true
    fi
    sleep 1
done
wait "$pid"
