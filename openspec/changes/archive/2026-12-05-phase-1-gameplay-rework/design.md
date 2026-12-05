# Design

## Context

The Phase 1 brewing loop was built as a proof of the core idea: a cauldron on a heat source, a strict ingredient sequence, a clock, and a bottle. It is mechanically sound but it gives the player no floor, no continuity, and no feedback that belongs to the cauldron they are looking at.

The rework has to add six behaviors without breaking the ones that already work. The risk is not in any single rule; it is in the seams between them. The threshold rule touches the harvest path, the harvest path touches the water level, the water level touches the session lifetime, and the session lifetime touches the registry and the shutdown path.

## Goals / Non-Goals

**Goals**
- A harvest below the steep threshold is refused without side effects.
- A cauldron yields a batch of bottles, not a single bottle.
- Tier, score, and effect list carry independent information.
- The status line belongs to the cauldron the player is looking at.
- A restart does not destroy sunk ingredients.

**Non-Goals**
- No new recipes, ingredients, or brewing stations.
- No changes to the payload schema version, the `brewing:payload` key, the monotonic clock, the prefix matching rule, or the Zero-NMS rule.
- No new configuration file, no new dependency, and no change to the plugin's public commands or permissions.

## Decisions

### Decision 1: `RAW` is a quality tier, not a separate harvest flag

The threshold rule and the tier model describe the same axis: how far along the extraction curve the brew is. Splitting them into a boolean plus a three-value tier would make `WEAK` mean two different things depending on which function asked.

`QualityTier` therefore becomes `RAW`, `WEAK`, `ARTISAN`, `BURNT`, and `ExtractionEngine.tier` takes the steep ratio:

```
ruined                                  -> BURNT
effective >= ideal && <= ideal+window  -> ARTISAN
effective >= minSteep*ideal            -> WEAK
otherwise                              -> RAW
```

The harvest path refuses a `RAW` result before it ever builds an item, so `RAW` never reaches a payload. `BeverageFactory.colorFor` still needs a `RAW` branch to stay exhaustive; it returns the same pale blend as `WEAK` and is unreachable in practice.

The alternative — keeping three tiers and a separate `isRaw()` boolean — was rejected because it leaves `WEAK` ambiguous in exactly the place the spec cares about.

### Decision 2: The window multiplier is applied by the caller, not inside the engine

`ExtractionEngine` stays a pure function of numbers. The caller passes an already-scaled window:

```
effectiveWindow = recipe.windowTimeSeconds * config.windowMultiplier(heat)
```

This keeps the engine free of configuration lookups and lets the unit test exercise the multiplier directly through `PluginConfig.windowMultiplier`.

The multiplier lives next to the speed multiplier because the two are read from the same place and describe the same heat source:

| Heat source | Speed multiplier | Window multiplier |
| --- | --- | --- |
| `CAMPFIRE` | 1.0 | 1.0 |
| `SOUL_CAMPFIRE` | 0.75 | 1.25 |
| `MAGMA_BLOCK` | 1.4 | 0.75 |

A soul campfire is slow but forgiving; a magma block is fast but brittle. The two knobs pull in opposite directions on purpose.

### Decision 3: Graduated harvesting is a water-level mutation, not a session mutation

Harvesting removes one water level and leaves the session registered:

```
level 3 -> bottle 1 (batch_index 1), cauldron at level 2
level 2 -> bottle 2 (batch_index 2), cauldron at level 1
level 1 -> bottle 3 (batch_index 3), cauldron becomes Material.CAULDRON, session removed
```

The extraction clock is deliberately *not* restarted. The batch is one brew that is being drawn down, so the second bottle of a full cauldron is judged against the same curve as the first, and a player who waits too long between bottles gets a `BURNT` second bottle. That is the point of the batch.

`batch_index` counts bottles already drawn from the session plus one, so a cauldron that started at level 2 produces indices 1 and 2 rather than 2 and 3. The counter lives on `BrewContext` and is persisted with the session.

### Decision 4: The bucket is the single-action cancel-and-clear

Vanilla refilling is blocked while a session is active, so the only way to get rid of a ruined batch is to draw it off bottle by bottle. That is slow and pointless for a `BURNT` batch. An empty `BUCKET` therefore cancels the session, removes it from the registry, and empties the cauldron to `Material.CAULDRON` in one action.

`Material.WATER_BOTTLE` does not exist in the Paper 26.1 API, so the refill block covers `WATER_BUCKET` only.

### Decision 5: Effect selection is a pure function of tier and score

`BeverageFactory` owns the rule so that it can be tested without a server:

| Tier | Effects | Duration | Color | Glint | Brewer lore |
| --- | --- | --- | --- | --- | --- |
| `BURNT` | nausea only | 60 ticks | murky brown | no | yes |
| `WEAK` | first effect only | 50% | 50% white blend | no | no |
| `ARTISAN` | all effects | 100% | full | yes | yes |
| `ARTISAN` + score >= 95 | all effects | 125% | full | yes | yes |

High precision is decided by score, not by time, so it stays independent of the window multiplier. The multiplier and the threshold are configuration.

### Decision 6: The Action Bar is targeted, the chat is for alerts

`CauldronVisualTask` runs on the main thread and already knows every active session. It now resolves the viewer set per session instead of per radius:

```
viewer.getTargetBlockExact(5) == cauldron
```

The target block is resolved once per player per tick and matched against the session map, so the cost is one ray trace per player per tick rather than one per player per cauldron.

Particles and the single peak chime stay radius-scoped: they are diegetic, and a player standing next to a cauldron should see it bubble even when they are not looking at it.

Chat keeps only the lines a player must not miss — `cauldron-limit`, `no-permission`, the `/brew reload` result, and the failure notices (`ingredient-rejected`, `harvest-rejected`, `session-ruined`, `no-session`). `station-active`, `ingredient-accepted`, and `recipe-locked` move to the Action Bar.

### Decision 7: Sessions persist as a consumed file

The plugin writes `active-sessions.json` in its data folder on disable and reads it back on enable. The file is **deleted immediately after it is read**, before any session is restored. That ordering is the whole point: if the server crashes during startup the file is already gone, so a batch can never be restored twice.

The stored `elapsed_nanos` is `System.nanoTime() - lockNano` at write time. On load the lock timestamp is rebuilt as `System.nanoTime() - elapsed_nanos`, so the clock continues from where it stopped instead of restarting at zero.

A restored session is validated against the block state right away when its chunk is loaded, and lazily by the existing visual-task sweep when the chunk loads later. A session whose world or recipe no longer exists is dropped at load time.

### Decision 8: Spatial keys become inline value classes over primitive maps

`BlockKey` allocated a `UUID` reference plus a boxed `Int` triple per session, and the registry scanned every session to count a chunk. The replacement:

- `PackedBlockPos` packs X (26 bits), Z (26 bits), and Y (12 bits) into one `Long`, with signed offsets so negative coordinates round-trip.
- `PackedChunkPos` packs the chunk X and Z into one `Long`.
- `ActiveCauldronRegistry` keeps one `Long2ObjectOpenHashMap<BrewContext>` and one `Long2IntOpenHashMap` per world UUID, so a chunk lookup and a chunk count are both a single primitive map access.

`it.unimi.dsi:fastutil:8.5.18` is a compile-scope dependency of `paper-api` and is present in the Paper runtime's `libraries/` folder, so the plugin uses the server's copy and does not bundle one. `ActiveCauldronRegistry` is constructed during `onEnable()`, so a missing class fails the smoke test rather than a live session.

### Decision 9: Lifecycle events are ordinary Bukkit events with small payloads

`BrewLockedEvent`, `BrewRuinedEvent`, and `BrewHarvestedEvent` carry the world UUID, the block coordinates, and the data of that step (recipe ID, tier, score, brewer, batch index). They are published from the same call sites that already mutate the session, so a listener cannot observe a state that the session itself does not have.

## Risks / Trade-offs

- **`getTargetBlockExact` is a ray trace per player per tick.** At the default ten-tick interval this is cheap; on a server with many players it is the most expensive part of the task. It is bounded by the number of online players, not by the number of sessions.
- **Fastutil at runtime.** The plugin depends on a library it does not declare in `plugin.yml`. This is the same arrangement the project already uses for the Kotlin standard library's runtime resolution and for Adventure, and the smoke test covers it because the registry is built during `onEnable()`.
- **Consume-on-load loses a batch if the server dies during startup.** This is deliberate. Duplicating a batch — two servers handing out the same ingredients — is worse than losing one.
- **Graduated harvesting changes the value of a full cauldron.** Three bottles from one cauldron is more output than before, but each bottle is judged against the same clock, so a slow player gets a worse second bottle. That is intended.

## Migration Plan

None. The plugin is pre-release at version `0.1.0`, the payload schema version stays at `1`, and no existing payload is invalidated: `batch_index` and `potency_bonus` live in the `ext` object that already exists and is documented as the extension point.

## Open Questions

None.
