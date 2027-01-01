// SPDX-License-Identifier: GPL-3.0-or-later
using System;
using Unity.Collections;
using Unity.Collections.LowLevel.Unsafe;
using UnityEngine;
using UnityEngine.Rendering;

namespace OpenDS
{
    /// <summary>
    /// Double-buffered AsyncGPUReadback controller for streaming a Unity RenderTexture
    /// to an Android secondary display at 20 Hz without synchronous Texture2D.ReadPixels stalls.
    /// Also suppresses redundant hidden map cameras when the lower display is active.
    /// </summary>
    public sealed class OpenDsController : MonoBehaviour
    {
        [Tooltip("Target lower-screen map refresh rate (Hz).")]
        public float refreshHz = 20f;

        [Tooltip("Source RenderTexture rendered by the map camera.")]
        public RenderTexture mapRenderTexture;

        [Tooltip("Optional full-screen map camera to disable while FullMap UI is closed.")]
        public Camera fullMapCamera;

        [Tooltip("Optional top-screen minimap camera to mute (keeping enabled=true) while DS is active.")]
        public Camera topMinimapCamera;

        [Tooltip("Optional player/camera transform whose Y-axis yaw drives the compass bezel.")]
        public Transform headingSource;

        public bool IsFullMapOpen { get; set; }

        private readonly NativeArray<byte>[] _ring = new NativeArray<byte>[2];
        public struct MapPose {
            public Vector3 origin, player;
            public bool overview;
            public float radius, yaw, facing, coverage;
        }
        public Transform facingSource, playerSource, playerIcon;
        private float characterHeading;
        public bool overview;
        public float viewRadius;
        private readonly MapPose[] _pose = new MapPose[2];
        private int _ringIndex;
        private int _bufferBytes;
        private bool _pending;
        private AsyncGPUReadbackRequest _req;
        private float _nextTickTime;

        private int _savedMinimapMask;
        private CameraClearFlags _savedMinimapClear;
        private bool _minimapMuted;
        private Camera _mutedMinimapCamera;
        private Camera _disabledFullMapCamera;

        /// <summary>Fires with (rgbaPtr, width, height, poseAtCapture).</summary>
        public event Action<IntPtr, int, int, MapPose> OnMapFrameReady;

        // Never resize, reposition or enable either of the game's cameras.
        // Wide views are rendered only at the panel cadence, into a private target.
        public Camera extraSource;
        public float extraCoverage = 3f;
        private Camera extra, extraCopiedSource;
        private RenderTexture surface;
        private bool failed;
        private int width, height;
        public int delivered, skipped, errors;
        public float latencySeconds;
        private float requested;

        private void OnDisable()
        {
            RestoreCameras();
            DisposeRing();
            if (extra) { extra.targetTexture = null; Destroy(extra.gameObject); }
            if (surface) { surface.Release(); Destroy(surface); }
            extra = null;
            extraCopiedSource = null;
            surface = null;
            failed = false;
            _nextTickTime = 0;
        }

        private RenderTexture Expanded()
        {
            if (!extra)
            {
                var obj = new GameObject("OpenDS map camera");
                obj.transform.SetParent(transform, false);
                extra = obj.AddComponent<Camera>();
                extra.enabled = false;
                int mapSide = Screen.width <= 1024 ? 256 : 512;
                surface = new RenderTexture(mapSide, mapSide, 16, RenderTextureFormat.ARGB32);
                surface.name = "OpenDS map";
                if (!surface.Create()) throw new InvalidOperationException("Map texture unavailable");
                extraCopiedSource = null;
            }
            if (extraCopiedSource != extraSource)
            {
                extra.CopyFrom(extraSource);
                extra.enabled = false;
                extra.targetTexture = surface;
                extra.rect = new Rect(0,0,1,1);
                extra.allowHDR = extra.allowMSAA = false;
                extra.useOcclusionCulling = false;
                extra.depthTextureMode = DepthTextureMode.None;
                extra.aspect = 1;
                extraCopiedSource = extraSource;
            }
            if (_minimapMuted && extraSource == _mutedMinimapCamera)
            {
                extra.cullingMask = _savedMinimapMask;
                extra.clearFlags = _savedMinimapClear;
            }
            extra.transform.SetPositionAndRotation(extraSource.transform.position,extraSource.transform.rotation);
            extra.orthographicSize = viewRadius * extraCoverage;
            extra.ResetProjectionMatrix();
            extra.Render();
            return surface;
        }

        private void LateUpdate()
        {
            if (!SystemInfo.supportsAsyncGPUReadback) return;
            // The standard texture holds the preceding render. Expanded()
            // instead renders immediately, after the marker has been aligned.
            float capturedHeading = characterHeading;
            // The renderer follows the hero, including strafing and grinding.
            // Keep the last heading while facing straight up a wall.
            if (facingSource) {
                Vector3 forward = facingSource.forward;
                if (forward.x*forward.x + forward.z*forward.z > .0001f)
                    characterHeading = Mathf.Atan2(forward.x, forward.z) * Mathf.Rad2Deg;
            }
            if (playerIcon && !overview)
                playerIcon.rotation = Quaternion.Euler(90f, characterHeading, 0f);
            ManageHiddenCameras();
            float now = Time.unscaledTime;
            // Drain every Unity frame. Waiting for another map tick here adds
            // a whole extra 50–67 ms to normal input-to-map latency.
            if (_pending)
            {
                _req.Update();
                if (_req.done)
                {
                    _pending = false;
                    if (!_req.hasError)
                    {
                        delivered++;
                        latencySeconds += now - requested;
                        unsafe
                        {
                            void* ptr = NativeArrayUnsafeUtility.GetUnsafeReadOnlyPtr(_ring[_ringIndex]);
                            OnMapFrameReady?.Invoke((IntPtr)ptr, width, height, _pose[_ringIndex]);
                        }
                    }
                    else errors++;
                    _ringIndex ^= 1;
                }
            }
            if (now < _nextTickTime) return;
            float interval = 1f / Mathf.Max(1f,refreshHz);
            _nextTickTime += interval;
            if (_nextTickTime <= now) _nextTickTime = now + interval;
            if (_pending) { skipped++; return; }
            var target = mapRenderTexture;
            float coverage = 1;
            if (extraSource && !failed)
            {
                try
                {
                    target = Expanded();
                    capturedHeading = characterHeading;
                    coverage = extraCoverage;
                }
                catch (Exception e)
                {
                    failed = true;
                    errors++;
                    RestoreMinimapCamera();
                    Debug.LogWarning("OpenDS map camera unavailable: " + e.GetType().Name);
                }
            }
            if (!target || !target.IsCreated()) return;
            width = target.width;
            height = target.height;
            if (width<=0 || height<=0 || width>4096 || height>4096 || !EnsureRing(width*height*4)) return;
            Vector3 right = headingSource ? headingSource.right : Vector3.right;
            _pose[_ringIndex] = new MapPose {
                origin = headingSource ? headingSource.position : Vector3.zero,
                player = playerSource ? playerSource.position : Vector3.zero,
                overview = overview, coverage = coverage,
                yaw = Mathf.Atan2(-right.z, right.x) * Mathf.Rad2Deg,
                radius = viewRadius * coverage, facing = capturedHeading
            };
            _req = AsyncGPUReadback.RequestIntoNativeArray(ref _ring[_ringIndex],target,0,TextureFormat.RGBA32);
            requested = now;
            _pending = true;
        }

        private void ManageHiddenCameras()
        {
            if (_disabledFullMapCamera != null && _disabledFullMapCamera != fullMapCamera)
            {
                _disabledFullMapCamera.enabled = true;
                _disabledFullMapCamera = null;
            }
            if (fullMapCamera != null)
            {
                if (!IsFullMapOpen)
                {
                    if (fullMapCamera.enabled)
                    {
                        fullMapCamera.enabled = false;
                        _disabledFullMapCamera = fullMapCamera;
                    }
                }
                else if (_disabledFullMapCamera == fullMapCamera)
                {
                    fullMapCamera.enabled = true;
                    _disabledFullMapCamera = null;
                }
            }

            Camera wantMute = (!failed && extraSource != null) ? topMinimapCamera : null;
            if (_minimapMuted && _mutedMinimapCamera != wantMute)
                RestoreMinimapCamera();
            if (wantMute != null && !_minimapMuted)
            {
                _savedMinimapMask = wantMute.cullingMask;
                _savedMinimapClear = wantMute.clearFlags;
                wantMute.cullingMask = 0;
                wantMute.clearFlags = CameraClearFlags.Nothing;
                _mutedMinimapCamera = wantMute;
                _minimapMuted = true;
            }
        }

        private void RestoreMinimapCamera()
        {
            if (_minimapMuted)
            {
                if (_mutedMinimapCamera != null)
                {
                    _mutedMinimapCamera.cullingMask = _savedMinimapMask;
                    _mutedMinimapCamera.clearFlags = _savedMinimapClear;
                }
                _mutedMinimapCamera = null;
                _minimapMuted = false;
            }
        }

        private void RestoreCameras()
        {
            RestoreMinimapCamera();
            if (_disabledFullMapCamera != null)
            {
                _disabledFullMapCamera.enabled = true;
                _disabledFullMapCamera = null;
            }
        }

        private bool EnsureRing(int bytes)
        {
            if (_bufferBytes == bytes && _ring[0].IsCreated && _ring[1].IsCreated)
                return true;

            DisposeRing();
            _ring[0] = new NativeArray<byte>(bytes, Allocator.Persistent);
            _ring[1] = new NativeArray<byte>(bytes, Allocator.Persistent);
            _bufferBytes = bytes;
            _pending = false;
            return _ring[0].IsCreated && _ring[1].IsCreated;
        }

        private void DisposeRing()
        {
            if (_pending && !_req.done) _req.WaitForCompletion();
            _pending = false;
            _bufferBytes = 0;
            for (int i = 0; i < _ring.Length; i++)
            {
                if (_ring[i].IsCreated)
                    _ring[i].Dispose();
            }
        }
    }
}
