#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}
ndk=${ANDROID_NDK_HOME:-$(ls -1d "$sdk"/ndk/* | sort -V | tail -1)}
bt=${ANDROID_BUILD_TOOLS:-"$sdk/build-tools/36.0.0"}
android=${ANDROID_PLATFORM_JAR:-"$sdk/platforms/android-36/android.jar"}
out=${1:-"$root/native/build/opends-probe.apk"}
mkdir -p "$(dirname "$out")"
out=$(realpath -m "$out")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
bash "$root/stage.sh" "$tmp/Assets"
cd "$tmp"
unzip -q Assets/Plugins/Android/opends.aar classes.jar 'jni/*' 'assets/*'
mv jni lib
cc="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
"$cc" -ffile-prefix-map="$here"=opends/tests/device -shared -fPIC -Wl,-z,max-page-size=16384 -I"$root/native" "$here/probe.c" -Llib/arm64-v8a -lopends -o lib/arm64-v8a/libprobe.so
javac --release 11 -cp "$android:classes.jar" -d . "$here/Probe.java"
"$bt/d8" --min-api 29 --lib "$android" --output . classes.jar dev/opends/smoke/*class
"$bt/aapt2" link --manifest "$here/AndroidManifest.xml" -I "$android" -A assets -o raw.apk
zip -q -0 raw.apk classes.dex lib/arm64-v8a/*
"$bt/zipalign" -f -P 16 4 raw.apk aligned.apk
keytool -genkeypair -keystore test.jks -storepass android -keypass android -alias test -keyalg RSA -validity 30 -dname CN=OpenDS-Test
"$bt/apksigner" sign --ks test.jks --ks-pass pass:android --out "$out" aligned.apk
"$bt/apksigner" verify "$out"
echo "Test APK: $out"
