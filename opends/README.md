# OpenDS Dual-Screen Module for OpenBonk

**License:** `GPL-3.0-or-later` (see [LICENSE](LICENSE)).  
*Note: Only the newly authored files under `opends/` are licensed under GNU GPLv3. All upstream `OpenBonk` files outside `opends/` remain under their original copyright.*

## Architecture

OpenDS provides a clean-room, open-source dual-screen presentation and live-map pipeline for Android dual-screen handhelds:

1. **Secondary Display Discovery (`android/OpenDsDisplayFinder.java`)**
   - Recognizes built-in secondary panels on:
     - **Retroid Pocket Duo Lite Plus** (`"Built-in Screen#2"`, `FLAG_TRUSTED | FLAG_PRESENTATION`, non-`FLAG_PRIVATE`)
     - **AYN Thor** (`"Screen-2"`)
     - Generic secondary non-private `FLAG_PRESENTATION` displays (fallback)
2. **Secondary Display Presentation Host (`android/OpenDsPresentation.java`)**
   - Renders the live circular compass minimap and touch controls (`+` / `-` zoom, `Pause`) onto the lower display's `SurfaceView` using pre-allocated `Paint` objects (zero per-frame allocations).
3. **ARM64 NEON Blitter (`native/opends_blit.c`)**
   - Vertical-flip + opaque-alpha RGBA copy into an `AndroidBitmap` via ARM64 NEON (`opends_flip_copy_rgba_neon`), keeping lower-map copy overhead around ~0.13 ms/frame.
4. **Unity AsyncGPUReadback Controller (`unity/OpenDsController.cs`)**
   - Uses a persistent double-buffered `NativeArray<byte>` with `AsyncGPUReadback.RequestIntoNativeArray` at 20 Hz so `UnityMain` never blocks on synchronous `Texture2D.ReadPixels` (eliminating `adreno_drawctxt_wait` GPU pipeline stalls).
   - Automatically suppresses redundant hidden `MapCamera` (disabled while full map is closed) and mutes hidden `MinimapCamera` (`cullingMask = 0`, `clearFlags = CameraClearFlags.Nothing`) while keeping the lower-screen map active.

## Recommended Unity / Android Build Settings

- **Multithreaded Vulkan:** `gfx-disable-mt-rendering=0` (keep **native graphics jobs off** on Adreno; `gfx-enable-native-gfx-jobs=1` regresses CPU and power).
- **Audio:** 48 kHz sample rate, 512-sample DSP buffer size (prevents AAudio underruns).

## Building & Testing `opends/`

```bash
# Build ARM64 native library (libopends.so)
bash opends/native/build.sh

# Run display-matcher unit tests
bash opends/tests/run.sh
```
