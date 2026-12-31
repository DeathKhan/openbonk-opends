# Linux Unity player

Run `opends-studio live` for a complete session with the lower Android panel.
The commands below start only the upper player, which is useful when checking
single-screen fallback.

From the repository root:

```sh
opends/studio/linux/build.sh
opends/studio/linux/run.sh
```

The build needs a private Unity workspace from the local Android runtime
export, including the five prepared scenes under `Assets/ScenesAndroid`.
Use Unity 2023.2.22f1 with Linux Mono support, a C compiler, Python 3 and
Bash. On Arch, the virtual screen uses `xorg-server-xvfb`, `xorg-xauth`,
`xorg-xrandr`, `xorg-xset`, `xdotool` and `util-linux`. Install
`virtualgl` and `mesa-utils` for hardware rendering through EGL.
The launch script checks for these on PATH and also recognizes a private
installation under `studio-linux/deps/usr`.

The player uses its own authenticated virtual X display at 1920 × 1080.
No window appears on the normal desktop. Run the workbench for live viewing
or use its capture command. On a fresh profile, wait for the photosensitivity
warning and choose Confirm. Use the mouse to select a character and map,
Return to activate the focused button and WASD to move.

## Iterating

After a full build, run `opends/studio/linux/build.sh --quick` for changes
to panel integration, game logic in the staged scripts or map surveying.
Restart the player to load those changes. The compiler uses the editor's Linux
player inputs. A compile failure leaves the existing assemblies in place.
Rebuild without `--quick` after changing scenes, serialized components,
runtime initialization methods or assembly definitions.

- `OPENDS_BUILD` defaults to `~/.local/share/opends-build`.
- `UNITY_EDITOR` defaults to `$OPENDS_BUILD/unity/Editor/Unity`.
- `OPENDS_WORKSPACE` selects the prepared project used to initialize the private copy. The default is `$OPENDS_BUILD/game-output/steam/build/workspace`.
- `OPENDS_STUDIO_ROOT` defaults to `$OPENDS_BUILD/studio-linux`. Set a new dedicated directory to start from another project export.
- `OPENDS_PROFILE` selects an isolated save directory under `profile/`. Use a new name for a fresh start. Profiles never import the Steam save.
- `OPENDS_SEED` optionally seeds Unity's random generator immediately before creating the map. Timings, player actions and physics can still diverge.
- `OPENDS_DISPLAY` defaults to `:95` and must be unused.
- `OPENDS_LINUX_GPU` defaults to `auto`. Use `egl` to require VirtualGL or `software` to run through Xvfb alone.

Check `player.log` under the private root for the actual renderer. A GPU
model on Arch does not predict Android frame timing or battery use.
`build.log` records the full Unity build and `fast/compile.log` records
the script-only build. Keep the entire private directory outside the repo.
