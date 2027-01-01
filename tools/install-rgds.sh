#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# One-command USB/ADB installer for OpenBonk OpenDS on Anbernic RG DS
# (works on stock Android 14 and GammaOS; uses ASTC 4x4 on-device conversion).
#
# Usage:
#   ./tools/install-rgds.sh [path/to/OpenBonk-OpenDS.apk] [path/to/Megabonk_Data]
set -euo pipefail

APK="${1:-}"
STEAM_DATA="${2:-}"
LATEST_URL="https://github.com/DeathKhan/openbonk-opends/releases/latest/download/OpenBonk-OpenDS.apk"

command -v adb >/dev/null || { echo "Error: adb not found in PATH." >&2; exit 1; }

echo "Checking for connected RG DS over ADB..."
adb wait-for-device
MODEL="$(adb shell getprop ro.product.model | tr -d '\r')"
ABI="$(adb shell getprop ro.product.cpu.abi | tr -d '\r')"
MEM_KB="$(adb shell awk '/MemTotal/ {print $2}' /proc/meminfo | tr -d '\r')"
echo "Connected: $MODEL ($ABI, $((MEM_KB / 1024)) MB RAM)"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

if [[ -z "$APK" ]]; then
    APK="$TMP_DIR/OpenBonk-OpenDS.apk"
    echo "Downloading latest OpenBonk OpenDS APK..."
    curl -fL "$LATEST_URL" -o "$APK"
fi

echo "Installing $(basename "$APK")..."
adb install -r "$APK"

if [[ -n "$STEAM_DATA" ]]; then
    if [[ -d "$STEAM_DATA" ]]; then
        ZIP_OUT="$TMP_DIR/Megabonk_Data.zip"
        echo "Zipping $STEAM_DATA..."
        (cd "$(dirname "$STEAM_DATA")" && zip -0 -r "$ZIP_OUT" "$(basename "$STEAM_DATA")" >/dev/null)
        echo "Pushing Megabonk_Data.zip to /sdcard/Download/..."
        adb push "$ZIP_OUT" /sdcard/Download/Megabonk_Data.zip
    elif [[ -f "$STEAM_DATA" ]]; then
        echo "Pushing $(basename "$STEAM_DATA") to /sdcard/Download/..."
        adb push "$STEAM_DATA" "/sdcard/Download/$(basename "$STEAM_DATA")"
    else
        echo "Error: Steam data path not found: $STEAM_DATA" >&2
        exit 1
    fi
fi

echo ""
echo "Done! Launch OpenBonk OpenDS on your RG DS:"
echo "  - If using DroidDeck: open the Game tab -> Install from DroidDeck."
echo "  - If you pushed Megabonk_Data.zip: open the Game tab -> Megabonk game files ZIP -> Downloads/Megabonk_Data.zip."
echo "  - OpenDS auto-detects the RG DS lower screen, compresses textures to ASTC 4x4 (~4x less RAM), and defaults to Eco 60."
