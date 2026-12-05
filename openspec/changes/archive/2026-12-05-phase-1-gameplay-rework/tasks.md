# Tasks

## 1. Configuration and resources

- [x] 1.1 Add `min-steep-ratio: 0.5`, `high-precision-threshold: 95`, `high-precision-duration-multiplier: 1.25`, and the `heat-window-multipliers` section (`CAMPFIRE: 1.0`, `SOUL_CAMPFIRE: 1.25`, `MAGMA_BLOCK: 0.75`) to `src/main/resources/config.yml` — verify: `.\gradlew.bat processResources --no-daemon` copies the new keys into `build/resources/main/config.yml`
- [x] 1.2 Extend `config/PluginConfig.kt` with `minSteepRatio`, `highPrecisionThreshold`, `highPrecisionDurationMultiplier`, and `heatWindowMultipliers`, and add the matching defaults and a `windowMultiplier(source)` lookup that falls back to the heat source default — verify: `PluginConfigTest` asserts the defaults and the overrides
- [x] 1.3 Add the default window multiplier to `engine/HeatSource.kt` (`CAMPFIRE` 1.0, `SOUL_CAMPFIRE` 1.25, `MAGMA_BLOCK` 0.75) — verify: the enum exposes `defaultWindowMultiplier` and the existing `defaultMultiplier` values are unchanged
- [x] 1.4 Add the MiniMessage keys `harvest-too-early`, `aroma-check-match`, `aroma-check-mismatch`, `aroma-check-idle`, `status.steeping`, `lore.precision`, `name.precision-prefix`, and `refill-blocked` to `src/main/resources/messages.yml` — verify: every key is present in `build/resources/main/messages.yml` and contains no non-English text
- [x] 1.5 Give every preset in `src/main/resources/recipes.yml` at least two distinct potion effects — verify: each of the three presets lists two or more effects with different types

## 2. Spatial keys and registry

- [x] 2.1 Add `state/PackedBlockPos.kt` as an `@JvmInline value class` packing X (26 bits), Z (26 bits), and Y (12 bits) into one `Long` with signed offsets, exposing `x()`, `y()`, `z()`, `chunk()`, `of(x, y, z)`, and `of(block)` — verify: the round-trip test covers positive and negative coordinates on all three axes
- [x] 2.2 Add `state/PackedChunkPos.kt` as an `@JvmInline value class` packing the chunk X and Z into one `Long` — verify: the round-trip test covers positive and negative chunk coordinates
- [x] 2.3 Rebuild `state/ActiveCauldronRegistry.kt` on `Long2ObjectOpenHashMap<BrewContext>` and `Long2IntOpenHashMap` grouped per world UUID, with a per-chunk counter so `countInChunk` and `hasCapacity` are single map lookups — verify: the cap test rejects the session that exceeds the limit and the per-world grouping keeps the counters separate
- [x] 2.4 Delete `state/BlockKey.kt` and update every caller to the world UUID plus `PackedBlockPos` — verify: `src/main/kotlin` contains no reference to `BlockKey` and the build compiles

## 3. Engine and payload

- [x] 3.1 Add `RAW` to `engine/QualityTier.kt` and extend `ExtractionEngine.tier` with the steep ratio and a `Double` window so that the bands are `RAW`, `WEAK`, `ARTISAN`, and `BURNT` — verify: `ExtractionEngineTest` covers the `RAW` band, the `WEAK` band start, the window boundaries, and the ruined override
- [x] 3.2 Change `engine/BeverageFactory.kt` so `WEAK` applies only the first recipe effect at half duration, `ARTISAN` applies every effect at full duration, and a high-precision `ARTISAN` applies every effect at `high-precision-duration-multiplier` duration, marks the name and lore with `★`, and records `potency_bonus` — verify: `BeverageFactoryTest` asserts the effect list, the durations, and the extension object contents
- [x] 3.3 Record the 1-based `batch_index` in the payload extension object of every harvested bottle — verify: `BeverageFactoryTest` asserts `batch_index` 1 for the first bottle of a batch
- [x] 3.4 Extend `engine/BeverageFactory.colorFor` with the `RAW` branch so the `when` stays exhaustive — verify: the build compiles with `allWarningsAsErrors`

## 4. Session state and persistence

- [x] 4.1 Extend `state/BrewContext.kt` with the harvested-bottle counter, the next batch index, and the restore entry points for a persisted session — verify: `BrewContextTest` asserts the counter and the restored elapsed time
- [x] 4.2 Add `state/SessionPersistence.kt` that writes `active-sessions.json` with schema version `1` on save and that reads and then immediately deletes the file on load — verify: the round-trip test asserts the file contents, the restored elapsed nanoseconds, and that the file no longer exists after a load
- [x] 4.3 Wire `SessionPersistence` into `BrewingPlugin.onEnable()` and `onDisable()` so that active `INFUSING` and `BREWING` sessions are saved on disable and restored on enable, dropping a session whose world or recipe is gone — verify: the plugin logs the restored session count and the smoke test still loads the plugin cleanly

## 5. Listeners, task, and lifecycle events

- [x] 5.1 Refuse a harvest below the minimum steep threshold in `listener/CauldronInteractListener.kt` without consuming the bottle, without changing the session, and with the too-early hint in the Action Bar — verify: the listener compiles and the refusal path returns before the bottle is consumed
- [x] 5.2 Make the harvest remove one water level per bottle, keep the session while water remains, remove the session at level 0, and keep the extraction clock running — verify: the harvest path reads and writes the `Levelled` level and the session removal happens only at level 0
- [x] 5.3 Block a `WATER_BUCKET` from refilling a cauldron with an active session and make an empty `BUCKET` cancel and clear the session in one action — verify: the `when` over the held material has an explicit `WATER_BUCKET` branch and the bucket branch empties the cauldron
- [x] 5.4 Add the non-destructive aroma check for an empty main hand on an `INFUSING` cauldron, reporting the candidate count and whether the off-hand item is a valid next ingredient — verify: the aroma branch returns before any state mutation and sends the matching message key
- [x] 5.5 Move `station-active`, `ingredient-accepted`, and `recipe-locked` from chat to the Action Bar — verify: no `messages().send` call remains for those three keys
- [x] 5.6 Make `task/CauldronVisualTask.kt` render the Action Bar only for players whose crosshair targets that cauldron within five blocks, while keeping particles and the peak chime radius-scoped — verify: the task resolves the target block once per player and compares it against the session position
- [x] 5.7 Add `event/BrewLockedEvent.kt`, `event/BrewRuinedEvent.kt`, and `event/BrewHarvestedEvent.kt`, and publish them from the lock, ruin, and harvest call sites — verify: each event has a `HandlerList` and is published exactly once per lifecycle step

## 6. Tests

- [x] 6.1 Add a `PackedPosTest` covering the `PackedBlockPos` and `PackedChunkPos` round trip with negative X, Y, and Z coordinates and negative chunk coordinates — verify: the test passes
- [x] 6.2 Extend `ActiveCauldronRegistryTest` for the per-chunk cap and the per-world grouping on the FastUtil-backed registry — verify: the test passes
- [x] 6.3 Extend `ExtractionEngineTest` for the `RAW` band, the `WEAK` band start, and the heat window modifiers — verify: the test passes
- [x] 6.4 Extend `BeverageFactoryTest` for the `WEAK` first-effect-only rule, the `ARTISAN` all-effects rule, the high-precision duration multiplier, and the `batch_index` and `potency_bonus` extension entries — verify: the test passes
- [x] 6.5 Extend `PluginConfigTest` for the new configuration keys and their defaults — verify: the test passes
- [x] 6.6 Add a `SessionPersistenceTest` for the JSON round trip, the paused timer restoration, and the consume-on-load deletion — verify: the test passes
- [x] 6.7 Extend `BrewContextTest` for the harvested-bottle counter and the restored session — verify: the test passes

## 7. Documentation

- [x] 7.1 Update `docs/design.md` with the steep threshold, the graduated harvest, the synergy and high-precision rules, the heat window modifiers, the aroma check, the crosshair-targeted Action Bar, the session persistence file, the packed spatial keys, and the lifecycle events — verify: the document has no stale statement about a single bottle per cauldron or a chat status line
- [x] 7.2 Update `README.md` for the `active-sessions.json` file in the plugin data folder and the primitive collection library that the server provides — verify: the operational notes match the implemented behavior

## 8. Verification

- [x] 8.1 Run the full build and confirm it is warning-free — verify: `.\gradlew.bat build --no-daemon` reports `BUILD SUCCESSFUL` with no compiler warnings and no unused-import failures
- [x] 8.2 Run the jar audit — verify: `scripts\audit-jar.ps1` exits 0 with `OVERALL: PASS`, `Forbidden libraries: 0`, `Internal references: 0`, and `Resources found: 4/4`
- [x] 8.3 Run the cross-version smoke test — verify: `scripts\smoke-test.ps1` exits 0 with 26.1.2, 26.2, and 26.3 all `PASS`, and each log contains `Artisan Brewing active`
- [x] 8.4 Validate the OpenSpec change and the main specs — verify: `openspec validate --all --strict` reports 4 passed, 0 failed

## Workflow follow-up

- Archive the change after the review requirements are satisfied, which merges the deltas into `openspec/specs/`.
- Verify the archived result with `openspec validate --all --strict` and `openspec list --specs`.
