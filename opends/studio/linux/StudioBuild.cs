// SPDX-License-Identifier: GPL-3.0-or-later
using System;
using System.IO;
using System.Linq;
using UnityEditor;
using UnityEditor.Build.Reporting;
using UnityEngine;

public static class StudioBuild
{
    public static void Build()
    {
        if (EditorUserBuildSettings.activeBuildTarget != BuildTarget.StandaloneLinux64)
            throw new InvalidOperationException("Select the Linux64 build target.");
        string root = Environment.GetEnvironmentVariable("OPENDS_STUDIO_ROOT");
        if (string.IsNullOrEmpty(root) || !File.Exists(Path.Combine(root, "workspace", ".openbonk-workspace.json")))
            throw new InvalidOperationException("Use the Studio build script.");
        PlayerSettings.productName = "OpenDS Studio Player";
        PlayerSettings.companyName = "OpenDS";
        PlayerSettings.fullScreenMode = FullScreenMode.Windowed;
        PlayerSettings.runInBackground = true;
        PlayerSettings.defaultScreenWidth = 1920;
        PlayerSettings.defaultScreenHeight = 1080;
        PlayerSettings.SetScriptingBackend(UnityEditor.Build.NamedBuildTarget.Standalone, ScriptingImplementation.Mono2x);
        var scenes = EditorBuildSettings.scenes.Where(s => s.enabled)
            .Select(s => s.path.Replace("Assets/Scenes/", "Assets/ScenesAndroid/")).ToArray();
        if (scenes.Length == 0 || scenes.Any(s => !File.Exists(s)))
            throw new InvalidOperationException("Prepare the game scenes with the Android runtime export first.");
        var result = BuildPipeline.BuildPlayer(new BuildPlayerOptions {
            target = BuildTarget.StandaloneLinux64, scenes = scenes,
            locationPathName = Path.Combine(Environment.GetEnvironmentVariable("OPENDS_PLAYER_OUTPUT"), "OpenDS.x86_64"),
            extraScriptingDefines = new[] { "OPENDS_STUDIO" },
            options = BuildOptions.None
        });
        if (result.summary.result != BuildResult.Succeeded)
            throw new Exception("Linux build failed: " + result.summary.result);
        Debug.Log("OpenDS Studio Linux build complete");
    }
}
