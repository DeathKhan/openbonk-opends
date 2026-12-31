// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using UnityEngine;
using Assets.Scripts.Managers;
using Assets.Scripts.Actors.Enemies;
using Assets.Scripts.Utility;

namespace OpenDS
{
    internal sealed class OpenDsPerformance
    {
        private readonly OpenDsPacing pacing = new OpenDsPacing();
        private int originalRate, appliedRate;
        private Vector2Int originalSize, appliedSize;
        private float settleUntil;
        private bool playing;
        private static Vector2Int Size => new Vector2Int(Screen.width,Screen.height);

        internal void Configure(int profile, bool gameplay, OpenDsController frames)
        {
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            if (gameplay != playing || profile != pacing.Profile) ResetWindow(frames);
#endif
            playing = gameplay;
            if (profile == pacing.Profile) return;
            if (pacing.Profile == 0)
            {
                originalRate = appliedRate = Application.targetFrameRate;
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
                originalSync = QualitySettings.vSyncCount;
#endif
                originalSize = appliedSize = Size;
            }
            else ObserveExternalChanges();
            pacing.Select(profile);
            frames.refreshHz = pacing.MapHz;
            Apply();
        }

        // Respect a new setting entered while this profile owns the screen.
        private void ObserveExternalChanges()
        {
            if (Application.targetFrameRate != appliedRate)
                originalRate = appliedRate = Application.targetFrameRate;
            if (Time.unscaledTime > settleUntil && Size != appliedSize && Mathf.Min(Screen.width, Screen.height) > 0)
                originalSize = appliedSize = Size;
        }

        private void Apply()
        {
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            // Desktop Unity ignores targetFrameRate under vsync. Only explicit
            // capped profiles opt out. Android controls its own frame pacing.
            int sync = pacing.Profile >= 2 ? 0 : originalSync;
            if (QualitySettings.vSyncCount != sync) QualitySettings.vSyncCount = sync;
#endif
            int rate = pacing.Target(originalRate);
            if (rate != appliedRate) Application.targetFrameRate = appliedRate = rate;
            float scale = pacing.Scale(Mathf.Min(originalSize.x,originalSize.y));
            var size = new Vector2Int(Mathf.RoundToInt(originalSize.x * scale), Mathf.RoundToInt(originalSize.y * scale));
            if (size == appliedSize || size.x <= 0 || size.y <= 0) return;
            Screen.SetResolution(size.x,size.y,Screen.fullScreenMode);
            appliedSize = size;
            settleUntil = Time.unscaledTime + .75f;
        }

        internal void Sample(OpenDsController frames)
        {
            if (!playing) return;
#if UNITY_ANDROID
            if (pacing.Profile != 1) return;
#endif
            int crowd = EnemyManager.Instance ? EnemyManager.Instance.numEnemies : 0;
            if (pacing.Profile == 1 && pacing.Sample(Time.unscaledDeltaTime,Application.targetFrameRate,crowd))
            {
                ObserveExternalChanges();
                Apply();
            }
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            float delta = Time.unscaledDeltaTime;
            if (delta <= 0) return;
            durations[count++] = delta * 1000;
            elapsed += delta;
            if (elapsed < 5 && count < durations.Length) return;
            System.Array.Sort(durations,0,count);
            float age = 1000 * frames.latencySeconds / Mathf.Max(1,frames.delivered);
            Debug.Log($"OpenDS.Perf profile={pacing.Profile} resolution={Screen.width}x{Screen.height} tier={pacing.Tier} fps={count/elapsed:F1} frames={count} p50_ms={Percentile(50):F2} p95_ms={Percentile(95):F2} p99_ms={Percentile(99):F2} enemies={crowd} map_hz={frames.delivered/elapsed:F1} target={Application.targetFrameRate} vsync={QualitySettings.vSyncCount} readback_ms={age:F2} skipped={frames.skipped} errors={frames.errors}");
            ResetWindow(frames);
#endif
        }

#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
        private int originalSync;
        private void ResetWindow(OpenDsController frames)
        {
            count = 0;
            elapsed = 0;
            frames.delivered = frames.skipped = frames.errors = 0;
            frames.latencySeconds = 0;
        }
        private readonly float[] durations = new float[2048];
        private int count;
        private float elapsed;
        private float Percentile(int p) => durations[(count*p-1)/100];
#endif
    }
}
#endif
