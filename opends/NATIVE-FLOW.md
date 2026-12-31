# Native decision flow and coverage

This describes the 0.1.45-beta ARM64 comparison build. [Panel behavior](REFERENCE-PANEL.md) covers the Android side. [Hardware checks](VERIFICATION.md) distinguish observed effects from the branches recovered here. All addresses are relative to the corresponding ELF image.

## How much was inspected

A fresh Ghidra pass enumerated the whole function database, including imports, thunks, unnamed functions, templates and C++ methods. The previous address and name filters were removed. An independent check against the defined ELF function symbols found no missing entry addresses. Counts are unique addresses within one binary.

| Binary | Defined ELF function addresses | Ghidra bodies | Thunks | External records | Reachable by direct calls from entry points, including thunks |
| --- | ---: | ---: | ---: | ---: | ---: |
| Main panel | 973 | 972 | 246 | 75 | 335 from 12 JNI entries |
| Optional readback | 10 | 10 | 19 | 9 | 16 from one entry |

The 1,293 main records include 12 JNI entries, 80 directly reachable non-runtime helpers, three additional named fog and player routines, two unnamed bodies, 875 likely compiler and runtime bodies, 246 thunks and 75 imports. Runtime classification uses demangled names and is approximate. The optional 38 records contain four rendering routines, five runtime bodies, one unnamed body, 19 thunks and nine imports. The unnamed bodies at main offsets 0x31310 and 0x89d50 and optional offset 0x19b0 have no established panel role.

The general pass timed out on the 39,692-byte dispatcher. The separate high-limit pass recovered its 6,535-line listing at 0x35ebc with a type propagation warning. Both inputs are identified by SHA-256. The [main hash](PARITY.md#how-the-comparison-was-made) matched the local analysis binary. The optional file was `6589b035534e858c11b6aca54134572bb9d2729108dc8b1efb80da670c77572f`. The inventory covers discovered bodies. Runtime-resolved Unity calls, callback destinations, indirect branches and actual gameplay consequences need separate evidence. For example, the optional content check can call the main image at 0x5574c even though that function is outside the static JNI call tree.

## How a press becomes a result

1. **Validate the displayed context.** The scene bridge at 0x355e0 compares the caller’s row revision and mode with the producer’s last values. A stale revision can retain map context, but its command is dropped. Sound feedback has a separate path. A click sound cannot prove a successful action.
2. **Sample the live game.** The dispatcher reads play, pause, modal, loading, transition, cutscene or cinematic bars, death, HUD, encounter and transition overlay state before deciding what can take input. It checks HUD alpha above 0.01 for ordinary play and overlay alpha below 0.995 for normal title and setup eligibility. A photosensitivity warning blocks title presentation.
3. **Resolve the owner.** A pause requested from the map requires the game’s permission. The resulting pause instance is tracked. A visible options tab, an independently opened pause menu, a dynamic modal and a game-owned encounter are distinct cases. The provisional inspect state can still become an offer or reward. Camera validation comes later. Missing map data must never veto an otherwise valid decision.
4. **Publish before moving controls.** A changed offer, setup or reward publishes new rows first. A later matching snapshot can transfer its associated upper controls. Recheck the active object and the game’s usability conditions before dispatch. The same title on a replacement object does not establish identity.
5. **Restore on exit.** Fallback at 0x3595c restores moved UI, releases the map mirror, clears pending tabs, mode, remembered image, offer and settings overrides, inventory and journal, and unwinds temporary performance changes. A disabled panel also releases textures. Reopening must start from fresh game state.

## Branches worth testing on both screens

| Branch and evidence | What can go wrong | Discriminating test |
| --- | --- | --- |
| Character setup, 0x4742c, 0x5489c and 0x54568 | The reference excludes the four moved description, requirement, weapon and passive rows from Unity layout using existing LayoutElement components. Invisible rows can leave a large gap above skins. | Compare skin position with the lower detail sheet visible, with Roster open, after changing heroes and after display loss. Restore the original layout flags on each row. |
| Reward, dispatcher listing lines 1756–1945 | The reference validates the previous reward rows. A chest moves the action group or individual controls, item name, description, rarity and cursor. A generic encounter uses its own group. Open, Take, Banish and Discard have separate game actions. | Hold Open across the change to Take. Replace the chest with another of the same name. Disable Banish mid-press. Restore the upper buttons before invoking a valid action and when the lower panel disappears. Never hide the chest while it has no usable replacement. |
| Level up and merchant, lines 3040–3850 | The active encounter must be the level-up window. The common offer ancestor excludes inventory. The cursor moves separately. Armed Banish, an unavailable utility, a purchase and an ordinary choice have different checks. | Change mode while holding A, lose an offer while comparing, and reduce funds before releasing. Require the new price and target to be visible before a new input can submit. |
| Pause and settings, lines 506–611, 5349–5477 and 6254–6401, controls at 0x4e364 | Entering options can defer tab selection for two checks. A modal, pending tab, missing rows or Game UI override restores stock controls. The resolution list is a separate mode. A setting is checked again for disabled state, changed through its game handler and then re-read. | Open Audio from pause, move to Video before initialization completes, open and close resolutions, drag a slider while a modal opens, and verify persistence after leaving. Preserve the game’s menu-button swap. |
| Death and victory, lines 1988–2067 | Game over alone does not mean a report is ready. Victory or stats may qualify directly. The normal death branch checks Continue, the active death window and alpha above 0.97. An active leaderboard excludes the report. A usable summary must exist. | Interrupt the death fade, open leaderboards and return. Record exactly one run. A death without a summary must not display the last completed run as current. |
| Camera, lines 6404–6481 | On camera replacement the mirror, last image and upper suppression are reset. A valid previous map or inspection frame precedes hiding the top minimap. | Change stages while a readback is pending. The previous image must not be accepted as proof of the new camera. Check that an encounter is usable with the map camera disabled. |

## Output and optional rendering

The dispatcher packs mode into the low byte, a menu-button swap flag into bit 8 where queried, and the active or pending tab plus one into bits 9–11. Bits 16–23 encode opacity, normally the rounded inverse of clamped transition overlay alpha scaled to 255. Some branches force full opacity. Bits 24–31 carry the enemy count clamped to 0–255 on the common return path. Early returns can omit fields. Check each consumer against a measured transition before interpreting a zero.

The optional library’s readback at 0xbd8 checks texture identity, dimensions, requested player validation and request age up to one second. An unfinished read is distinct from failure. The request stores the matching view. The content test at 0x17f8 samples a 28-by-28 interior grid and can check player pixels separately. At 0x18a8 the copy flips rows and handles alpha. After multiple successful deliveries the camera manager at 0x12a4 can change camera enablement, culling and clearing. Those side effects require a restoration test before adopting any equivalent optimization. The reference’s optional binary has not been established as active on the Duo.

Keep the decompiler output and captures private. The supported behavior must be tested through OpenDS’s own bridge and the live game.
