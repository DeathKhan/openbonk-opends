# Reference panel behavior

How did the earlier Bonk Duo app turn a game event into a second-screen interaction? This is a guide for reproducing and testing that behavior in OpenDS. See [current coverage and build identifiers](PARITY.md) for the differences that matter during play and [device checks](VERIFICATION.md) for live results.

## How to read the evidence

- **Replay** means the Android renderer from 0.1.45-beta drew a screen in the [Arch comparison](preview/panel.py) with local responses to its game calls. The map comparison uses the same Forest image for both views. A rendered button proves that the control exists. Testing its effect requires the game.
- **Android** means the behavior is visible in the earlier app’s class tables, call sites, layout, drawing, input or persistence logic. All sections below use that evidence unless marked otherwise. Class and method names identify where to recheck an observation. Numbers identify internal states of that build and may change across releases.
- **Inferred** values include the camera basis, crowd count and timing targets discussed below. The Android view reveals how values are consumed. It cannot establish when the game produces them, whether a command succeeds or how the engine renders the map. In particular, the recovered control flow in Bonk.Panel.update contains duplicated and contradictory branches. Use the data consumers and a fresh capture to settle uncertain cases.

The reference app and its resources are local comparison inputs. OpenDS has its own display host, game bridge and UI. No extracted source, binary or art from the earlier package belongs in a player build.

## Who owns the screen

1. **Boot and foreground activity.** Boot handles the launch cover and entry to the launcher. Bonk.watch and attach follow the foreground activity, focus, screen state and a pending owner. A finishing activity or an invalid display cannot own the panel. While waiting for a usable display the host can retry at roughly one-second intervals.
2. **Second display.** Bonk looks for an active Android presentation display distinct from the host’s display. The earlier DuoPanel.name helper recognizes a nonzero display named Built-in Screen#2 with a specific flag pattern. That assumption is device-specific. OpenDS should keep its [display discovery](android/OpenDsDisplayFinder.java) and [busy-screen handling](android/OpenDsHost.java) when matching the panel.
3. **Presentation and layout.** The Android Presentation holds a single Bonk.Panel view. Deck owns the map chart, physical layout, primary hit regions and cadence. Pages draws records and controls. Touch adds preferences and remapping, Journal adds run tracking and radar, Polish adds focus and routes, and Library adds the catalog, plans and history. PanelCache reuses measurements, strings, colors and drawing geometry. A size or handedness change rebuilds the hit regions and cancels obsolete presses.
4. **Frame and command cycle.** A game tick takes a pending command and feedback request, checks the returned scene and refreshes the relevant rows, images and surveys. Android builds the visible targets as it draws. Bonk.Panel.controlsReady checks that the displayed scene and confirmation state match the active controls. Changing scene, page or content can invalidate a touch or clear a pending confirmation. Replaying a held confirm across an offer change is a particularly important failure case.
5. **Interruption.** Losing the foreground, turning off the display or dismissing the presentation can request a pause for active play. The host cancels touches and retains a PausedPanel with camera identity, waypoint, route and run observations for a return to the same session. The logbook can save a separate record. An in-memory snapshot does not establish recovery after process death. Test display removal, sleep, backgrounding and process restart independently.

## Game scenes

Deck names 14 scene values. The table follows the Android drawing and input paths through Bonk.Panel, Pages, Touch, Journal, Polish and Library. A game scene can have several local pages layered over it.

| ID | Scene | What the player sees and can do | OpenDS comparison |
| --- | --- | --- | --- |
| 0 | Dark | Clear the panel, stop accepting prior controls and await a scene. | Check startup, scene loading and loss of the map source. |
| 1 | Title · replay | Quick quests and shortcuts for quests, previous runs, items, mods and updates. History availability depends on saved records. Mods asks before leaving for the launcher. | Compare an empty profile with a returning player and verify which shortcuts work offline. |
| 2 | Map · replay | Live map with zoom in, pause and zoom out beside it. Route and Run open different views. A selected target can remain visible beyond the rim. | Compare the same frame and heading first. Then test follow, zoom, radar and camera bounds live. |
| 3 | Pause · replay | Resume, display, audio, controls, saves and leave-game actions. A second row reaches inventory, quick settings, map inspection, restart and suspend. Confirmation changes the available actions. | Check the actual destination and return path of each control with a disposable run. |
| 4 | Options | Game, display, controls, audio, effects and other tabs. Rows include stepped values, sliders and links to other screens. A stock game interface can handle options outside the panel. | Compare persistence and the value shown on the upper screen after each change. |
| 5 | Inspect | A paused map has separate zoom, default-scale and center controls. | Verify that inspecting the map leaves the run paused and returns to the right menu. |
| 6 | Offers | Upgrade or merchant choices, unavailable states, banish, comparisons, gear context, synergy and plan hints. The player can inspect the build before choosing. | Compare both the displayed values and what was taken, spent or banished. |
| 7 | Inventory | A paged list shows up to ten entries, selected-item details and count or level. | Check an empty inventory, duplicate items, another page and returning to pause. |
| 8 | Run | Equipment, damage, buffs, DPS and quest information with links to layout or map. Selection and comparison change the details shown. | Compare live stat changes, the selected gear and return to the run. |
| 9 | Setup | Character, ability or perk selection, locked or purchasable states, confirmations and a separate world and tier selector. Stage records and allowed directions depend on the supplied data. | Verify a locked hero, a purchase, a tier boundary and starting the selected world. |
| 10 | Reward | A chest can first offer Open, then one or more choices in one or two columns. Unavailable actions lose their target. | Check that the opening press cannot also take an item. |
| 11 | Sizes | Up to ten resolution choices in two columns, with the current value and a return action. | Verify the game’s actual output size after changing it and reopening options. |
| 12 | Journal | Up to four quest entries per page. Progress, completion, tracking and imported Steam history affect the view. | Compare incomplete, completed and tracked objectives across launches. |
| 13 | Report | Victory or defeat, gear, damage, timeline and previous-run comparisons. | Check death, victory and interruption for duplicate or missing records. |

## What moves between displays

The checks below pair the 0.1.45-beta Android view with its ARM64 implementation. The comparison library’s SHA-256 is `c391be041355ba1b2773f9110942016926e70aa132c034355bf1f72a4ba914ed`. Offsets refer to that binary only. They identify places to recheck behavior, and OpenDS does not call these addresses. An action number here belongs to the earlier build. OpenDS uses its own [snapshot identifiers](unity/OpenDsChoices.cs).

**Dispatch.** The scene entry at `0x355e0` compares the previous mode and row revision before passing input to `nextScene` at `0x35ebc`. The setup reader at `0x4742c` checks the selected Unlocks footer, shop, map setup and character details in that order. A usable setup can take precedence over the ordinary title. A focused item without a Buy action still has a detail view. The restore paths at `0x52028` and `0x3595c` are as important to test as the hide path at `0x54644`.

| Screen | Reference evidence | Test that distinguishes the behavior |
| --- | --- | --- |
| Title | The native title reads active quick quests and a final home record. Bonk.Panel, Journal.title and Library.home draw a camera backdrop, up to four objectives and a shortcut row. Quests opens the journal (31), Runs needs history (880), Items opens the guide (881), Mods asks before leaving (814), and Updates opens the updater (884). | Check both an empty profile and one with objectives. Play belongs to the upper menu in the reference. OpenDS keeps an extra touch launcher below, with a framed Play button. Its title layout and shortcuts differ. |
| Character selection | The comparisons at `0x48a58`, `0x48ae8` and `0x48f94` distinguish browsing (70 and 71) from confirming (80). The upper grid, rank, cosmetics and confirmation stay in place. The description or requirements and the weapon and passive groups move. | Hover a locked tile while the previous playable hero is still selected for a run. Only the hovered hero’s details may appear. Confirm must be absent for that locked hero. OpenDS also lets the player browse a roster below. |
| Unlocks | The footer uses its selected entry and visible name, with either a description or requirement rows and progress. The buy area has a separate visibility check. Action 74 at `0x48338` checks that area again before delegating to the game. | Inspect a locked item, an owned item and a different category. No browse action can spend silver. A clue that the game reveals here can still be hidden in character selection. |
| Shop | The trade branches at `0x48c24` and `0x48c94` check Buy (72) and Refund (73) separately. Touch.choice and Touch.intercept require a second press for 72–74. A changed row revision or Back discards the pending action. | Arm a purchase, change the item or its cost and press again. An old confirmation cannot authorize a new purchase. The same rule applies to a refund. |
| Stage | Directions 81–84 are individually enabled. Action 85 at `0x485f0` uses the game’s Confirm control. The map specifications can move independently of the selector. | At the first and last tier, compare the active arrows with the run configuration. Viewing a requirement must leave the stage unchanged. |
| Level up and merchant | In mode 6 the native reader checks the active picker and up to four rows. It finds a common ancestor of the title and offers that excludes the inventory. It handles the upper selection arrow separately. Pages exposes Game UI (18). | Wait for the matching controls to draw below before hiding the upper picker. Keep inventory and stats above. Replace the panel with another app, then return and check the same offers. An unaffordable item must never submit. |
| Banish | Mode 6 distinguishes entering and leaving Banish (112), and verifies the current card before selecting it. The chest in mode 10 uses a separate direct action. | Change modes while comparing two items. Only eligible cards can be banished. Back exits Compare first. Cancel preserves the cards. After using a charge, check both the next price and the game balance. A chest button must never arm an upgrade picker. |

**Limits of this comparison.** A renderer replay verifies layout and local input. It cannot establish what the running game charged, whether the upper view was restored, or what a different profile may reveal. The [hardware log](VERIFICATION.md) identifies the actions tested in the player. The [coverage table](PARITY.md) tracks open differences, including settings, camera behavior and history. The reference package remains an optional private comparison input.

### Local pages and return paths

These are Android destinations. Opening one can leave the current game scene unchanged. Touch.set resets local navigation on a scene or tab change. The page-specific interceptors decide whether a press can be handled locally or must reach the game.

| Destination | Entry and exit | State to preserve |
| --- | --- | --- |
| Button mapping (79) | Choose a pair of buttons to swap or reset the mapping. Back leaves mapping. | Active mapping and an unambiguous first selection. |
| Lower screen (501) | Open from quick settings or run layout. Change orientation, tool side, dimming, color, density, marker options or resolution policy. | Saved display preferences and corrected hit regions after the tool rail moves. |
| Markers (718) | Open from layout or route. Toggle categories, density, size and automatic clearing. | The selected waypoint, route and layer choices. |
| Last run or details (760) | Select a record, then return to the runs list. | Selected record and comparison context, independent of the live run. |
| Quick settings (850) | Pause shortcut or layout entry. Adjust performance, light, haptics and lower-screen preferences. | Current game pause state and active profile. |
| Route (860) · replay | Add or remove the selected stop, reorder, choose zoom policy, choose the next or a numbered stop, open markers or return to the map. | Active destination, names, coordinates and order. With no pin, the panel explains how to place one. |
| Runs (880) | Open from the title when records exist. Select a run to inspect it. | Record selection and available history. |
| Items (881) | Open the guide from the title, a run or another page. Back can restore the recorded origin. | Guide tab, page, filter, selection and active plan. |
| Build (882) | Inspect current gear while considering an offer. | Original choice and comparison context, subject to revalidation if the offer changed. |

Offer comparison is also a local toggle. Closing it reveals the original offers. A Back action can unwind an overlay, return from a game scene, or release controller focus. OpenDS should test each path with both touch and hardware Back.

## Map, compass and navigation

**Replay.** In the paired Forest image the terrain, blue player arrow, chest sprites and colored drops are already in the frame. The earlier Android renderer draws the surrounding ring and four letter images separately. OpenDS keeps its own rendered letters and gold north cue by design. The paired [art checks](PARITY.md#map-and-panel-artwork) document which rim and button textures match the player’s game export.

**Android.** Bonk.Panel.drawMap clips the map image, places survey and route information relative to the camera, applies interference when supplied, then composes the border, compass and controls. The letter positions move with heading while the letters remain readable. Map interference and a blocked map have distinct fields. A blocked map must reject new pins. The visible selected marker can be clamped to the edge. Test both handed layouts and a marker passing under a cardinal.

| Gesture | Reference response |
| --- | --- |
| Tap within the map | Convert to world coordinates, check usable image and exploration data, and resolve a nearby landmark when available. A valid terrain point can also be a free pin. Outside, blocked and unusable regions reject placement. |
| Tap a current pin or the player | Within about 7.5% of the map width of the pin, clear it. Within about 5% of the player, restore the centered view. |
| Double-tap | A second tap within 320 ms and about 7% of the map width restores the pre-tap waypoint and recenters. The first tap must not leave a stray new pin. |
| Drag | Movement beyond about 2.3% of map width cancels the tap. Pan in camera-relative coordinates and constrain the result to the map. |
| Pinch | Begin with two contacts in the map. Change the zoom step, suppress accidental tap completion and save the preferred zoom when the interaction ends. Additional contacts must not create a waypoint. |
| Recenter or change camera | Restore following. A new camera identity clears the previous marked position and restores preferred zoom. Verify a stage transition separately from temporarily losing a frame. |

Deck.Chart uses eight radius multipliers, from widest to closest, of 3, 2.14, 1.55, 1.2, 1, 0.74, 0.6 and 0.48. The default is the fifth step. Automatic boss zoom can widen the view by two steps. The displayed scale and saved preference need separate checks after leaving combat.

**Route and radar.** Itinerary and Polish maintain up to six stops, treating points within roughly two world units as duplicates. Shortest route starts at the player and has no return leg. The current pin can select an existing stop. Automatic clearing is selective. A supported chest, shrine or altar must have been observed nearby before repeated misses can remove it. The matching radius is approximately five units and the player must remain within approximately sixteen units for two misses. A distant scan resets that evidence. Arbitrary terrain pins have no object whose disappearance proves completion.

Journal groups enemies, chests, shrines, merchants, boss altars and portals separately. The view can show nearby targets, distances, directional concentration, density and boss information. Seeing a shrine icon in the base image says nothing about whether these survey layers are working. Test a hidden category with and without an embedded sprite.

## Input and feedback

- **Touch ownership.** A button uses a captured press and release. Leaving a target, canceling, adding another pointer or invalidating the page can suppress activation. A touch returns navigation to touch mode. Sliders preview the drag, then commit a normalized value on release. Stepped options have distinct previous and next actions.
- **Controller ownership.** Select toggles lower-screen focus in normal map play. Pause, local pages and some decision screens can already own navigation. Bonk.key tracks the physical device and code through release so a changed mapping cannot strand a key. Repeats are reserved for directional navigation. A consumed press needs a consumed release.
- **Selection and back.** D-pad movement uses the geometry of currently enabled controls. A, Enter or center confirms, with a configurable A/B convention. B, Escape, Back and sometimes Start leave the current context. Some newly opened choice screens delay initial focus for about 700 ms. Avoid treating this as a guarantee against every accidental purchase.
- **Map controls.** In map focus, Y opens Route, X marks the center, L3 recenters, R3 cycles stops and Start requests pause. Y in pause opens quick settings. L1 and R1 zoom out and in, change pages where available or adjust a slider by 50 on a 0–1000 scale.
- **Sticks.** Polish prefers hat axes for direction, then uses the primary stick. The other stick can pan the map. A neutral check around 0.2 guards screen transitions. The directional repeat path uses roughly 365 ms before repeating and 150 ms thereafter. Test held diagonals, initial neutral and a second controller independently.
- **Remapping.** The panel can exchange A, B, X, Y, L1, R1, L3 and R3 in pairs and restore defaults. Compare this with the separate game control options. Sound and touch vibration have distinct paths.

The OpenDS [host](android/OpenDsHost.java) and [focus logic](android/OpenDsPanelFocus.java) use a Select modifier. [Per-device button state](android/OpenDsPadState.java) keeps captured releases paired even if Select is released first. Check normal gameplay input, simultaneous controllers and releases before changing that convention.

## Display, performance and persistence

| Group | Reference behavior and limits |
| --- | --- |
| Lower-screen appearance | Camera-up or north-up, left or right tools, optional 60-second dimming, classic or hero colors, compact or large lists. Light follows the system or uses a percentage in 10-point steps. |
| Map preferences | Saved zoom, auto or manual boss zoom, category visibility, directional density, three marker sizes and automatic clearing. Preferences can persist independently of the current camera. |
| Performance | The UI labels Quality as fixed resolution and Balanced as adaptive. Eco 60 advertises 720p at 60 FPS with a 20 Hz map. Battery advertises 720p at 30 FPS with a 15 Hz map. These are profile descriptions. Actual delivery and battery life require device measurements. |
| Scheduling | Deck.Cadence samples frame health in approximately 1.2-second windows with different thresholds for falling below 56 and recovering to 59. Crowd counts around 150 and above 245 affect update spacing. Bonk.Panel schedules enemy checks at roughly 250 or 440 ms around a count of 180 and point checks around 1.25 s. A scene transition or suppressed layer can change the observed rate. |
| Guide and plans | Library separates catalog information, current equipment, ownership, banishes, synergy and planned selections. There are three selectable plan slots. A plan can inform an offer without purchasing it. |
| Quests and history | Journal stores the tracked objective. RunRecord and Logbook retain records, comparisons, gear changes, boss events, kill and damage milestones and best results by hero and stage. The relevant limits include 20 runs, eight favorites and up to 420 timeline entries. Check eviction and persistence separately. |

## Data crossing the game boundary

The [earlier entry-point review](VERIFICATION.md#how-the-earlier-library-informed-opends) lists 12 native calls. The Android consumers supply the following evidence for fixtures. These observations describe private data in the earlier build. OpenDS can use its own wire format.

| Calls | What the Android view expects |
| --- | --- |
| scene | Takes a pending action, previous state, timing, operating profile, sound request and activity flags. The result’s low byte selects the scene. Bits 9–11 select a tab after subtracting one. The upper byte is used like a crowd count. The precise meaning and lifetime of the other flags need native or live confirmation. |
| version, rows | A revision identifies changed page data. Pages reads a flat sequence of six strings per record. Typical positions hold a kind, title, detail or value, context or choices, icon and numeric value or flags. Meaning varies by page. An offer can be unavailable or banishable. Setup uses different numeric fields. Validate the mode and row identity before submitting. |
| catalog, equipment | Separate datasets support the guide, current build, ownership, counts and contextual advice. An absent dataset must leave unrelated gameplay controls usable. |
| summary | A six-field header is followed by groups for gear, damage and buffs. Consumers use the first field for result context, the fourth for elapsed time and the sixth for hero artwork. The logbook derives changes by sampling successive summaries. |
| render | The caller provides a destination bitmap, scene, twelve pose values, zoom, elapsed time, pan and north-up choice. Deck.Chart reads pose slots 0–1 as center X/Z, 2–3 as a right vector, 4 as half span, 5–6 as halves of a camera ID, 7–8 as player offsets from the center, 9 as ring heading, 10 as interference strength and 11 as a blocked flag. Publish image and pose together on success. |
| survey | Separate requests gather threats and points. The consumer reads a three-value header with player X/Z at offsets 1–2, then category and X/Z triples. Missing, empty and stale samples need distinct tests. |
| explored, landmark, clouds | The caller checks world visibility and resolves a nearby label when placing a pin. The clouds entry accepts a noise texture for interference. Terrain visibility uses a different path. The engine’s visibility rules and camera implementation cannot be inferred from a single image. |
| updateHome | The host checks whether a title-screen update prompt is appropriate. Polling can be slower without a panel. No update prompt should interrupt a run. |

## Launcher and surrounding app

Boot and ThorTools expose the launcher, mod management, profile import, saves, backups and update actions. DsUpdates and ReleaseOrder handle the earlier app’s update presentation and release ordering. SteamHistory contributes imported progress to the journal. Vault, CloudGuard and ClaimPolicy relate to save state and ownership decisions. This inventory covers the visible entry and return paths only. It does not describe account or security internals.

Keep the OpenDS launcher’s own update channel, manual file selection and DroidDeck import. Opening a game directory and changing a save are independent actions. Test launcher return, title prompts and backup recovery with a disposable profile before relying on them.

## Highest-value comparisons

1. **Still images on Arch.** Pair clean and jammed frames, multiple compass headings, a partially explored edge, adjacent chests and a route crossing the player. Vary only one input at a time. Keep the OpenDS letters when judging the rim.
2. **Interaction on Arch.** Replay a disappearing target, a blank terrain pin, a missed survey, an offer changing during a press and a slider interrupted by Back. Record the selected action and return page as well as the image. A fixture needs to supply the corresponding records for both panels.
3. **Live game on the Duo.** Verify game commands, pause and resume, camera changes, boss and storm transitions, occupancy of the lower display, controller release and persistence after restart. Measure frame times and power on hardware under the same workload.

The [OpenDS coverage table](PARITY.md) maps these checks to the current renderer, survey, choices, routes, history and launcher. A missing fixture, a missing UI affordance and a missing game signal require different fixes.
