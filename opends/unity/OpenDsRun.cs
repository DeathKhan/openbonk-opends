// SPDX-License-Identifier: GPL-3.0-or-later
#if UNITY_ANDROID && !UNITY_EDITOR
using UnityEngine;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Managers;
using Assets.Scripts.Utility;
using Assets.Scripts.Saves___Serialization.Progression.Challenges;

namespace OpenDS
{
    public sealed class OpenDsRun : MonoBehaviour
    {
        private AndroidJavaObject host;
        private OpenDsController frames;
        private bool running, previousChoices;
        private float nextCheck, nextPage;
        private readonly OpenDsSurvey survey = new OpenDsSurvey();
        private readonly OpenDsChoices choices = new OpenDsChoices();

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
            bool menu = MapController.IsMainMenu();
            bool ready = camera && camera.isActiveAndEnabled && camera.targetTexture && player.inventory != null
                && !ChallengesTracker.HasChallengeModifier("blind");
            bool wantsPanel = menu || ready;
            if (running != wantsPanel)
            {
                running = wantsPanel;
                host.Call("setPlaying", running);
                nextPage = 0;
            }
            bool visible = running && host.Call<bool>("isPresenting");
            nextCheck = Time.unscaledTime + (visible ? 0.05f : 0.25f);
            if (!visible) { frames.enabled = false; nextPage = 0; return; }
            bool hasChoices = menu || MyTime.paused || Time.timeScale == 0;
            int command = host.Call<int>("takeCommand");
            if (command == 3 && ready)
            {
                var handler = FindFirstObjectByType<PauseHandler>();
                if (handler && handler.pauseUi) handler.pauseUi.Toggle();
            }
            else if (command > 3 && hasChoices)
            {
                choices.Invoke(command);
                nextPage = 0;
                return;
            }
            if (Time.unscaledTime >= nextPage || hasChoices != previousChoices)
            {
                previousChoices = hasChoices;
                nextPage = Time.unscaledTime + (hasChoices ? .25f : .75f);
                if (hasChoices) choices.Refresh();
                bool selecting = (hasChoices) && choices.Title.Length > 0;
                if (menu && !selecting)
                {
                    frames.enabled = false;
                    host.Call("publish", "Megabonk", "", "", "", System.Array.Empty<string>(), System.Array.Empty<int>());
                }
                else if (selecting)
                    host.Call("publish", choices.Title, "", "", "", choices.Labels, choices.Tokens);
                else if (ready)
                    host.Call("publish", "", survey.Nearby(player, camera), OpenDsSurvey.Summary(player.inventory),
                        survey.Gear(player.inventory), System.Array.Empty<string>(), System.Array.Empty<int>());
            }
            if (!ready || !host.Call<bool>("wantsFrames")) { frames.enabled = false; return; }
            if (frames.mapRenderTexture != camera.targetTexture) frames.enabled = false;
            frames.mapRenderTexture = camera.targetTexture;
            frames.headingSource = camera.transform;
            frames.enabled = true;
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
