#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}"
NDK="${ANDROID_NDK_HOME:-$(ls -1d "$SDK"/ndk/* 2>/dev/null | sort -V | tail -n 1)}"
CC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"

OUT_DIR="${1:-$SCRIPT_DIR/build/arm64-v8a}"
mkdir -p "$OUT_DIR"

"$CC" -O2 -Wall -Wextra -shared -fPIC -Wl,-z,max-page-size=16384 \
    "$SCRIPT_DIR/opends_blit.c" "$SCRIPT_DIR/survey.c" -Wl,-soname,libopends.so -Wl,--no-undefined -lm -ljnigraphics -o "$OUT_DIR/libopends.so"

echo "Built $OUT_DIR/libopends.so"
