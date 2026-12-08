# Changelog

All notable changes to Artisan Brewing are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). The normative behavioral contract lives in
[`openspec/specs/`](openspec/specs/); planned work lives in [`docs/ROADMAP.md`](docs/ROADMAP.md).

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
