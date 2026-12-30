// SPDX-License-Identifier: GPL-3.0-or-later
#if UNITY_ANDROID && !UNITY_EDITOR
using UnityEngine;
using Assets.Scripts.Actors.Player;

namespace OpenDS
{
    public sealed class OpenDsRun : MonoBehaviour
    {
        private AndroidJavaObject host;
        private OpenDsController frames;
        private bool running;
        private float nextCheck;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        private static void Install()
        {
            if (!SystemInfo.supportsAsyncGPUReadback) return;
            var root = new GameObject("OpenDS");
            DontDestroyOnLoad(root);
            root.AddComponent<OpenDsRun>();
        }

        private void Start()
        {
            using (var unity = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var activity = unity.GetStatic<AndroidJavaObject>("currentActivity"))
                host = activity.Get<AndroidJavaObject>("openDs");
            frames = gameObject.AddComponent<OpenDsController>();
            frames.enabled = false;
            frames.OnMapFrameReady += (pixels, width, height, angle) =>
                host.Call("submit", pixels.ToInt64(), width, height, angle);
        }

        private void Update()
        {
            if (host == null || Time.unscaledTime < nextCheck) return;
            var player = MyPlayer.Instance;
            var camera = player ? player.minimapCamera : null;
            bool ready = camera && camera.isActiveAndEnabled && camera.targetTexture;
            if (running != ready)
            {
                running = ready;
                host.Call("setPlaying", running);
            }
            bool visible = ready && host.Call<bool>("isPresenting");
            nextCheck = Time.unscaledTime + (visible ? 0.05f : 0.25f);
            if (!visible) { frames.enabled = false; return; }
            if (frames.mapRenderTexture != camera.targetTexture) frames.enabled = false;
            frames.mapRenderTexture = camera.targetTexture;
            frames.headingSource = camera.transform;
            frames.enabled = true;
            if (host.Call<int>("takeCommand") == 3)
            {
                var handler = FindFirstObjectByType<PauseHandler>();
                if (handler && handler.pauseUi) handler.pauseUi.Toggle();
            }
        }

        private void OnDestroy()
        {
            if (frames) frames.enabled = false;
            if (host == null) return;
            host.Call("setPlaying", false);
            host.Dispose();
        }
    }
}
#endif
