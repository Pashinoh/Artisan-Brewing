# Changelog

All notable changes to Artisan Brewing are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). The normative behavioral contract lives in
[`openspec/specs/`](openspec/specs/); planned work lives in [`docs/ROADMAP.md`](docs/ROADMAP.md).

## [0.9.0] - 2026-12-11 — *Terroir & Mortar*

The release adds environmental traits to brewing: water provenance, cauldron environment, and prepared ingredients.

### Added

- **Rain water provenance.** A cauldron filled by a storm while open to the sky is tracked in memory;
  no file is written. A vessel carries `water_origin: rainwater` when it scoops from such a cauldron.
  The origin dies when plain water mixes in or resets when the cauldron empties.
- **Five terroir traits.** The traits are sampled once at recipe lock and frozen for the session.
  - `NETHER` — speed ×1.25, window ×0.75, +3 score and +0.15 potency for `ARTISAN` brews only
    (duration multiplier never above ×1.40)
  - `RAINWATER` — window ×1.25
  - `HIGH_ALTITUDE` — window ×1.25, at or above `terroir.high-altitude-y` (default 200)
  - `FULL_MOON` — +3 score
  - `THUNDERSTORM` — +3 score
  The two timing traits together never widen the window past ×1.35; the two quality traits together
  never add more than +5 score; no trait changes the tier of a brew.
- **Preparations.** `preparations.yml` declares preparations with their base material, kind
  (`crushed` or `dried`), and stations. A crushed preparation is shapeless at the Crafting Table and
  cut at the Stonecutter; a dried preparation cooks for 100 ticks at the Campfire or Smoker. Each
  prepared item carries the tag of its preparation (e.g., `WHEAT:crushed` for crushed wheat). Shipped
  preparations: `WHEAT:crushed` (Crafting Table, Stonecutter), `APPLE:dried` (Campfire, Smoker).
- **Recipe-book discovery.** On the first interaction with a valid brewing station, the plugin discovers
  all recipes with keys `artisanbrewing:prep_*` and `artisanbrewing:vessel_*` from the vanilla recipe
  book, once per player. The shipped recipe is `crushed_honey_tea` (WHEAT:crushed + HONEY_BOTTLE).
- **Session persistence v2.** `active-sessions.json` records the sampled environmental traits.
- **Configuration.** `terroir.high-altitude-y` (default 200) sets the height at which a cauldron counts
  as high altitude for the `HIGH_ALTITUDE` trait.

### Changed

- The project version is `0.9.0`; the artifact is `artisan-brewing-0.9.0.jar`.

## [0.8.5] - 2026-12-10 — *Sips, Scents & Vessels*

The stable release of *Sips, Scents & Vessels*: a vessel blends the brews it receives and carries
clean water, the aroma of a framed brew never floods the screen, and the two hands make exactly one
decision per click.

### Fixed

- The aroma motes and wisps carry the particle data of the recipe, so the color of the recipe shows on
  the particles, and the inspection no longer breaks the interaction.
- One click on a frame answers once: the answer comes from the frame change event alone, so the motes,
  the wisps, the cue, and the hint can never be answered twice for one click, and a frame that holds
  a vessel without a brew is left alone.
- A rapid click is answered once: the frame stays locked, but the motes, the wisps, the cue, and the
  hint wait 500 milliseconds before they answer again.
- The answer is visible: six motes of daylight and three wisps float 0.35 blocks in front of the frame,
  and the inspection is visual only, so it makes no sound.
- The answer never falls silent: the recipe is found without regard to case, and a recipe the registry
  does not know answers with a readable name and a warm amber color.
- The aroma hint reads `Aroma: <recipe> • <tier> • <heat>`.
- The aroma hint is never silent: a missing or an empty `aroma.hint` in the messages file of the
  server falls back to the packaged text and then to the built-in text.
- The hint owns the Action Bar for 1.5 seconds: it is sent while the HUD lock holds the line, so the
  status of a brewing station cannot overwrite it on the next tick.
- Rotation of a framed brew is cancelled at lowest priority, so the aroma cannot be turned to the
  wall, but a sneaking player can still rotate frames.
- Drinking an empty vessel is refused: the consume event is cancelled, the glass taps dull, and the
  Action Bar says that the vessel is empty.
- Pouring and decanting work with either hand holding the vessel, a bottle that was already partly
  drunk is refused, and a stack of glass bottles loses exactly one bottle to a decant instead of the
  whole stack.
- A vessel stores clean water taken from a water source, a waterlogged block, or an idle cauldron,
  and gives it back to an empty or an idle cauldron below level three. Drinking it puts a fire out and
  grants no effect. Decanting it into a plain glass bottle yields a vanilla water bottle.
- Water and brew never share a vessel: pouring a brew into a water vessel or scooping water into a
  brew vessel is refused with `feedback.vessel-water-mixed`.
- A refused pour or decant cancels the click, so the bottle that was refused is never drunk by the
  same click.
- One click moves liquid once: the off hand never pours and then decants what it just poured.
- The score of a vessel that receives another bottle is the weighted average of the two scores, cut
  down to the next lower whole number, so a rounding can never promote a brew to the high precision
  mark by accident. The potency bonus follows the blended score.
- The dose of a drink decides how long its effects last, so a vessel never hands out a stronger sip
  than the brew it holds.
- Two empty containers do nothing and say nothing.

### Changed

- A sip is one full dose: the effect time of a drink is stored as an undivided duration and is never
  divided or cut down, so no pour or decant ever weakens a brew.
- The pip count of a vessel is the capacity of its preset, so it never grows past the preset and
  never shrinks when a sip is taken.
- An empty vessel is a plain glass bottle with no effect, and a filled vessel is built from scratch,
  so a rebuilt vessel never carries an effect of the brew it replaces.
- The shipped presets are the carafe (at most 3 sips, 1 sip per poured bottle) and the traveler's
  flask (at most 6 sips, 1 sip per poured bottle).
- The brewing station refuses a vessel with an Action Bar hint that tells the player to bottle the
  brew first.
- A different quality dilutes a vessel to the weak tier when the recipe matches.
- The score of a harvest follows its tier band: a burnt or ruined brew has no score, a weak brew
  scores 40 to 69, and an artisan brew 70 to 100.
- The duration of an artisan brew follows its score, from 0.90 to 1.25 times the length of the recipe,
  without a gap. The high precision mark is only a mark now: it still names the brews that reach the
  threshold, but it never changes a duration.
- The duration of every effect of a vessel is the weighted average of the durations of the bottles it
  received, cut down, so a vessel that receives a weaker bottle ends up with a weaker dose.
- The `is_water` flag in the payload `ext` indicates when a vessel holds clean water.
- The project version is `0.8.5`; the artifact is `artisan-brewing-0.8.5.jar`.
- The build, the jar audit, the spec validation, and the smoke test on Paper 26.1.2, 26.2, and 26.3
  now run on GitHub Actions on Linux and on Windows for every push and pull request. A release is
  published by hand from the verified artifact; the workflow only reads the repository.

### Added

- A vessel preset may name a prerequisite vessel with `vessel:<id>`, which asks for the empty vessel
  of another preset. The traveler's flask is now crafted from the empty carafe, leather, a copper
  ingot, and an amethyst shard; the carafe from glass, brick, and honeycomb. A missing or cyclic
  prerequisite is reported in the log and the preset is skipped.
- `SipEngine.blendQuality` blends quality tiers: same quality keeps tier, different quality
  dilutes to WEAK, two ARTISAN brews keep ARTISAN.
- The clean water storage feature: vessels can now hold clean water from sources, waterlogged
  blocks, or idle cauldrons, and return water to a cauldron when right-clicked.
- `feedback.vessel-water-mixed` message key for the refusal of water and brew in one vessel.
- `item.water-name` message key for the display name of water in a vessel.
- `CONTRIBUTING.md` documents the design principles, the spec-driven workflow, the branching rules,
  the code-quality rules, and the four gates. `README.md` was reduced to the pitch, the player guide,
  the quick start, the runtime files, and the administrator commands.

## [0.8.5-beta.1] - 2026-12-09 — *Sips, Scents & Vessels*

A bottle becomes a portion, a portion can be smelled, and the vessel decides the portion.

### Added

- Multi-sip drinks: the payload `ext` gains `vessel_id`, `sips_left`, `sips_total`, and
  `base_duration_ticks`, and every effect of a divided drink carries its share of the undivided
  duration. The lore shows one pip per sip (`◉` present, `○` taken) and never a duration in seconds.
- The vessels `carafe` (at most 3 sips, 1 sip per poured bottle) and `travelers_flask` (at most 6
  sips, 2 sips per poured bottle), defined in the new `vessels.yml` and crafted through one shapeless
  recipe each under `artisanbrewing:vessel_<id>`.
- Two-handed transfers: a brewed bottle is poured from the off hand into the vessel in the main hand,
  and sips are decanted from a vessel back into a glass bottle. A pour is refused when the vessel
  cannot take the whole contribution or when the recipe or the quality differs.
- Aroma inspection: right-clicking an `ITEM_FRAME` or `GLOW_ITEM_FRAME` that holds a brewed drink
  releases two wisps in the tint of the recipe, plays a quiet inhale, and shows a qualitative hint
  on the Action Bar for 1.5 seconds. A sneaking player keeps the vanilla frame behavior.
- The public API in `com.server.brewing.api`: `BrewData`, a read-only view of a brew, and
  `BrewSippedEvent`, published for every consumed sip.

### Changed

- The project version is `0.8.5-beta.1`; the artifact is `artisan-brewing-0.8.5-beta.1.jar`.
- The item payload and the session file stay at schema version 1. A bottle of an earlier release
  reads as one sip out of one, and an item whose vessel is no longer loaded falls back to a standard
  glass bottle instead of failing.

## [0.8.0] - 2026-12-08 — *The First Steep*

The first release of the brewing machine: a water cauldron over a heat source becomes a timed
thermal-extraction station.

### Added

- The brewing station: a water cauldron on a lit `CAMPFIRE`, `SOUL_CAMPFIRE`, or `MAGMA_BLOCK`
  takes ingredients in sequence, locks the matching recipe, and steeps on a heat-dependent curve.
- Quality tiers `WEAK`, `ARTISAN`, and `BURNT`, a 0–100 score, and high-precision brews that carry
  the `★` marker and 25% longer effects.
- Up to three bottles from one full cauldron, each with the recipe's effects and the vanilla
  visibility flags: ambient off, particles on, icon on.
- Scalding: standing in or on the rim of a hot cauldron costs one point of damage. Fire resistance,
  frost walker boots, and creative or spectator mode spare the player; sneaking does not.
- Action Bar status words, brewing sounds and particles, and refusal messages for every way a
  station can say no.
- `active-sessions.json`: active batches survive a restart and are consumed on load, so a crash can
  never restore the same batch twice.
- The administrator commands `/brew reload`, `/brew give <recipe> <tier> [player]`, and `/brew info`,
  with tab completion for subcommands, recipe ids, tiers, and online players.
- Six starter recipes that cover all three heat sources with two- and three-ingredient sequences.
- The versioned `brewing:payload` item data (schema version 1) with an `ext` object that carries
  future fields without breaking older bottles.
- `LICENSE` with the full GNU General Public License v3.0 text.

### Changed

- The project version is `0.8.0` and has a single source of truth: the Gradle version is injected
  into `plugin.yml`, and the runtime reads it from the plugin meta.
- `HIGHEST_TESTED_VERSION` is `26.3`; the declared `api-version` stays `26.1`, so the plugin loads
  on every Paper 26.x release and warns on releases newer than the tested one.
- Startup and `/brew reload` log one line with the loaded recipe count, the ingredient pool size,
  and the number of sessions.
- A server file that misses a message key falls back to the message packaged with the plugin, so a
  configuration written for an older release keeps working.
- The build fails on any compiler warning and on any unused import.

### Fixed

- Ruined and burnt batches are told apart: `Ruined • Spoiled` for a wrong ingredient, `Ruined •
  Burnt` for a brew that burned through its window, each with its own refusal text.
- An idle heated cauldron stays vanilla: its clean water can still be taken with a bucket or poured
  back in with a water bucket, and the refill refusal applies only to a cauldron with a live batch.
- The status line follows the player's crosshair, and a stale line can no longer outrank a new one.
- Effect icons and swirl particles stay visible on every drink, so several brews can be active at
  once.

### Compatibility

- PaperMC 26.1 or newer (`api-version: '26.1'`), load-tested on Paper 26.1.2, 26.2, and 26.3.
  Newer 26.x releases still load and log a warning.
- Java 25, Kotlin 2.4.21, Gradle 9.9.3, compiled against `paper-api` 26.1.
- The item payload schema stays version 1 and the session file stays version 1, so bottles and
  sessions written by earlier builds keep working.
- No NMS, no shaded libraries, no client mod and no resource pack.
