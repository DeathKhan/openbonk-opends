# Pocket Duo Lite Plus checks

30 December 2026 · Private ARM64 builds

## Installation

The prepared edition installed alongside the preview. Android’s picker accepted a compatible OBB on a clean alpha 1 installation. The signed alpha 2 update reused the same data without another picker step. The preview upgrade retained the existing save archive byte for byte before launch. The packages have separate saves.

Alpha 3 reused the same OBB again. In a separate clean private installation, Find in DroidDeck opened Megabonk_Data in Android’s picker. After approval the converter produced an OBB with the same SHA-256 as the manual import. The launcher still reported ready after force-stop and relaunch. That private converter is absent from the signed prepared edition.

These checks do not establish cloud round trips, public update delivery or the right to ship the player. The public release feed remains unchanged. No Steam credentials were entered.

## Gameplay

The preview reached level 7 and the Stone Golem encounter in Fox Forest. The run ended at 3:05 with 276 kills. The report and timeline showed the encounter and upgrade history. D-pad and confirm events selected Firestaff, verified in the inventory. Both layouts were exercised. Screen off and wake returned to the paused page in the same process. This was a short sleep test with injected controls. Physical input feel, deep sleep, boss victory and endgame remain unverified.

The signed alpha 2 reached gameplay. Opening another app below returned the map to the top display. Returning the lower screen to Home restored the panel.

## Unplugged samples

SurfaceFlinger presentation timestamps for the upper game surface were deduplicated across polling windows. Power is mean whole-device battery current times voltage. Samples include UI and gameplay transitions. They do not isolate rendering cost.

| Build and sample | Seconds | FPS | 95th percentile frame interval | Watts |
|---|---:|---:|---:|---:|
| Preview, early forest | 78 | 59.0 | 16.7 ms | 5.13 |
| Preview, combat | 47 | 49.4 | 33.3 ms | 5.39 |
| Preview, mid-run | 73 | 49.0 | 33.3 ms | 5.26 |
| Preview, dense combat | 69 | 46.2 | 33.3 ms | 5.34 |
| Preview, Golem and run end | 42 | 44.3 | 33.3 ms | 5.14 |
| Alpha 2, display handoff | 29 | 48.4 | 33.3 ms | 5.32 |

Android reported moderate thermal pressure during the later preview samples. Battery temperature rose from 26 to 28 °C. This run did not sustain 60 FPS.

## Alpha 3 and DualKit

On the Duo, a 960 × 540 recording showed the first level-up transition. The stats and inventory appeared around frame 1173 of 1782. The center stayed clear throughout the sampled transition. The lower panel showed Shield Tome, Firestaff and Size Tome. The upper picker still appeared when another app occupied the lower screen.

Selecting Restore both screens returned from Settings to the Forest stage selector. Repeating with Termux and the keyboard visible during level-up returned to the same three offers at 0:22. The top task stayed in place. These checks used the companion-aware DualKit build. Older hosts can still release the display through lower Home.

The signed prepared alpha 3 APK has SHA-256 `0189e8d8dc30cd10bf6300accea3acf71e9ff055485a19d0d5edc327d029e45b`. This is a private test artifact.
