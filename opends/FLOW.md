# How the lower display handles a game event

This audit compares the Android side of Bonk Duo 0.1.45-beta with OpenDS at `32676ae`. The important question for each flow is what the player can do next, including when the current control disappears. The [native review](REFERENCE-NATIVE.md), [reference behaviors](REFERENCE-PANEL.md) and [Duo checks](VERIFICATION.md) cover different kinds of evidence. A replay supplies sample game responses. It cannot verify a debit, an unlock, a successful save or what Unity hides above.

## Decision order and ownership

The diagram follows the **OpenDS decision path**, including the new separation between map availability and decision availability. The numbers in the comparison tables below belong to the reference build only. In particular, a scene ID, a local page and a submitted action are separate namespaces.

```mermaid
flowchart TD
    Event["Game tick, display change or user input"] --> Owner{"Foreground and allowed to present?"}
    Owner -- No --> Release["Drop stale commands, restore upper controls, stop readback"]
    Release --> Wait["Wait for a free display and fresh game state"]
    Wait --> Owner
    Owner -- Yes --> Transition{"Loading or changing scenes?"}
    Transition -- Yes --> Release
    Transition -- No --> Root{"Highest eligible game window"}
    Root -- "Modal" --> Dialog["Topmost live prompt"]
    Root -- "Pause" --> Pause["Pause and settings"]
    Root -- "Encounter" --> Decision["Offers, chest or other interaction"]
    Root -- "Game over" --> Report["Current run report"]
    Root -- "Menu" --> Setup["Unlocks, focused setup window or title"]
    Root -- "No window" --> Map{"Valid map source?"}
    Map -- Yes --> Explore["Map, route or run information"]
    Map -- No --> Upper["Keep upper UI usable and reject stale map input"]
    Dialog --> Publish
    Pause --> Publish
    Decision --> Publish
    Report --> Publish
    Setup --> Publish
    Explore --> Publish
    Publish["Publish rows and current action tokens"] --> Draw["Draw controls and acknowledge the matching view"]
    Draw --> Mask["Move only supported content off the upper screen"]
    Mask --> Input{"Who owns this input?"}
    Input -- "Local view" --> Local["Navigate, compare, inspect or arm confirmation"]
    Local --> Draw
    Input -- "Game" --> Validate{"Same active window, target, state and cost?"}
    Validate -- Yes --> Apply["Use the game's own action once"]
    Apply --> Event
    Validate -- No --> Event
    Input -- "Unclaimed" --> Pass["Pass through to the game"]
```

Check the eligibility gates before interpreting the diagram. At the audited revision, [OpenDsRun](unity/OpenDsRun.cs) required a title, a ready map or a game-over state to keep the panel, even for a live encounter. A lost camera, blind challenge or Desert storm could remove unrelated decisions. The [decision gate](unity/OpenDsFlow.cs) now separates **permission to show decisions** from **permission to show terrain**. Never reveal hidden terrain or leave a stale map interactive.

[OpenDsChoices.ActivePanel](unity/OpenDsChoices.cs) resolves the last dynamic child before pause, the active encounter and the death screen. It checks the active Unlocks tab next, then walks the selected object's ancestors, the active window and main menu. A window with no usable actions may intentionally remain on top. Test a modal interrupting a merchant, an encounter closing during death, and a selection that points into an inactive window. No underlay action may survive a higher-priority prompt.

## Scene coverage

**Duo** means at least the named path was exercised on the handheld during this pass. **Replay** means sample data went through an Android renderer. **Source** identifies code paths only. **Gap** indicates a missing equivalent or an unresolved outcome at the audited revision. Each final column describes a regression check, including cases that remain open.

| Reference scene | Trigger and return | OpenDS evidence and next check |
| --- | --- | --- |
| 0 Dark | No usable scene or presentation. The old controls lose ownership. | **Duo** Clock took the display during an offer. **Gap** Repeat on screen-off, display removal and process restart, with a finger down. |
| 1 Title | Live front frame, available quick quests and eligible home shortcuts. A setup sheet supersedes it. | **Duo** Play, Unlocks and Back. **Replay** Four reference objectives. **Gap** Check an empty profile, returning player, history access, Mods confirmation and the correct update destination. Keep the lower Play shortcut. |
| 2 Map | Normal play allows map interaction. A pause, decision or blocked source can preempt it. | **Duo** Forest, stops, dots and density. **Gap** Check camera loss, interference, fog, first and last boss frame and changing the stage while panning. A missing frame must not create a pin. |
| 3 Pause | Root controls plus inventory, quick settings, inspection, restart and suspend. A profile confirmation changes the target set. | **Replay** Pause grid. **Gap** Confirm that canceling a save or restart does nothing and returning from suspend leaves a safe pause. Test non-English labels. |
| 4 Options | Tab selection changes rows. Sliders, stepped choices, remapping and Game UI have different input owners. | **Gap** A mirrored button list does not establish editable values. Verify changes in the upper game, cancel a slider mid-drag and reopen after restart. |
| 5 Inspect | Inspect terrain while paused, with its own zoom and center actions. | **Source** Pause browsing exists. **Gap** Confirm simulation time is constant and Back returns to pause without resuming. |
| 6 Offers | Level-up or merchant rows, affordability, comparison and Banish. An updated set invalidates old comparisons. | **Duo** Take, paid Banish, cancel, reroll, Game UI and display loss. **Replay** Merchant. **Gap** Test a live purchase, last charge, all-disabled cards and a changed price under a held button. |
| 7 Inventory | Select a row for details, page through the list, return to pause. Selecting an item is local. | **Replay** Gear. **Gap** Check zero items, duplicated items and the last page shrinking after an inventory change. Selection must never purchase or equip. |
| 8 Run | Live equipment, damage, buffs, quest links and layout controls. Return to the same run. | **Duo** Inventory contents after a real upgrade. **Gap** Verify time-varying totals and restored input after a detail page is interrupted by level-up. |
| 9 Setup | Selected unlock, shop product, stage or character determines the applicable controls. Only a valid second trade press commits. | **Duo** Fox, hidden and locked heroes, two requirement rows, category changes and stage selection. **Replay** Purchase confirmation. **Gap** Live trade and refund on an isolated profile, including a changed selection. |
| 10 Reward | The chest first offers Open. A later snapshot presents the item and direct actions. Back must never buy or discard a reward. | **Replay** Take, Banish and Leave layout, direct Banish return. **Gap** Test a real chest from closed through reward. Hold Open through the first reward frame and verify zero unintended actions. |
| 11 Sizes | A resolution picker shows the current value. Back returns to its parent. | **Gap** Verify the chosen resolution actually changes game output and survives reopening. Scene 11 is distinct from the tab command numbered 11. |
| 12 Journal | Enter from title or a run. Filters, four-row pages and tracking are local. Origin determines the return context. | **Replay** Title objectives. **Gap** Verify tracked, completed and claimed entries, optional Steam history, last-page filtering and returning to the original scene. |
| 13 Report | A finished run supplies a result, equipment and history. A modal may cover the report. | **Source** [Session tests](tests/HistoryTest.java) cover stale results, modal coverage and eviction. **Gap** Verify death, victory, no samples and backgrounding at the final tick yield at most one record per run. |

## Local pages, overlays and Back

A local action can redraw the Android panel without changing the Unity scene. The reference dispatches through Library, Polish, Journal and Touch before queuing a game command. Touch.set clears the local page, remap source and section on a mode or tab change. A revision or mode change cancels pending confirmations. Library.set additionally closes comparison and local pages on a new set of offers.

| Local destination | What the reference preserves or clears | OpenDS baseline and check |
| --- | --- | --- |
| 79 Remap | Two selections swap bindings. Reset clears the pending source. | **Gap** Switch devices while holding a remapped key. Release must reach the original owner. |
| 501 Lower display | Orientation, handedness and dimming are stored. Switching sides rebuilds bounds and cancels old gestures. | **Partial** Verify a held zoom control cannot become Pause when the rail moves. |
| 718 Markers | Category filters and closest-target selection are distinct. A valid selection recenters and can leave Run. | **Partial** Verify no-match handling, missing samples and preserving manual stops when changing filters. |
| 750 Compare | A local toggle holds two choices. Closing Compare precedes canceling Banish. | **Duo** Back order tested. Check a reroll arriving between pointer down and up. |
| 760 Run details | Return goes to Runs on the page containing that record. | **Partial** Current history has a record view. Check Back from a comparison on the last page. |
| 850 Quick settings | Performance, display light and haptics are local. Suspend backgrounds the activity separately. | **Gap** Verify lower-only brightness restores the system value and the profile changes actual workload. |
| 860 Route | Stops, selection and zoom preferences survive local navigation. | **Duo** Three stops and route ordering. Check interrupted gestures, a vanished pin and re-entry after a stage change. |
| 880 Runs | Select history, favorites or comparisons. A run detail has its own return path. | **Partial** OpenDS has history and one pinned snapshot. Check title access to the full list, favorites and rollover. |
| 881 Items | Opening the catalog saves the originating local page. Selecting a plan slot resets the selected row and page. | **Partial** One plan at baseline. Check returning to the correct parent and retaining plans independently of the current run. |
| 882 Build | Inspect equipment, stats and banished items from an offer. | **Gap** Return to the same offer only while its revision is valid. Never spend, take or dismiss while inspecting. |
| Confirmations | Trade actions 72–74 require matching presses. Mods 814 separately confirms leaving for the launcher. | **Replay** Unlock Buy and change selection. **Gap** Lose the display or hide the window between presses. The next press must only arm a fresh confirmation. |

## Input and display regression checks

1. **Drawing and input.** Bonk.Panel.controlsReady requires a nonzero drawn scene matching the deck, current profile and valid controls. A mode change clears the shown state and queued command and cancels touch. OpenDS must wait for the matching drawn offer or setup details before hiding upper controls. Test missing icons independently of missing action data.
2. **Focus and repeat.** Bonk.key pairs down and up by device and key. Only previously consumed D-pad repeats navigate. Polish.stick gives the hat priority over the left stick, gates movement until neutral after transitions and uses a 365 ms initial delay followed by 150 ms repeats. Test two controllers, opening a page with a held direction, changing the active page before release and pressing A while scrolling. The reference toggles pad focus with Select. OpenDS uses a Select chord for map shortcuts. Ordinary movement during play must remain available to the game.
3. **Fallback focus.** Polish.settle defers fallback for up to 700 ms if the intended first offer or reward target is missing. This does not delay every press. Polish.away cancels Banish, can leave a merchant with a live Leave action, or focuses a fallback without activating it. At baseline OpenDS could focus an unrelated utility when all cards were disabled. Exercise an unavailable first card, no affordable cards and a newly enabled first card. Never let held confirm spend a charge.
4. **Local Back.** Check the complete dispatch path through OpenBonkGameActivity, OpenDsHost.controller and OpenDsPages.control. At baseline, plain B could miss a detail page handler because the host required Select first. Check Plan, Quest progress, a selected historical run, markers, roster and pending transactions individually. Only one layer should close per press. Verify touchscreen Back, physical B and system Back separately.
5. **Touch takeover.** Bonk.Panel.onTouchEvent releases pad focus and stops panning on touch down. A second pointer cancels a pending map hit. Touch cancellation resets pan, pinch and hit state. Test moving between controls, leaving the circular map, interrupted long press, two-finger zoom and a controller press during a tap. Neither press may invoke a replacement action.
6. **Lifecycle.** Bonk.requestPause marks map, Run and an in-run journal for safe return. A title journal and offers do not enter that path. Bonk.pause saves the latest run observation when available. OpenDS already calls PauseUi.Pause from PauseHandler.OnApplicationPause on background. A DualKit reservation or focus loss while Android remains resumed is a different event. Test both. Do not trigger a second pause or resume when a keyboard temporarily owns the bottom screen.
7. **Restoration.** On interruption, clear pending actions and restore upper content before waiting for another lower draw. Resume with a fresh revision, discard late details and image callbacks from an older presentation, then restore only compatible route and run state. Test the same scene after a short takeover as well as entering a different run while the bottom display is unavailable.

## Changes to verify against the baseline

The following changes are visible in the implementation. Their presence alone does not close the hardware checks above.

| Earlier risk | New safeguard | Repeatable failure test |
| --- | --- | --- |
| A concealed or missing map suppressed an active decision. | The panel can remain available for a modal, pause or encounter without terrain. | Remove the camera during an offer, then close the offer. The map must remain unavailable until its source is valid. |
| Two consecutive encounters could reuse identical controls. | The game retires prior choices on both encounter boundaries. | Queue the same reward twice and deliver the first token after the second window opens. No action should execute. |
| An opening chest could expose incomplete actions. | Typed Open, Take, Banish and Leave controls distinguish the phases. The game checks coverage again before hiding its controls. | Supply mixed Open and Take, no buttons, a missing item, then a full reward. Only the coherent snapshots may take over. |
| A held key could change owner or trigger a second action. | The host checks the original controller and key before dispatching repeats. B can return from a detail request without Select. | Hold a direction before a page opens. Press and hold A through a reward change, then B on quest details. Check that Unity sees no orphan release or leaked Back. |
| An unaffordable card could steer initial focus onto a paid tool. | Initial offer focus searches eligible cards on the current page. | Disable every card with Reroll available. The first A must not spend anything. |
| An old purchase could survive a hidden window. | Losing window visibility clears confirmation and schedules a redraw. | Arm Buy, hide without detaching and show again. Confirm must be absent and the next Buy must only arm. |

## Evidence and reproducibility

The private Android input was `classes6.dex`, SHA-256 `d18783e84aa370afc67a805a454fb7ce27eee826e35bce34b467c16dea2ebeee`. These are file offsets in that DEX, unrelated to ELF offsets or Android action numbers. Use the SDK's `dexdump -d` on that file to verify ambiguous JADX branches.

- **Row freshness.** In Bonk.Panel.update at `0x11e20–0x11e46`, equal revisions jump to reuse cached data. A changed revision fetches rows. The wrappers at `0x12620` and `0x1263c` establish the identities of version and rows. JADX's expression at Bonk.java 799–800 reverses this condition. The DEX branch takes precedence.
- **Mode change.** The panel calls Library.set at `0x121ce`, compares the incoming mode at `0x121e0`, and on change clears shown state and the command at `0x12234–0x1223c` before canceling touch at `0x12272`. Bonk.Panel.controlsReady begins at `0xf8f4`.
- **Pad ownership.** Polish.press at `0x1ffcc` distinguishes Select while another page owns input. Y opens quick settings on the pause root at `0x2006c–0x20074` and Route on a focused map at `0x200a0–0x200a8`. Remaining focus and Back behavior can be checked in Polish.owns, settle, stick and away. Decompiled branches with warnings still require individual checks before relying on their exact precedence.
- **Local dispatch.** Recheck Bonk.Panel.submit, Library.intercept, Polish.intercept, Journal.intercept and Touch.intercept in that order. A visible button or a locally consumed command alone proves no game-side effect.

This is a source comparison with selected bytecode checks. It does not establish exhaustive branch coverage. The [Arch replay](preview/README.md) and the [device verification record](VERIFICATION.md) distinguish fixtures from game actions. Test missing outcomes against a disposable profile, with score submission and cloud writes disabled.
