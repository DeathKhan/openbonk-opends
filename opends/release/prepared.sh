#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Package a compiled ARM64 Unity export in an isolated Gradle project.
# No signing, upload, game import or device access.
set -euo pipefail
umask 077
cd "$(dirname "$0")/../.."
src=$(realpath -e "${1:?compiled ARM64 Gradle project required}")
out=$(realpath -m "${2:?new output directory required}")
code=${3:?version code required}
version=${4:?version name required}
render_profile=${5:-}
if (( $# > 5 )) || [[ -n $render_profile && $render_profile != --duo-rendering ]]; then
    echo 'Usage: prepared.sh COMPILED_GRADLE NEW_DIRECTORY VERSION_CODE VERSION_NAME [--duo-rendering]' >&2
    exit 2
fi
[[ $code =~ ^[1-9][0-9]{0,9}$ && $code -le 2100000000 && $version =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[a-zA-Z0-9.]+)?$ ]] || exit 2
[[ "$out/" != "$src/"* && ! -e $out ]] || { echo 'Use a new directory outside the source project.' >&2; exit 2; }
main=unityLibrary/src/main
test -s "$src/$main/jniLibs/arm64-v8a/libil2cpp.so"
python3 opends/release/check_menu_runtime.py "$src/$main/assets/bin/Data/Managed/Metadata/global-metadata.dat"
test -s "$src/$main/java/com/megabonk/launcher/SplitExpectedData.java"
android=${OPENDS_UNITY_ANDROID:-$HOME/.local/share/opends-build/unity/Editor/Data/PlaybackEngines/AndroidPlayer}
build_tools=${OPENDS_BUILD_TOOLS:-${ANDROID_HOME:-$HOME/Android/sdk}/build-tools/36.0.0}
export JAVA_HOME="${OPENDS_GRADLE_JDK:-$HOME/Android/jdk-17}"
[[ -x "$JAVA_HOME/bin/java" ]] || { echo 'Set OPENDS_GRADLE_JDK to a JDK 17 installation.' >&2; exit 2; }
export PATH="$JAVA_HOME/bin:$PATH"
project="$out/gradle"
mkdir -p "$project"
rsync -a --exclude='build/' --exclude=.gradle/ --exclude=.cxx/ --exclude=symbols/ \
    --exclude="/$main/Il2CppOutputProject/" --exclude="/$main/jniStaticLibs/" \
    --exclude="/$main/assets/openbonk-diagnostic/" --exclude="/$main/assets/opends/game/" \
    --exclude="/$main/java/com/openbonk/dataprep/" --exclude='LauncherDiagnosticGenerator.java' \
    --exclude='libopenbonk_texture.so' "$src/" "$project/"
# The prepared importer uses the Storage Access Framework and app storage.
sed -i '\|<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />|d' "$project/$main/AndroidManifest.xml"
for path in unity/OpenBonk/Assets/AndroidSplitLauncher/*.java; do
    [[ $path == */SplitExpectedData.java ]] || cp "$path" "$project/$main/java/com/megabonk/launcher/"
done
bash opends/stage.sh "$out/Assets"
cp "$out/Assets/Plugins/Android/opends.aar" "$project/unityLibrary/libs/"
python3 - "$project/launcher/build.gradle" "$code" "$version" "$project/$main/assets/bin/Data/boot.config" "$render_profile" <<'PY'
from pathlib import Path
import re
import sys
path = Path(sys.argv[1])
s = path.read_text()
for key, value in (("applicationId", '"dev.opends.megabonk"'), ("namespace", '"dev.opends.megabonk"'),
                   ("versionName", '"'+sys.argv[3]+'"'), ("versionCode", sys.argv[2])):
    s, n = re.subn(r'^(\s*'+key+r')\s+\S+\s*$', lambda m:m[1]+" "+value, s, flags=re.M)
    if n!=1:
        raise ValueError("Unexpected Gradle configuration for "+key)
s = re.sub(r"(?m)^[ \t]*signingConfig signingConfigs.debug[ \t]*$", "", s)
if "signingConfig " in s:
    raise ValueError("Unexpected Gradle signing configuration")
path.write_text(s)

boot = Path(sys.argv[4])
if sys.argv[5] == '--duo-rendering':
    cfg = boot.read_text()
    cfg = re.sub(r"(?m)^gfx-disable-mt-rendering=1$", "gfx-disable-mt-rendering=0", cfg)
    for k, v in (
        ("job-worker-count", "3"),
        ("background-job-worker-count", "2"),
        ("gc-max-time-slice", "3"),
        ("memorysetup-bucket-allocator-granularity", "16"),
        ("memorysetup-bucket-allocator-bucket-count", "8"),
        ("memorysetup-bucket-allocator-block-size", "4194304"),
        ("memorysetup-bucket-allocator-block-count", "2"),
        ("memorysetup-main-allocator-block-size", "4194304"),
        ("memorysetup-thread-allocator-block-size", "4194304"),
        ("memorysetup-gfx-main-allocator-block-size", "4194304"),
        ("memorysetup-gfx-thread-allocator-block-size", "4194304"),
        ("memorysetup-cache-allocator-block-size", "4194304"),
        ("memorysetup-typetree-allocator-block-size", "2097152"),
        ("memorysetup-temp-allocator-size-main", "4194304"),
        ("memorysetup-temp-allocator-size-gfx", "2097152"),
        ("memorysetup-temp-allocator-size-background-worker", "131072"),
        ("memorysetup-temp-allocator-size-job-worker", "131072"),
        ("memorysetup-temp-allocator-size-preload-manager", "524288"),
        ("memorysetup-temp-allocator-size-nav-mesh-worker", "65536"),
    ):
        if not re.search(rf"(?m)^{re.escape(k)}=", cfg):
            if cfg and not cfg.endswith("\n"):
                cfg += "\n"
            cfg += f"{k}={v}\n"
    boot.write_text(cfg)
PY
if [[ $render_profile == --duo-rendering ]]; then
    python3 opends/release/duo_audio.py "$project/$main/assets/bin/Data/globalgamemanagers"
fi
shader_bundle="${OPENDS_SHADER_BUNDLE:-$HOME/.local/share/opends-build/shader-pack/opends-shaders.bundle}"
if [[ -f "$shader_bundle" ]]; then
    uv run --with UnityPy python3 tools/build-direct-pack.py \
        --shader-bundle "$shader_bundle" \
        --data-dir "$project/$main/assets/bin/Data" \
        --out-dir "$project/$main/assets/opends-direct" \
        --strip-apk-files
fi
(
    cd "$project"
    java -classpath "$android/Tools/gradle/lib/gradle-launcher-7.6.jar" org.gradle.launcher.GradleMain \
        --offline --no-daemon :launcher:assembleRelease -x :unityLibrary:BuildIl2CppTask
)
apk="$out/OpenBonk-OpenDS-unsigned.apk"
python3 opends/release/clean_paths.py "$project/launcher/build/outputs/apk/release/launcher-release-unsigned.apk" "$out/clean-raw.apk"
"$build_tools/zipalign" -P 16 4 "$out/clean-raw.apk" "$apk"
python3 opends/release/check.py --unsigned "$apk"
if [[ $render_profile == --duo-rendering ]]; then
    python3 opends/release/check_duo_profile.py "$apk"
fi
echo "Unsigned prepared-data test build at $apk"
