# OpenBonk OpenDS

**Open-source dual-screen support and zero-stall performance architecture for OpenBonk on Android clamshell handhelds.**

[Project Site](https://deathkhan.github.io/openbonk-opends/) · [OpenDS Module](opends/README.md) · [GPL-3.0 License (`opends/`)](opends/LICENSE)

<p align="center">
  <img src="docs/shots/dual-forest.png" width="760" alt="OpenBonk OpenDS running on Retroid Pocket Duo Lite Plus with Green Forest gameplay on top and live rotating compass map below">
</p>

## Why OpenBonk OpenDS

Existing dual-screen builds of OpenBonk ship as closed-source APKs tied to a single handheld (`"Screen-2"` on AYN Thor) and read the lower map synchronously with `Texture2D.ReadPixels`, stalling the Adreno GPU pipeline 20 times per second.

**OpenBonk OpenDS** solves both:

| Area | Closed-source DS APK | OpenBonk OpenDS (`opends/`) |
|---|---|---|
| **Dual-screen source code** | Closed-source binary (`libthor.so`) | **Open source (`GPL-3.0-or-later`)** in `opends/` |
| **Supported handhelds** | AYN Thor (`"Screen-2"`) only | **Retroid Pocket Duo Lite Plus (`"Built-in Screen#2"`)**, **AYN Thor (`"Screen-2"`)**, and generic secondary `FLAG_PRESENTATION` displays |
| **Lower-map GPU readback** | Synchronous `Texture2D.ReadPixels` (7.15 ms `UnityMain` block, 183 ms/s GPU idle) | **Double-buffered `AsyncGPUReadback`** (0 KGSL wait stalls, `0.85 ms` `Bonk_render`) |
| **Hidden top-screen cameras** | 1024×1024 `MapCamera` + 512×512 `MinimapCamera` still render off-screen | **Suppressed automatically** (`MapCamera` disabled while closed; `MinimapCamera` muted via `cullingMask = 0`, `clearFlags = Nothing`) |
| **Map pixel copy** | Scalar copy | **ARM64 NEON** vertical flip + alpha fill (`~0.13 ms/call`) |
| **Compass orientation** | Coupled to live pose | **Frame-synchronized yaw** (`N / E / S / W` snapshotted per readback slot, verified clockwise) |
| **Renderer & audio** | Single-threaded Vulkan, AAudio underruns | **Multithreaded Vulkan** (`gfx-disable-mt-rendering=0`, native gfx jobs off) + **48 kHz / 512** audio (0 underruns) |

## Verified Battery Discharge Benchmarks

Measured on a **Retroid Pocket Duo Lite Plus (CQ7790S / Adreno 722)** on battery discharge in Forest Tier 1 (Calcium, 27 °C battery, Thermal Status 0, 48 kHz stereo AAudio with 0 underruns):

| Configuration | FPS | >20 ms Frames | Whole-Device Power | Energy / Frame | Peak Skin |
|---|---:|---:|---:|---:|---:|
| Unmodified DS baseline (`v0.1.45-ds.5`) | 49.21 | 21.79% | 4.464 W | 90.71 mJ | — |
| **Optimized — Retroid Standard** | **59.97** | **0.00%** | **3.657 W** | **60.98 mJ** | 38.5 °C |
| **Optimized — Retroid Performance** | **59.90** | 0.11% | **3.618 W** | **60.40 mJ** | 39.9 °C |
| **Optimized — PULSE Custom (`515–975 MHz` GPU)** | **59.94** | 0.11% | **3.256 W** | **54.32 mJ** | **35.9 °C** |
| **255-Enemy + Boss Stress Swarm (PULSE Custom)** | **59.87** | 0.21% | **4.057 W** | **67.76 mJ** | 37.2 °C |

## Screenshots

| Green Forest (Top Display) | Live Compass Map (Bottom Display) |
| :---: | :---: |
| ![Top screen gameplay](docs/shots/forest-top.png) | ![Bottom screen rotating compass map](docs/shots/forest-bottom.png) |

<p align="center">
  <img src="docs/shots/boss-swarm-255.png" width="760" alt="255 active enemies and a Boss running at 59.87 FPS and 4.06 W">
  <br>
  <em>Stress test: 255 active enemies + Boss holding 59.87 FPS (p99 = 16.67 ms) at 4.06 W and 37.2 °C skin temperature.</em>
</p>

## Loading Game Files & Saves

On first launch, import your legally owned Megabonk game files (`Megabonk game files ZIP`, `Import prepared Android data`, or optional `Sign in with Steam`) and manage save profiles directly on the handheld:

<p align="center">
  <img src="docs/shots/launcher-setup.png" width="760" alt="Launcher screen for importing Megabonk game files ZIP, prepared Android data, Steam sync, and save profiles">
</p>

## Building & Testing `opends/`

```bash
# Compile the ARM64 NEON native blitter (libopends.so)
bash opends/native/build.sh

# Compile Android Java classes and run display + compass unit tests
bash opends/tests/run.sh
```

Building a full standalone Android APK from `unity/OpenBonk/` requires Unity `2023.2.22f1` with Android Build Support and your own legally owned Megabonk game files.

## Licensing & Attribution

- All newly authored files under [`opends/`](opends/) and [`docs/`](docs/) are licensed under **GNU GPL-3.0-or-later** ([`opends/LICENSE`](opends/LICENSE)).
- Upstream [`OpenBonk`](https://github.com/martin2844/OpenBonk) files outside `opends/` remain under their original copyright and are credited to `martin2844` and contributors.
- Megabonk and its game assets belong to their respective creators and are not included in this repository.
