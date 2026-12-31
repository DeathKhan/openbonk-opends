# Full Android player on Arch

This mode runs the x86-64 Unity IL2CPP game and the production Android presentation in **one APK**. Both screens come from the same Android virtual device. It does not use the Linux bridge, simulated choices or a physical handheld.

## Run

From the repository root, run `opends/studio/android/run.sh`. The first build creates the isolated player and local game data. Subsequent runs reuse a verified APK when the inputs are unchanged. A fresh game may ask you to acknowledge the photosensitivity warning.

| Command suffix | Behavior |
| --- | --- |
| `build` | Build and inspect the APK without starting Android. Add `--rebuild` to force the managed export. |
| `boot` | Start only the dedicated AVD with both displays. |
| `launch` | Install the last checked APK and matching game data, then use the launcher. |
| `detach` or `attach` | Remove or reconnect the second display on the running AVD. |
| `verify` | From the title screen, check both displays, detach and restore, open character selection with lower Play and return with lower Back. |

Run the verification on the default fresh-save layout at the standard resolution. It checks image regions for the logo, the center and side controls, the lower grid and the character screen. It records actual PNGs, a self-contained `review.html` and pass/fail observations under `studio-android/checks/`. It does not simulate a successful purchase or change the player's progression.

The local emulator is `OpenDS_Studio` on `emulator-5586`, package `dev.opends.megabonk.studio`. Display 0 is 1920 × 1080. The lower 1280 × 960 public presentation has a dynamic logical ID for input and a separate SurfaceFlinger ID for captures. Read `display-id` and `display-sf-id` again after each connection. They are removed on detach. The launcher explicitly chooses **Emulator 2D Display** through Settings, so automatic display selection in production is unchanged.

## Required local inputs

- Arch x86-64, KVM, Python 3.11+, Pillow for visual checks, rsync, zip, JDK tools and an Android SDK in `ANDROID_HOME` (default `~/Android/sdk`) with the API 35 default x86-64 system image, API 36 platform, emulator, adb and avdmanager.
- A private build home in `OPENDS_BUILD_HOME` (default `~/.local/share/opends-build`) with Unity 2023.2.22f1 at `unity/Editor/Unity`, Android support including the NDK and x86-64 IL2CPP, the build Python environment in `.venv`, prepared project and managed plugins in `game-output/steam/build`, and cached Gradle dependencies. Gradle runs offline.
- A prepared OpenDS launcher Gradle export at `game-output/combat-player/gradle` or `OPENDS_GRADLE_SEED`. Use the same prepared data as that launcher's generated SplitExpectedData. Supply it in `game-output/research/canonical/final.obb` or `OPENDS_STUDIO_OBB`. The installer checks the allowed SHA-256 before transfer and verifies it on the emulator.

Build outputs, check images and logs are private under `$OPENDS_BUILD_HOME/studio-android`. The script copies the prepared project before changing architectures. OpenDS managed and panel sources, the reward localization fix and the launcher sources are staged separately. Changes to other game scripts require a refreshed private workspace. The ARM64 release project is left intact.

The default uses SwiftShader with Vulkan disabled, since the host Vulkan backend lost its device while opening this player. Frame timing here cannot predict handheld performance. The lower display uses presentation and own-content flags to keep the emulator taskbar off the controls. Closing the Studio window leaves the emulator available for another run. To shut it down, first confirm `adb -s emulator-5586 emu avd name` reports `OpenDS_Studio`, then use `adb -s emulator-5586 emu kill`.
