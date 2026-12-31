# OpenDS on Arch · 30 December 2026

The runtime defaults to Quality, follows the player and uses heading up. Choose **Settings → Panel** to change performance, orientation, automatic boss zoom, tool placement, marker size or zoom. During a run, open **Pause → Panel**. The next two pages control input, feedback and button assignments. **Game UI** hands settings back to the upper display.

## What ran

- The Linux Unity player and the Android panel exchanged live inputs. All seven settings sections preserved focus. Camera Shake changed and changed back. Handoff to the game and back passed. The upper cursor disappears only when the lower panel acknowledges its controls.
- A Fox run exercised all 12 encounter types plus a separate Banish check and a queued chest followed by a level-up. The charge, balance and greed encounters displayed live offers and allowed dismissal. The Moai granted an item. The microwave listed two eligible items, required confirmation and removed one item and 10 gold. The merchant charged the displayed 15 gold. Normal, evil and ghost chests charged gold. The crypt and free chests did not. Each chest added one item.
- In Forest, zooming out twice displayed the wider camera. A defeat reached the lower report, Run details, Timeline, the history list and the upper stats page. The second Confirm returned to the title. Automated history tests exercised 26 runs, restart handling, favorites, record eligibility and rollover.
- The paired replay passed 144 steps including Inspect → Stats → Banished → Back, comparison layouts, controller focus and chest transitions. All 19 presets opened. Studio passed 11 unit tests. The C# suite checked 512 display states, live tool rules, report transitions and pacing. The Android suite compiled the ARM64 library, checked native linkage and checked release isolation.
- The x86-64 IL2CPP APK passed title, secondary-display removal, restoration, character selection and return. In the same APK, changing Input Delay from 2 to 5 and resetting it to 2 worked. The controller picker opened, and swapping X and Y in Panel changed both labels. The panel mapping was reset afterward.

## Frame measurements

These are single six-second samples of Unity updates on the Arch GPU with a second Android display. Each uses one second of warm-up. CPU is Linux player process time divided by wall time in equivalent cores. Map cadence uses a separate five-second window and includes setup when it falls inside that window. The Mono allocation counter returned zero even during collections, so no bytes-per-frame estimate is reported.

| Profile | Scene | Peak enemies | Size | FPS | p95 ms | p99 ms | CPU cores | Map Hz |
| --- | --- | ---: | --- | ---: | ---: | ---: | ---: | ---: |
| Quality | Forest | 4 | 1920 × 1080 | 59.69 | 19.39 | 22.14 | 1.28 | 17.0 |
| Quality | Crowd | 222 | 1920 × 1080 | 59.99 | 19.93 | 21.32 | 1.5 | 19.7 |
| Quality | Crowd + boss | 222 | 1920 × 1080 | 60.02 | 20.09 | 22.92 | 1.56 | 19.4 |
| Balanced | Crowd | 221 | 1920 × 1080 | 60.04 | 20.3 | 23.41 | 1.54 | 19.6 |
| Eco 60 | Crowd | 221 | 1280 × 720 | 59.54 | 19.27 | 21.78 | 1.48 | 18.2 |
| Battery | Crowd | 221 | 1280 × 720 | 29.92 | 36.68 | 38.92 | 0.77 | 13.5 |

The Arch machine used an RTX 5080 and a 60 Hz virtual display. Quality preserved the configured resolution. Balanced stayed at full resolution in this run. The pacing tests apply sustained synthetic pressure and check gradual recovery. Eco 60 and Battery deliberately cap resolution and rate. Hardware power, thermal behavior, gamepad feel, camera behavior at every stage boundary and suspend on a real handheld remain unverified.

## Reproduce

Use the [Studio setup](README.md) with a disposable English profile that has Fox available. Start each measurement from a fresh title. Run the following commands from the checkout in separate terminals.

```sh
OPENDS_SEED=7421 OPENDS_STUDIO_PROFILE=0 bash opends/studio/bridge/live.sh
python3 opends/studio/bridge/benchmark.py --output /tmp/forest.json --scenes bench crowd
```

For the boss sample start a fresh session and use `--scenes boss`. For individual profile samples use `--scenes crowd` and profile 1 for Balanced, 2 for Eco 60 or 3 for Battery. The crowd adds skeletons up to 220 in a seeded 55–65 metre ring. The boss scene adds a miniboss at 45 metres. The script rejects a paused or ended run. Earlier close-range samples included the defeat transition and were discarded, so there is no comparable before-and-after speedup figure.

The private x86-64 test APK has SHA-256 `ceb75b581a4606dac55407402427253f70b8d85d15210c01ca7b1da53d640cf4`. It requires matching local game data. Keep the APK and game assets outside the public repository.
