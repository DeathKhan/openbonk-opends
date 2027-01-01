#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail

sources=$(cd "$(dirname "$0")" && pwd)
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}
ndk=${ANDROID_NDK_HOME:-$(ls -1d "$sdk"/ndk/* | sort -V | tail -n 1)}
abi=${2:-arm64-v8a}
case "$abi" in
    arm64-v8a) triple=aarch64-linux-android ;;
    x86_64) triple=x86_64-linux-android ;;
    *) echo "Unsupported Android ABI $abi" >&2; exit 1 ;;
esac
out=${1:-"$sources/build/$abi"}
compiler="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/${triple}26-clang"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
archive="$sources/../../third_party/etcpak-0.9.15.tar.gz"
echo "fe09e32d8aa75b8163832428c3d6df65a51b2b7e0237292c10c1224ca5728a43  $archive" | sha256sum -c --status
tar -xzf "$archive" -C "$tmp" etcpak-0.9.15/src/etcpak
etc="$tmp/etcpak-0.9.15/src/etcpak"
# The ETC2 decoder runs once at startup. Compile the live map blitter below with the target's native SIMD.
for unit in Decode Tables; do
    "$compiler++" -O2 -fPIC -fvisibility=hidden -ffunction-sections -fdata-sections -fno-rtti -fno-exceptions \
        -U__ARM_NEON -c "$etc/$unit.cpp" -o "$tmp/$unit.o"
done
"$compiler++" -O2 -fPIC -fno-rtti -fno-exceptions -I"$etc" -c "$sources/panel_textures.cpp" -o "$tmp/border.o"
mkdir -p "$out"
"$compiler" -O2 -Wall -Wextra -shared -fPIC -Wl,-z,max-page-size=16384 -Wl,--gc-sections \
    "$sources/opends_blit.c" "$sources/survey.c" "$sources/astc_encode.c" "$tmp/"*.o -Wl,-soname,libopends.so -Wl,--no-undefined -lm -ljnigraphics -o "$out/libopends.so"
echo "Built $out/libopends.so"
