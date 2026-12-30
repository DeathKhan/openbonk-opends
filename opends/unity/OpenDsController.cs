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
        private readonly float[] _ringYaw = new float[2];
        private int _ringIndex;
        private int _bufferBytes;
        private bool _pending;
        private AsyncGPUReadbackRequest _req;
        private float _nextTickTime;

        private int _savedMinimapMask;
        private CameraClearFlags _savedMinimapClear;
        private bool _minimapMuted;

        /// <summary>Fires with (rgbaPtr, width, height, synchronizedYawDegrees).</summary>
        public event Action<IntPtr, int, int, float> OnMapFrameReady;

        private void OnDisable()
        {
            RestoreCameras();
            DisposeRing();
        }

        private void Update()
        {
            if (mapRenderTexture == null || !SystemInfo.supportsAsyncGPUReadback)
                return;

            ManageHiddenCameras();

            if (Time.unscaledTime < _nextTickTime)
                return;
            _nextTickTime = Time.unscaledTime + (1f / Mathf.Max(1f, refreshHz));

            int w = mapRenderTexture.width;
            int h = mapRenderTexture.height;
            int needed = w * h * 4;
            if (!EnsureRing(needed))
                return;

            if (_pending)
            {
                _req.Update();
                if (!_req.done)
                    return;

                _pending = false;
                if (!_req.hasError)
                {
                    unsafe
                    {
                        void* ptr = NativeArrayUnsafeUtility.GetUnsafeReadOnlyPtr(_ring[_ringIndex]);
                        OnMapFrameReady?.Invoke((IntPtr)ptr, w, h, _ringYaw[_ringIndex]);
                    }
                }
                _ringIndex ^= 1;
            }

            _ringYaw[_ringIndex] = headingSource != null ? headingSource.eulerAngles.y : 0f;
            _req = AsyncGPUReadback.RequestIntoNativeArray(ref _ring[_ringIndex], mapRenderTexture, 0, TextureFormat.RGBA32);
            _pending = true;
        }

        private void ManageHiddenCameras()
        {
            if (fullMapCamera != null)
            {
                bool shouldEnable = IsFullMapOpen;
                if (fullMapCamera.enabled != shouldEnable)
                    fullMapCamera.enabled = shouldEnable;
            }

            if (topMinimapCamera != null && !_minimapMuted)
            {
                _savedMinimapMask = topMinimapCamera.cullingMask;
                _savedMinimapClear = topMinimapCamera.clearFlags;
                topMinimapCamera.cullingMask = 0;
                topMinimapCamera.clearFlags = CameraClearFlags.Nothing;
                _minimapMuted = true;
            }
        }

        private void RestoreCameras()
        {
            if (topMinimapCamera != null && _minimapMuted)
            {
                topMinimapCamera.cullingMask = _savedMinimapMask;
                topMinimapCamera.clearFlags = _savedMinimapClear;
                _minimapMuted = false;
            }
            if (fullMapCamera != null && !fullMapCamera.enabled)
            {
                fullMapCamera.enabled = true;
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
