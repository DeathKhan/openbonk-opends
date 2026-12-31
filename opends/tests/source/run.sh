#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/../../.." && pwd)
cd "$root"
L=unity/OpenBonk/Assets/AndroidSplitLauncher
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
python3 tools/generate-launcher-steam-inventory.py --check
javac --release 11 -d "$tmp" "$L"/{LauncherTriggers,LauncherUpdatePolicy,LauncherGameFolder,LauncherSteamInventory,OriginalGameDataValidator,OriginalZipContentCheck,OriginalLocalizationManifest,LauncherSteamCloudPlan,LauncherPreparedSteamImport,LauncherDataBundle,LauncherSteamZipInstaller,SplitFileRecovery,LauncherImportGate}.java \
  opends/tests/source/TriggerCheck.java opends/tests/source/UpdatePolicyCheck.java opends/tests/source/FolderCheck.java tools/tests/{LauncherSteamCloudPlanCheck,LauncherLibraryPathsCheck}.java tools/data-bundle-check/{SteamZipInstallerCheck,PreparedSteamImportCheck,ImportGateCheck,BundleCheck}.java
for test in TriggerCheck UpdatePolicyCheck BundleCheck PreparedSteamImportCheck ImportGateCheck LauncherSteamCloudPlanCheck LauncherLibraryPathsCheck; do
    java -cp "$tmp" "com.megabonk.launcher.$test"
done
python3 - "$tmp" <<'PYFEED'
import json, pathlib, subprocess, sys
feed = json.loads(pathlib.Path("updates/android.json").read_text())
code = feed["version_code"]
status = "NO_RELEASE" if code == 0 else "CURRENT" if code == 1 else "AVAILABLE"
args = [feed["schema"], feed["package"], code, feed.get("tag", ""), feed.get("url", ""),
        feed.get("size", -1), feed.get("sha256", ""), status]
subprocess.run(["java", "-cp", sys.argv[1], "com.megabonk.launcher.UpdatePolicyCheck", *map(str, args)], check=True)
PYFEED
java -cp "$tmp" com.megabonk.launcher.FolderCheck "$@"
