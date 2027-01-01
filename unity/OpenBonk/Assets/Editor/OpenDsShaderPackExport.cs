// SPDX-License-Identifier: GPL-3.0-or-later
using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using UnityEditor;
using UnityEngine;
using UnityEngine.Rendering;

public static class OpenDsShaderPackExport
{
    private static readonly string[] BuiltinShaderNames = new[]
    {
        "Standard",
        "Unlit/Texture",
        "Unlit/Transparent",
        "Skybox/Cubemap",
        "Skybox/Procedural",
        "Particles/Standard Unlit",
        "Legacy Shaders/Particles/Alpha Blended",
        "Legacy Shaders/Particles/Alpha Blended Premultiply",
        "Legacy Shaders/Transparent/VertexLit",
        "Hidden/Nature/Tree Creator Albedo Rendertex",
        "Hidden/Nature/Tree Creator Normal Rendertex",
        "Hidden/Nature/Tree Soft Occlusion Bark Rendertex",
        "Hidden/Nature/Tree Soft Occlusion Leaves Rendertex",
        "Hidden/TerrainEngine/BillboardTree",
        "Hidden/TerrainEngine/CameraFacingBillboardTree",
        "Hidden/TerrainEngine/CrossBlendNeighbors",
        "Hidden/TerrainEngine/Details/BillboardWavingDoublePass",
        "Hidden/TerrainEngine/Details/Vertexlit",
        "Hidden/TerrainEngine/Details/WavingDoublePass",
        "Hidden/TerrainEngine/GenerateNormalmap",
        "Hidden/TerrainEngine/HeightBlitCopy",
        "Hidden/TerrainEngine/PaintHeight",
        "Hidden/TerrainEngine/Splatmap/Standard-BaseGen",
        "Hidden/TerrainEngine/TerrainLayerUtils",
    };

    public static void BuildAndroidShaderPack()
    {
        string outDir = Environment.GetEnvironmentVariable("OPENDS_SHADER_PACK_OUT");
        if (string.IsNullOrEmpty(outDir))
            outDir = Path.Combine(Path.GetTempPath(), "opends-shader-pack");
        Directory.CreateDirectory(outDir);

        // Ensure Android Vulkan graphics API is active
        PlayerSettings.SetUseDefaultGraphicsAPIs(BuildTarget.Android, false);
        PlayerSettings.SetGraphicsAPIs(BuildTarget.Android, new[] { GraphicsDeviceType.Vulkan, GraphicsDeviceType.OpenGLES3 });

        var assetPaths = new List<string>();
        var seenShaderNames = new HashSet<string>();

        // 1. Package shaders & compute shaders (PostProcessing, ProBuilder) FIRST so they take precedence over any dummy stubs
        string[] pkgRoots = new[] { "Packages/com.unity.postprocessing", "Packages/com.unity.probuilder" };
        foreach (string root in pkgRoots)
        {
            if (!AssetDatabase.IsValidFolder(root))
                continue;
            foreach (string guid in AssetDatabase.FindAssets("t:Shader t:ComputeShader", new[] { root }))
            {
                string path = AssetDatabase.GUIDToAssetPath(guid);
                var sh = AssetDatabase.LoadAssetAtPath<Shader>(path);
                if (sh != null)
                {
                    if (seenShaderNames.Add(sh.name))
                        assetPaths.Add(path);
                }
                else
                {
                    var cs = AssetDatabase.LoadAssetAtPath<ComputeShader>(path);
                    if (cs != null)
                        assetPaths.Add(path);
                }
            }
        }

        // 2. Clean-room GPLv3 custom shaders in Assets/Shader and Assets/Resources/shaders
        foreach (string root in new[] { "Assets/Shader", "Assets/Resources/shaders" })
        {
            if (!AssetDatabase.IsValidFolder(root))
                continue;
            foreach (string guid in AssetDatabase.FindAssets("t:Shader", new[] { root }))
            {
                string path = AssetDatabase.GUIDToAssetPath(guid);
                string text = File.ReadAllText(path);
                // Skip dummy stubs that are already covered by Unity packages
                if (text.Contains("DummyShaderTextExporter") && !path.Contains("Physically Based"))
                    continue;
                var sh = AssetDatabase.LoadAssetAtPath<Shader>(path);
                if (sh != null && seenShaderNames.Add(sh.name))
                    assetPaths.Add(path);
            }
        }

        // 3. Built-in Unity shaders via temporary materials so BuildAssetBundles includes their compiled Vulkan blobs
        string tempDir = "Assets/_OpenDsShaderPackTmp";
        if (AssetDatabase.IsValidFolder(tempDir))
            AssetDatabase.DeleteAsset(tempDir);
        AssetDatabase.CreateFolder("Assets", "_OpenDsShaderPackTmp");
        int matIdx = 0;
        foreach (string sname in BuiltinShaderNames)
        {
            var sh = Shader.Find(sname);
            if (sh == null)
            {
                Debug.LogWarning("[OpenDsShaderPackExport] Built-in shader not found: " + sname);
                continue;
            }
            var mat = new Material(sh);
            string matPath = $"{tempDir}/builtin_{matIdx++}.mat";
            AssetDatabase.CreateAsset(mat, matPath);
            assetPaths.Add(matPath);
        }
        AssetDatabase.SaveAssets();
        AssetDatabase.Refresh();

        try
        {
            var build = new AssetBundleBuild
            {
                assetBundleName = "opends-shaders.bundle",
                assetNames = assetPaths.Distinct().ToArray(),
            };
            Debug.Log($"[OpenDsShaderPackExport] Building bundle with {build.assetNames.Length} assets into {outDir}...");
            var manifest = BuildPipeline.BuildAssetBundles(
                outDir,
                new[] { build },
                BuildAssetBundleOptions.ChunkBasedCompression | BuildAssetBundleOptions.ForceRebuildAssetBundle,
                BuildTarget.Android);
            if (manifest == null)
                throw new Exception("BuildAssetBundles returned null");
            Debug.Log("[OpenDsShaderPackExport] SUCCESS: " + Path.Combine(outDir, "opends-shaders.bundle"));
        }
        finally
        {
            AssetDatabase.DeleteAsset(tempDir);
            AssetDatabase.Refresh();
        }
    }
}
