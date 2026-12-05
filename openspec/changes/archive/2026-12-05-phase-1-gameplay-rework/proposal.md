# Proposal

## Why

Phase 1 of Artisan Brewing works, but the brewing loop still punishes the player for every kind of mistake and hides its own state:

- A bottle can be pulled at any moment, so a "brew" can be one second old. There is no floor under the extraction curve.
- One bottle empties the whole cauldron, so a full cauldron wastes two thirds of its water and a player cannot taste the same batch twice.
- Every tier carries every effect at the same relative strength, so a `WEAK` brew is just a weaker `ARTISAN` brew and the score is decoration.
- The ripening window is the same width on every heat source, so a `SOUL_CAMPFIRE` and a `MAGMA_BLOCK` differ only in how fast the clock runs.
- The status line is a chat message, and the Action Bar is broadcast to every player near every cauldron, so a server with three brewing stations spams three players with three unrelated lines.
- A server restart throws every active batch away, including the ingredients already sunk into it.

This change tightens the loop around a single idea: a brew is a *batch*, not a moment.

## What Changes

- **Minimum steep threshold.** A `BREWING` cauldron cannot be harvested before `min-steep-ratio` (default `0.5`) of the recipe's ideal time. The bottle is not consumed, the session is untouched, and the refusal is shown in the Action Bar. A quality tier `RAW` is added below `WEAK`, so `WEAK` now spans `min-steep-ratio * ideal <= effective < ideal`.
- **Graduated water-level harvesting.** A harvest removes exactly one water level instead of emptying the cauldron. A full cauldron (level 3) yields up to three sequential bottles while the extraction clock keeps running; a partial cauldron yields exactly the number of levels it has. Each bottle records its 1-based `batch_index` in the payload extension object.
- **Effect synergy and high precision.** `WEAK` applies only the *first* effect in the recipe's `effects` list at half duration; `ARTISAN` applies *all* effects at full duration. An `ARTISAN` result scoring at or above `high-precision-threshold` (default `95`) extends every duration by `high-precision-duration-multiplier` (default `1.25`), marks the item with `★`, and records `potency_bonus` in the payload extension object.
- **Tactical heat window modifiers.** Each heat source now also scales the ripening window: `SOUL_CAMPFIRE` widens it by `1.25`, `MAGMA_BLOCK` narrows it by `0.75`, `CAMPFIRE` keeps `1.0`.
- **Non-destructive aroma check.** Right-clicking an `INFUSING` cauldron with an empty main hand reports how many recipes still match the collected ingredients and whether the off-hand item is a valid next ingredient, without changing anything.
- **Crosshair-targeted Action Bar.** The status line moves to the Action Bar and is only rendered for players whose crosshair actually targets that cauldron within interaction range. The routine chat messages `station-active`, `ingredient-accepted`, and `recipe-locked` are removed; only critical alerts stay in chat.
- **Graceful shutdown session persistence.** Active `INFUSING` and `BREWING` sessions are written to `plugins/ArtisanBrewing/active-sessions.json` on disable and restored on enable, with the extraction clock paused across the restart. The file is consumed (read and deleted) on load so a crash cannot duplicate a batch.
- **Zero-allocation spatial keys.** `BlockKey` is replaced by the inline value classes `PackedBlockPos` and `PackedChunkPos`, and the session registry is rebuilt on Paper's server-provided `it.unimi.dsi.fastutil` primitive maps grouped per world.
- **Internal lifecycle events.** `BrewLockedEvent`, `BrewRuinedEvent`, and `BrewHarvestedEvent` are published from the extraction lifecycle.
- The shipped `recipes.yml` presets are extended to at least two distinct effects each, so the `WEAK` / `ARTISAN` effect split is actually visible in game.

Nothing about the payload schema version, the `brewing:payload` key, the monotonic clock, the strict prefix matching, or the Zero-NMS rule changes.

## Capabilities

### New Capabilities

_(none, this change modifies existing capabilities instead of introducing new ones.)_

### Modified Capabilities

- `brew-extraction-loop`: the extraction curve gains heat window modifiers, the quality tier model gains `RAW`, harvesting becomes graduated and threshold-guarded, effect application gains synergy and high precision, the status line moves to a crosshair-targeted Action Bar, an aroma check is added, sessions survive a restart, and lifecycle events are published.
- `brew-recipe-data-model`: the payload extension object gains `batch_index` and `potency_bonus`, and the shipped presets are required to declare at least two distinct effects.
- `brew-platform-compat`: the plugin now uses the primitive collection library that Paper provides at runtime and does not bundle a copy of it.

## Impact

- **Configuration**: `config.yml` gains `min-steep-ratio`, `high-precision-threshold`, `high-precision-duration-multiplier`, and `heat-window-multipliers`; `PluginConfig` and `HeatSource` gain the matching fields and defaults.
- **Messages**: `messages.yml` gains `harvest-too-early`, `aroma-check-match`, `aroma-check-mismatch`, `aroma-check-idle`, `status.steeping`, `lore.precision`, and `name.precision-prefix`.
- **Recipes**: `recipes.yml` presets each declare at least two distinct effects.
- **Sources**: new `state/PackedBlockPos.kt`, `state/PackedChunkPos.kt`, `state/SessionPersistence.kt`, and `event/BrewLockedEvent.kt`, `event/BrewRuinedEvent.kt`, `event/BrewHarvestedEvent.kt`; `state/BlockKey.kt` is removed; `ActiveCauldronRegistry`, `BrewContext`, `ExtractionEngine`, `BeverageFactory`, `CauldronInteractListener`, `CauldronProtectionListener`, `CauldronVisualTask`, and `BrewingPlugin` are reworked.
- **Runtime**: the plugin reads `it.unimi.dsi.fastutil` from the Paper server runtime and writes `active-sessions.json` in the plugin data folder.
- **Documentation**: `docs/design.md` and `README.md` are updated to describe the new loop.
