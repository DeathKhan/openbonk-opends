#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
root=$(cd "$(dirname "$0")" && pwd)
assets=${1:-"$root/../unity/OpenBonk/Assets"}
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/sdk}}
android=${ANDROID_PLATFORM_JAR:-"$sdk/platforms/android-36/android.jar"}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
bash "$root/native/build.sh" "$tmp/aar/jni/arm64-v8a"
javac --release 8 -cp "$android" -d "$tmp/classes" "$root"/android/*.java "$root"/interop/*.java
jar cf "$tmp/aar/classes.jar" -C "$tmp/classes" .
cat >"$tmp/aar/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.opends">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <queries><provider android:authorities="com.droiddeck.launcher.documents"/><intent><action android:name="org.dualkit.action.PANEL_V1"/></intent></queries>
</manifest>
XML
echo '-keep class dev.opends.OpenDsHost { public *; }
-keep class dev.opends.OpenDsNative { *; }
-keepclassmembers class com.megabonk.launcher.OpenBonkGameActivity { public dev.opends.OpenDsHost openDs; }' >"$tmp/aar/proguard.txt"
mkdir -p "$tmp/aar/res" "$assets/Plugins/Android" "$assets/OpenDS/Readback"
mkdir -p "$tmp/aar/assets/opends"
cp "$root"/../docs/fonts/{alagard.ttf,ALAGARD.txt,jersey-10.ttf,OFL.txt} "$tmp/aar/assets/opends/"
python3 "$root/release/notices.py" "$tmp/aar/assets"
cp "$root/interop/LICENSE-Apache-2.0" "$tmp/aar/"
(cd "$tmp/aar" && zip -qr "$tmp/opends.aar" .)
cp "$tmp/opends.aar" "$assets/Plugins/Android/"
cp "$root/unity/OpenDsController.cs" "$assets/OpenDS/Readback/"
echo '{"name":"OpenDS.Readback","allowUnsafeCode":true}' >"$assets/OpenDS/Readback/OpenDS.Readback.asmdef"
for source in "$root"/unity/OpenDs*.cs; do
    [[ "$source" == */OpenDsController.cs ]] || cp "$source" "$assets/OpenDS/"
done
