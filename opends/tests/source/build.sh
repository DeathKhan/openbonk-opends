#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
launcher="$here/../../../unity/OpenBonk/Assets/AndroidSplitLauncher"
sdk=${ANDROID_HOME:-$HOME/Android/sdk}
bt="$sdk/build-tools/36.0.0"
jar="$sdk/platforms/android-36/android.jar"
out=$(realpath -m "${1:-$here/../../native/build/source-check.apk}")
mkdir -p "$(dirname "$out")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
javac --release 11 -cp "$jar" -d . "$launcher"/Launcher{DroidDeck,SteamInventory,GameFolder}.java "$here/SourceProbe.java"
"$bt/d8" --min-api 29 --lib "$jar" --output . com/megabonk/launcher/*.class
"$bt/aapt2" link --manifest "$here/AndroidManifest.xml" -I "$jar" -o raw.apk
zip -q -0 raw.apk classes.dex
"$bt/zipalign" -f 4 raw.apk aligned.apk
keytool -genkeypair -keystore test.jks -storepass android -keypass android -alias test -keyalg RSA -validity 30 -dname CN=OpenDS-Source-Test
"$bt/apksigner" sign --ks test.jks --ks-pass pass:android --out "$out" aligned.apk
"$bt/apksigner" verify "$out"
