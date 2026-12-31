#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Local x86-64 player only. Build in a private clone, never in the source export.
set -euo pipefail
umask 077
cd "$(dirname "$0")/../../.."
base=${OPENDS_BUILD_HOME:-"$HOME/.local/share/opends-build"}
studio="$base/studio-android"
player="$base/unity/Editor/Data/PlaybackEngines/AndroidPlayer"
prepared="$base/game-output/steam/build"
original=${OPENDS_GRADLE_SEED:-"$base/game-output/combat-player/gradle"}
gradle="$studio/gradle"
main="$gradle/unityLibrary/src/main"
libs="$main/jniLibs/x86_64"
workspace="$studio/workspace"
package=dev.opends.megabonk.studio
mkdir -p "$studio"
exec 9>"$studio/build.lock"
flock -n 9 || { echo 'Android Studio build already running' >&2; exit 1; }
[[ -f "$original/unityLibrary/src/main/java/com/megabonk/launcher/SplitExpectedData.java" && -f "$prepared/workspace/.openbonk-workspace.json" ]] ||
    { echo 'Prepare the private OpenDS Gradle launcher and Unity workspace first.' >&2; exit 1; }
[[ ! -L "$studio" && ! -L "$gradle" && ! -L "$workspace" && "$(realpath -m "$original")" != "$(realpath -m "$gradle")" ]] || exit 1
export ANDROID_HOME=${ANDROID_HOME:-"$HOME/Android/sdk"}
export ANDROID_NDK_HOME="$player/NDK"
export LD_LIBRARY_PATH="$base/legacy/usr/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
compile() {
    (cd "$gradle"
     export JAVA_HOME="$player/OpenJDK"
     export PATH="$JAVA_HOME/bin:$PATH"
     "$JAVA_HOME/bin/java" -classpath "$player/Tools/gradle/lib/gradle-launcher-7.6.jar" \
        org.gradle.launcher.GradleMain --no-daemon --offline --max-workers=6 "$@")
}
# Only promote a working build after all checks pass.
trap 'echo "Android build failed. Logs in $studio" >&2' ERR
digest() { find "$@" -type f ! -name '*.meta' ! -name '*.pyc' -print0 | sort -z | xargs -0 sha256sum | sha256sum | cut -d" " -f1; }
seed=$(digest "$original/launcher/build.gradle" "$original/unityLibrary/build.gradle" "$original/unityLibrary/src/main/java/com/megabonk/launcher/SplitExpectedData.java" "$prepared/workspace/ProjectSettings/ProjectVersion.txt")
if [[ ! -f "$studio/seed" || $(<"$studio/seed") != "$seed" ]]; then
    mkdir -p "$gradle" "$workspace"
    rsync -a --include='**/IL2CPP/build/***' --exclude='build/' --exclude=.gradle/ --exclude=.cxx/ --exclude=symbols/ --exclude=jniLibs/ --exclude=jniStaticLibs/ "$original/" "$gradle/"
    rsync -a --exclude=/Temp/ --exclude=/Logs/ --exclude=/obj/ "$prepared/workspace/" "$workspace/"
    sed -i 's/arm64-v8a/x86_64/g;s/arm64/x64/g' "$gradle"/{unityLibrary,launcher}/build.gradle
    sed -i -E 's/^( +applicationId )"[^"]+"/\1"dev.opends.megabonk.studio"/' "$gradle/launcher/build.gradle"
    sed -i "s|^unityProjectPath=.*|unityProjectPath=$workspace|" "$gradle/gradle.properties"
    sed -i 's/AndroidArchitecture.ARM64, "OpenBonk-gradle-project"/AndroidArchitecture.X86_64, "OpenBonk-gradle-project"/' "$workspace/Assets/Editor/NativeAndroidBuild.cs"
    grep -q 'AndroidArchitecture.X86_64, "OpenBonk-gradle-project"' "$workspace/Assets/Editor/NativeAndroidBuild.cs"
    mkdir -p "$libs" "$main/jniStaticLibs/x86_64"
    cp "$player"/Variations/il2cpp/Release/Libs/x86_64/{libunity,libmain}.so "$libs/"
    cp "$player/Variations/il2cpp/Release/StaticLibs/x86_64/baselib.a" "$main/jniStaticLibs/x86_64/"
    rm -f "$studio"/{managed,native,java,build}.stamp
    echo "$seed" >"$studio/seed"
fi
tmp=$(mktemp -d "$studio/.stage.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
rewards=Scripts/Assembly-CSharp/Assets/Scripts/UI/InGame/Rewards
managed=$(digest opends/unity unity/OpenBonk/Assets/Scripts/Assembly-CSharp/{OpenBonkLeaderboard,LeaderboardUiNew,UpgradeButton,BetterSetting,AndroidPerformanceSettings,AndroidControllerBindings,EncounterUi,MicrowaveItemButton}.cs "unity/OpenBonk/Assets/$rewards"/{EncounterData,EffectStat}.cs unity/OpenBonk/Assets/AndroidSplitLauncher unity/il2cpp-patches tools/refresh-preserved-runtime.py)
native=$(digest opends/native/{opends_blit.c,survey.c,opends.h} native/lua/{build.sh,megabonk_lua.c,lua-5.4.9.tar.gz} tools/build-android-texture-library.py)
java=$(digest opends/panel_art.py opends/android opends/interop opends/stage.sh docs/fonts)
build="$managed $native $java $seed"
if [[ -f "$studio/player.apk" && -f "$studio/build.stamp" && $(<"$studio/build.stamp") == "$build" && ${1:-} != --rebuild ]]; then
    echo 'Using checked OpenDS x86-64 build.'
    exit 0
fi
if [[ ! -f "$studio/native.stamp" || $(<"$studio/native.stamp") != "$native" ]]; then
    echo 'Compiling x86-64 Lua, texture and map libraries'
    cp native/lua/{lua-5.4.9.tar.gz,megabonk_lua.c} "$tmp/"
    sed -e 's/aarch64-linux-/x86_64-linux-/g' -e '/^"\$compiler" -O2 -I/d' native/lua/build.sh > "$tmp/lua.sh"
    OPENBONK_LUA_OUTPUT="$tmp/out" bash "$tmp/lua.sh" > "$studio/lua.log" 2>&1
    cp "$tmp/out/libmegabonk_lua.so" "$libs/"
    # Keep source-pin verification. The x86 ETC encoder also calls Dither.
    sed "s/ROOT = Path(__file__).resolve().parent.parent/ROOT = Path.cwd()/;s/aarch64-linux-/x86_64-linux-/;s/!= 183/!= 62/;s/ARM64/x86_64/g;s/str(source \/ 'ProcessRGB.cpp')/str(source \/ 'Dither.cpp'), str(source \/ 'ProcessRGB.cpp')/" tools/build-android-texture-library.py > "$tmp/texture.py"
    python3 "$tmp/texture.py" --ndk "$player/NDK" --output "$tmp/libopenbonk_texture.so" > "$studio/texture.log" 2>&1
    cp "$tmp/libopenbonk_texture.so" "$libs/"
    # Keep the production scalar tail for every pixel on non-NEON hosts.
    sed '/#include <arm_neon.h>/d;/const uint32x4_t alpha_mask/d;/for (; x + 4 <= width;/,/^        }/d' opends/native/opends_blit.c > "$tmp/blit.c"
    "$player/NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/x86_64-linux-android26-clang" -O2 -Wall -Wextra -shared -fPIC -Wl,-z,max-page-size=16384 "$tmp/blit.c" opends/native/survey.c -Wl,-soname,libopends.so -Wl,--no-undefined -lm -ljnigraphics -o "$libs/libopends.so"
    echo "$native" >"$studio/native.stamp"
fi
if [[ ! -f "$studio/managed.stamp" || $(<"$studio/managed.stamp") != "$managed" || ${1:-} == --rebuild ]]; then
    echo 'Exporting Unity player and compiling x86-64 IL2CPP'
    cp unity/OpenBonk/Assets/Scripts/Assembly-CSharp/{OpenBonkLeaderboard,LeaderboardUiNew,UpgradeButton,BetterSetting,AndroidPerformanceSettings,AndroidControllerBindings,EncounterUi,MicrowaveItemButton}.cs "$workspace/Assets/Scripts/Assembly-CSharp/"
    cp "unity/OpenBonk/Assets/$rewards"/{EncounterData,EffectStat}.cs "$workspace/Assets/$rewards/"
    for file in opends/unity/*.cs; do
        dest="$workspace/Assets/OpenDS"
        if [[ "$(basename "$file")" == OpenDsController.cs ]]; then dest="$dest/Readback"; fi
        cp "$file" "$dest/"
    done
    "$base/.venv/bin/python" tools/build-unity-runtime.py --project "$workspace" --unity "$base/unity/Editor/Unity" --plugins "$prepared/managed-plugins" --application-id "$package" --include-rewired --build-root "$tmp/export" --gradle-project > "$studio/unity.log" 2>&1 || {
        cp "$tmp/export/runtime-build.log" "$studio/runtime-build.log" 2>/dev/null || true
        tail -8 "$studio/unity.log" >&2; exit 1; }
    cp "$tmp/export/runtime-build.log" "$studio/runtime-build.log"
    python3 tools/refresh-preserved-runtime.py "$tmp/export/android/OpenBonk-gradle-project" "$gradle" unity/OpenBonk/Assets > "$studio/refresh.log" 2>&1
    cp "$base/unity/Editor/Data/Tools/usymtool" "$main/Il2CppOutputProject/"
    compile :unityLibrary:BuildIl2CppTask > "$studio/compile.log" 2>&1
    echo "$managed" >"$studio/managed.stamp"
fi
echo 'Packaging the Android player'
PYTHONPATH=opends python3 - "$prepared/workspace/Assets/Texture2D" "$main/assets/opends/game" <<'PYART'
import sys
from pathlib import Path
from panel_art import stage
stage(Path(sys.argv[1]),Path(sys.argv[2]))
PYART
bash opends/stage.sh "$tmp/Assets" >"$studio/panel.log" 2>&1
cp "$tmp/Assets/Plugins/Android/opends.aar" "$gradle/unityLibrary/libs/"
# The shared library is supplied by jniLibs above.
zip -dq "$gradle/unityLibrary/libs/opends.aar" 'jni/*'
compile :launcher:assembleRelease >"$studio/assemble.log" 2>&1
apk="$gradle/launcher/build/outputs/apk/release/launcher-release.apk"
python3 - "$apk" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    libs = {name for name in z.namelist() if name.startswith("lib/")}
    if any(not name.startswith("lib/x86_64/") for name in libs): raise SystemExit("Mixed ABI build")
    for lib in ("unity","main","il2cpp","opends","megabonk_lua","openbonk_texture","game"):
        if z.read(f"lib/x86_64/lib{lib}.so")[:20][18:] != b"\x3e\x00": raise SystemExit(f"Wrong architecture: {lib}")
    meta=z.read("assets/bin/Data/Managed/Metadata/global-metadata.dat")
    if b'OpenDsRun' not in meta: raise SystemExit("Missing OpenDS managed source")
    for path in z.namelist():
        if not path.endswith((".so",".dex","global-metadata.dat")): continue
        data=z.read(path)
        for marker in (b"PrivateFlowProbe", b"StudioHost", b"ReferenceReplay", b"PanelPreview", b"Ldev/thor/", b"libthor.so"):
            if marker in data: raise SystemExit(f"Unexpected {marker!r} in {path}")
PY
cp "$apk" "$tmp/player.apk"
mv "$tmp/player.apk" "$studio/player.apk"
echo "$build" >"$studio/build.stamp"
echo "Built $studio/player.apk"
