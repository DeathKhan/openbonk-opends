# Lower display native behavior

This is a static audit of the earlier Bonk Duo Android build, package
`dev.duos.openbonk`, version `0.1.45-beta` (47). The ARM64 `libthor.so`
inside the APK and the separately inspected binary both have SHA-256
`c391be041355ba1b2773f9110942016926e70aa132c034355bf1f72a4ba914ed`.
The matching `classes6.dex` provides the Android consumers. This describes
observable contracts for independent implementation. No device, game
session or benchmark was used. [Panel behavior](REFERENCE-PANEL.md)
covers the Android side in more detail.

Method names below identify evidence in this one build. Addresses are
the native export offsets in that binary. The data formats here describe
the reference. OpenDS can use its own internal types.

## Scene and command exchange

`Bonk.scene` (0x355e0) accepts a command, previous mode, enabled flag,
row revision, time, performance profile, UI sound and an additional flag.
It checks the previous mode against the last published mode and the row
revision against the current revision. Either mismatch clears the command
before `nextScene` handles it. A stale map revision has special handling
to retain map context. A failure calls the fallback path and returns zero.

- The low byte is the mode. The panel identifies 0 as dark, 1 as title,
  2 as map, 3 as pause, 4 as options, 5 as inspect, 6 as offers,
  7 as inventory, 8 as run, 9 as setup, 10 as reward, 12 as journal
  and 13 as report. The Java constant for the tab **command** is 11.
- Bits 9–11 encode the active tab plus one. Zero decodes to -1.
  The panel also reads bits 16–23. Their meaning is not established here.
- UI sound value 1 asks the game to play its button-enter sound. Other
  nonzero values request button-select. The `pressUi` helper obtains
  a game button and invokes its click event. `activeTab`, `selectOptionsTab`,
  `usable` and `focusButton` support the options flow. A matching visual
  highlight alone does not demonstrate that the game's action ran.
- `publish` compares the length and text of the live string array before
  changing its revision. `Bonk.version` (0x31360) exposes this revision.
  A motionless screen can continue to receive render updates while the
  row revision stays constant.

**Test.** Queue a selection while an offer is visible, replace the offer,
then deliver that selection. The replacement must remain unselected.
Repeat with the original offer and the correct revision. Verify the
game changes once and the new sheet reflects that change.

## Image and camera exchange

`Bonk.render` (0x419b8) has distinct map and inspection paths. The panel
supplies a bitmap and a 12-float output buffer. Its map target is a
512 × 512 ARGB bitmap. Inspection has a separate aspect-preserving target
432 pixels high. The panel swaps a successful capture into the visible
buffer. A return of zero does not supply a new frame.

| Slots | Meaning confirmed by the native writer and Deck.Chart.frame |
| --- | --- |
| 0, 1 | Map center in world X, Z |
| 2, 3 | Camera right vector projected onto X, Z |
| 4 | Orthographic half-span. The chart multiplies it by two. |
| 5, 6 | High and low 16-bit halves of the camera identity |
| 7, 8 | Player offsets in normalized image space. Add 0.5 to each for the on-map point. |
| 9 | Compass rotation in degrees. The panel turns the ring through the negative angle. |
| 10 | Jam overlay strength |
| 11 | Jammed state, true when positive |

A camera identity change clears the marker, restores the preferred zoom
step and recenters. The eight requested size multipliers in `Deck.Chart`
are 3, 2.14, 1.55, 1.2, 1, 0.74, 0.6 and 0.48. The neutral step is the
fifth. In the steady-state update, native zoom travels 25.5% of the
remaining difference per update and snaps when the residual is below
0.003. This is per update, so wall-clock settling time depends on cadence.

The neutral, unpanned, rotating map can use `mirror` to reuse the game's
minimap camera. The alternate path releases the mirror, coordinates
the player arrow and uses `mapImage` for the requested pose, zoom and
north setting. It copies camera settings, disables HDR and MSAA on the
capture camera, sets its target and explicitly renders. The renderer
reads the game's map bounds and minimap border. `readPixels` can delegate
to a companion native pixel reader. Static inspection does not measure
readback latency, frame rate or final color transfer.

The game view, fog test, jam overlay and decorative border are separate
inputs. `Bonk.clouds` (0x458a8) supplies jam imagery. Android composes
the captured map, permitted overlays and rotating border, then places
upright compass letters. The camera image alone is an incomplete
reference for the finished lower display. A desktop comparison should
show the same map pose on both sides and be able to isolate the camera
layer from the ring and the independently rendered letters.

## Exploration and map queries

`Bonk.render` reads `FullMap.worldSize`, `visitedCords` and the map
instance identity. The explored field has 64 × 64 cells. Changes of map
identity or extent and a regression of visited coverage can reset it.
The render path calls `Fog.open` for visited cells and the current player
cell. The ARM64 body of `Fog.open` (0x555d0, length 0x17c) shows that
each source cell is processed once. It stamps a circle clipped to the
grid. The radius in cells is 110 divided by the world extent, multiplied
by 64, then rounded upward. For points inside the circle, the drop is
`(distance / radius)⁵`, with Euclidean distance measured in cells.
If the drop is below 0.01 the new strength is 1. Otherwise it is 1
minus the drop. Overlaps keep the greater strength, so opening a second
cell cannot darken the first.

**Test.** For a 1,760-unit world, the radius is four cells. At distances
0, 1, 2, 3 and 4 cells the strengths are 1, 1, 0.96875, 0.7626953125
and 0. Open the same source twice, then a neighboring one. The first
repeat leaves the field unchanged. The neighbor can increase values
near the original rim.

`Bonk.explored` (0x45a74) accepts world X and Z. Without positive world
extent it returns true. With an extent, each axis is divided by the
extent and shifted by 0.5. Coordinates outside the closed unit square
are rejected. The two normalized coordinates are multiplied by 64 and
shifted by -0.5 to sample at cell centers. The sampler interpolates the
four neighboring values with border clamping. A result **strictly
greater than 0.35** is explored.

**Test.** Provide an isolated test field with adjacent cells valued 1
and 0. At 60% and 70% of the distance from the first center to the
second, the samples are 0.40 and 0.30. The first point is visible and
the second hidden. Also test the corners, just outside the world,
missing extent and a new map with equal dimensions.

`Bonk.landmark` (0x450b0) is a proximity query in world coordinates
with a search radius. It searches active interactables and can return
a descriptive label with a gold price. It distinguishes more objects
than the bulk survey, including coffins, microwaves and individual
shrine variants. An object can have a descriptive hit target without
requiring its own radar category.

## Enemy and landmark surveys

`Bonk.survey` (0x3136c) accepts independent enemy and landmark requests.
Its float records are triples of type, world X and world Z. The first
triple establishes the player position. `Journal.radar` starts reading
targets at float index 3.

| Type | Source |
| --- | --- |
| -1 | Player transform |
| 0 | Enemy center from the live enemy collection |
| 1 | Chest |
| 2 | Shrine family, including charge shrines |
| 3 | Merchant, identified in the game as Shady Guy |
| 4 | Boss spawner |
| 5 | Portal, including the final portal |

The survey checks minimap icon state for chests, shrines and boss
spawners. The merchant branch checks completion and includes an unfinished
merchant within 35 world units of the player. The output drops nonfinite
landmark positions. Android applies exploration and layer settings and
can select the closest candidate in a category.

The heat layer projects enemies into a 12 × 12 grid within the image.
A cell's opacity byte is 24 plus 11 per enemy, capped at 117, and the
spot radius is 5.9% of the map width. Nearby threat direction uses eight
sectors. The distance cutoff is strictly below 18 world units from the
**map center**. Angular bins use the projected **player position**.
Panning separates those origins and is a useful test of the distinction.

The panel sets separate deadlines for enemy samples (250 ms, or 440 ms
when the scene's high byte reaches 180), landmark samples (1,250 ms) and
summary samples (975 ms). These are scheduling constants. The exact
refresh pattern during mode changes, jamming and frame drops needs a
capture because some recovered Java branches are ambiguous.

## Boss bars and live notes

The `nextScene` boss path inspects target-of-interest UI entries, enemy
objects, visibility and the game's HP bar. The six fields consumed by
`Pages.bosses` are the boss row tag, display name, HP text, visible armor
text, a comma-separated display payload, and HP fill in thousandths.
The display payload contains bloodmark and poison ratios in thousandths,
the bar color and an optional note. The panel fills to the HP fraction
and draws the two effect segments backward from that edge, clipping
them at the bar's start. The segments are measured against total bar
width. Capture a low-HP boss with both effects to check their order and
clipping. More than one visible target can contribute a row.

The native special-attack branch checks `isAttacking` and calculates
`attackOverAtTime − currentAttack.endLag − MyTime.time`. Only positive
remaining time produces an attack countdown. A debuff path converts
`ticksLeft` to seconds by dividing by two. Both use game state, so pause
and resume are distinct cases from a wall-clock countdown.

**Test.** With attack end at 24 seconds, lag of 1.5 seconds and game time
of 20 seconds, the remaining interval is 2.5 seconds. At 22.5 seconds
the note should disappear. Seven remaining ticks represent 3.5 seconds
before display rounding. Verify with a paused game clock.

## Run snapshots

`Bonk.rows`, `Bonk.summary`, `Bonk.equipment` and `Bonk.catalog` expose
separate arrays. `runSheet` collects map and challenge data, gear,
damage sources and active effects. The live sheet and run summary use
six-string records. Interpret each record by its tag. Its last field
can hold a category or a numeric value depending on the type.

- Run header slots 0–3 carry result or state, kills, gold and elapsed
  whole seconds. Slot 5 contributes to matching comparable saved runs.
- A `dmg` record contributes slot 2 to the cumulative damage total.
  `Journal.sample` divides the change in total by the change in elapsed
  seconds only when time advances. A decrease in time or cumulative
  damage resets the history. The first sample establishes the baseline.
- A `gear` record carries the name in slot 1 and a level or quantity
  on the first line of slot 3. Category 2 denotes a quantity.
- The panel saves eligible progress at 30-second intervals and on
  transitions into pause and report. It takes copies of the current
  rows and damage bins. Returning to the title clears the live sample,
  threats and landmarks.

**Test.** Sample damage totals 100, 130 and 190 at elapsed seconds
10, 10 and 13. The duplicate timestamp must not add a bin. The next
bin should read 30 damage per second. Regress the timer to zero and
verify that the next run starts with an empty history.

## Remaining checks on a running game

A side-by-side capture should include the same camera pose, a pan near
a world edge, a newly explored boundary, an active jammer, two bosses,
pause and a stage change. Record camera identity and zoom alongside
each comparison. The priority among simultaneous boss notes, readback
color handling and timing under load remain open.
No static match establishes full visual or performance parity.
