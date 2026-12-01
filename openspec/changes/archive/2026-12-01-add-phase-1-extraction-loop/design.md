# Design

## Context

This repo is still green: one GDD document (`docs/GDD-Artisan Brewing-Plugin.md` v1.3), one `openspec/config.yaml`, and **zero lines of code**. No build file, `plugin.yml`, resources, or tests.

GDD v1.3 locked the Phase 1 scope and roadmap for Update 1.1–1.5, but it was written without verification against Paper 26.x. Verification done on 30 November 2026 produced the following facts, and these facts form the basis for decisions below:

| Fact | Source | Implication for implementation |
|---|---|---|
| Paper 26.1+ requires **Java 25** | Paper docs (version table) | Toolchain Java 25, not 21 |
| `paper-api` artifact on line 26.1 is only `26.1.1.*` and `26.1.2.*` | `repo.papermc.io` maven-metadata | No "26.1" plain; dependency pattern must be `26.1.+` |
| `api-version` is parsed numerically as `major.minor[.patch]` and checked with `isNewerThan(CURRENT)` and `isOlderThan(minimumAPI)` | `PaperMC/Paper` → `util/ApiVersion.java`, `CraftMagicNumbers.checkSupported()` | `api-version: '26.1'` loads on 26.1.x, 26.2, 26.3; rejected on servers < 26.1 |
| `paper-api` 26.1.2 **does not have** `org.bukkit.block.Cauldron` | contents of jar `paper-api-26.1.2.build.74-stable` | Water level read from block data, not block state class |
| `org.bukkit.block.data.Levelled` + `org.bukkit.event.block.CauldronLevelChangeEvent` **exists** | contents of same jar | Official way to read water level and detect cauldron filling without polling |
| `ItemMeta#setEnchantmentGlintOverride(Boolean)` exists; no class `EnchantmentGlintOverride` | javadoc 26.1.2 | GDD must use method name, not class name |
| `PotionMeta#setColor/getColor` exists and is not deprecated; deprecated are `setBasePotionData`, `setMainEffect`, `setCustomPotionName` | javadoc 26.1.2 | Liquid color safe; those three methods banned |
| Paper 26.1.x bundles **Adventure 4.26.1**; 26.2 bundles **5.2.0** | Paper docs (Adventure version table) | Do not use Adventure 5-only APIs, do not shade Adventure yourself |
| Sound/particle `BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT`, `BLOCK_NOTE_BLOCK_CHIME`, `BLOCK_FIRE_EXTINGUISH`, `SMOKE`, `LARGE_SMOKE`, `CLOUD`, `HAPPY_VILLAGER`, `WAX_ON` all exist | javadoc enum 26.1.2 | All GDD assets valid |
| In JE, `GLASS_BOTTLE` on a water cauldron takes one water level | Minecraft Wiki | Harvest must cancel vanilla interaction |
| `xyz.jpenilla.run-paper` latest **3.1.0** (August 2026) | Gradle Plugin Portal | GDD coordinates valid |

## Goals / Non-Goals

**Goals:**

- One source of truth for behavior: spec in `specs/` determines what happens; GDD becomes a narrative document guiding, not a place with conflicting rules.
- Testable rules: each gameplay decision has clear input-output form so it can be covered with tests or defined manual verification steps.
- Build foundation that runs directly and verified on 26.1, 26.2, and 26.3.

**Non-Goals:**

- Plugin code implementation (outside this change — this change sets ground rules and spec).
- Phase 2+: multi-sips, terroir, signature/almanac, resource pack, aging. GDD roadmap §3 stays as direction, with no requirements here.
- Compatibility below 1.21.11 and Spigot support.
- GUI, economy, and crafting systems.

## Decisions

### D1 — The recipe locks when the ingredient list matches exactly; prefix presets are rejected

**Decision.** Brewing session stays in `INFUSING` until the ingredient list collected matches exactly one recipe. Recipe locks when that happens, and extraction timer starts measured from that moment. `RecipeRegistry` rejects `recipes.yml` that contains two recipes with one being a prefix of the other; rejected presets do not load and the error mentions both recipe IDs.

**Rationale.** The rule "valid prefix + ≥2 ingredients → BREWING" (GDD v1.3 §2.2) is not deterministic: with recipes `[HONEY, CHAMOMILE]` and `[HONEY, CHAMOMILE, MINT]`, it is unclear which recipe is used, whether the timer resets when the third ingredient enters, and whether the second ingredient is actually valid. Banning prefix moves ambiguity from runtime to config — error caught at load time, not when player brews.

**Alternatives considered.**
- *Priority per recipe* (field `priority`): flexible, but adds field, adds "which recipe wins" state, and still leaves ambiguity when two recipes have same priority. Rejected because the complexity is not paid for in Phase 1.
- *Fuzzy/subset matching*: makes "wrong ingredient" almost never happen, but ruined sessions give a feeling and risk to the loop. Rejected.

### D2 — Chunk unload does not delete the brewing session

**Decision.** `BrewContext` stays in RAM even though its chunk is unloaded; entry is only removed due to cancellation, harvest, or plugin stoppage.

**Rationale.** `BrewContext` is already in memory and keyed by coordinates; deleting entry when chunk unload is pure loss of player ingredients already *consumed* without compensation. Since state doesn't need access to a chunk that is not loaded, deletion on unload adds no safety.

**Alternatives considered.** *Persist to disk*: adds durability not requested in Phase 1 (ingredients lost on server restart still accepted). *Delete and restore ingredients*: must address with item drop, triggers griefing and item duplication.

### D3 — The water level is read from block data; cauldron filling is detected through an event

**Decision.** Station validation uses `Material.WATER_CAULDRON` + `Levelled#getLevel()` (JE: level 1–3). Water filling by player detected via `CauldronLevelChangeEvent` (`getEntity`, `getReason`, `getNewState`) to provide feedback "station active", not to open a session.

**Rationale.** `org.bukkit.block.Cauldron` no longer exists in paper-api 26.1+, so GDD v1.3 §2.1 ("water level > 0") has no reference class. The event exists and is exactly for this case, so no per-tick block polling needed.

**Alternatives considered.** *Per-tick block polling*: simple but wasteful and doesn't see player action precisely. *`BlockState`*: not available in baseline.

### D4 — `api-version: '26.1'` plus compilation against the lowest baseline

**Decision.** `plugin.yml` declares `api-version: '26.1'`. Build uses `io.papermc.paper:paper-api:26.1.+` (lowest supported baseline) with Java 25 toolchain.

**Rationale.** `api-version` is "API minimum": Paper rejects plugins with a value newer than `ApiVersion.CURRENT` and older than `minimumAPI` of the server. `26.1` (= 26.1.0 numerically) because it loads on 26.1.x, 26.2, and 26.3, but rejected on 26.0 and earlier. Guaranteed `api-version` compatibility is *binary*: a plugin compiled against API 26.3 and using API 26.3 will fail on 26.1 with `NoSuchMethodError` even though `api-version` says `26.1`. Therefore compilation baseline must be 26.1.

**Alternatives considered.** *`api-version: '26.3'`: guarantee break on 26.1, and no benefit for a plugin that doesn't use new APIs. *Compile against 26.3*: violates D4, rejected.

### D5 — Adventure from the server bundle, without shading

**Decision.** Use `net.kyori.adventure` bundled by Paper; do not add Adventure dependency yourself and do not copy/shadow it. Do not use APIs that only exist in Adventure 5 (Paper 26.2+) such as new `Component.Builder`, object-component-based `ComponentRenderer`, or `TranslationRegistry`.

**Rationale.** Paper 26.1.x → Adventure 4.26.1, Paper 26.2 → Adventure 5.2.0. Including Adventure yourself risks classpath version conflicts; using 5-only APIs breaks runtime on 26.1. Basic MiniMessage and `Component` exist in both, so nothing is lost.

**Alternatives considered.** *Shade + relocate Adventure*: adds jar size and still requires manual API alignment per release.

### D6 — Extraction time is measured with a monotonic clock

**Decision.** `BrewContext` stores start point as `System.nanoTime()` (or `Duration` since `nanoTime`), not `System.currentTimeMillis()`.

**Rationale.** `currentTimeMillis()` is wall clock: NTP sync jumps or system clock changes will shift extraction abruptly (shutting off mature brew). `nanoTime()` is monotonic and immune to clock adjustments. The `Duration`/tick scheme is still used for visual rounding.

### D7 — The closeness-to-ideal score is separate from the tier

**Decision.** `score` is calculated from effective extraction time equal to tier determination, with formula:

```
score = round(100 * (1 - min(1, |effective_elapsed - ideal_time| / ideal_time)))
```

Tier is determined purely by position in time against `ideal_time` and `window_time` (WEAK / ARTISAN / BURNT). Score is a separate metric always in 0–100 achieving 100 only at ideal time.

**Rationale.** GDD v1.3 §2.4 wrote `"score": 95.0` and Update 1.5 needs threshold "score > 95%" for ambrosia, but never defined score. Symmetric score vs ideal time makes "perfect brew" meaningful: 100 only at exact ideal second, and 95 means ≤5% deviation from ideal (on recipe 60 seconds, tolerance 3 seconds). Tier and score intentionally not combined so Update 1.5 does not change tier definition.

### D8 — Visual feedback is radius-limited; the chime plays only on entering the window

**Decision.** One repeating task (default every 10 ticks) traverses active sessions and sends particles only to players within `visual-radius-blocks`. `BLOCK_NOTE_BLOCK_CHIME` plays once, when session first enters the ripening window (flag on `BrewContext`), not repeatedly each tick while in window.

**Rationale.** GDD v1.3 §2.2 mentions bell sound as indicator for "peak window" without frequency limit; on 10-tick scheduler that means bell every half-second for entire window — annoying sound. Particles without distance filter also sent to entire server. Both are easy fixes without changing mechanics.

### D9 — A session consistency sweep replaces extra events

**Decision.** Same visual task does sweep: each session checks if cauldron still `WATER_CAULDRON` with level ≥ 1 and still standing above lit heat source. If not, session is cancelled (ingredients still consumed).

**Rationale.** `BlockBreakEvent` doesn't cover all paths: explosion, piston, or other block changes can remove cauldron without break event. Periodic sweep covers all cases with one mechanism, and also detects dead heat source due to water.

### D10 — Status messages live in messages.yml as MiniMessage, with no hardcoded strings

**Decision.** All text players see (Action Bar status, rejection messages, radius limit messages, lore) comes from `messages.yml` and rendered with MiniMessage. Brewer name and recipe name are interpolated as placeholders.

**Rationale.** GDD v1.3 §5.1 sets "no hardcoded string in Java"; this enables proof of localization and language addition. MiniMessage and basic `Component` exists in Adventure 4.26.1 and 5.x (D5).

### D11 — A layered test strategy, without assuming MockBukkit supports 26.1

**Decision.** Three layers:
1. **Pure unit test (JUnit 5)** for `ExtractionEngine` (effective time calculation, tier, score) and `RecipeRegistry` (validator, including prefix detection). Requires no server.
2. **Defined manual verification** on local server `run-paper` (run-paper 3.1.0) for listener behavior: vanilla interaction cancel, harvest, cancellation, chunk unload, radius cap.
3. **Cross-version smoke test** (26.1 / 26.2 / 26.3): run server, ensure plugin loads and plugin classes execute without error.

**Rationale.** Current MockBukkit may not support Paper 26.x; making it test foundation blocks tests on third-party compatibility. Pure logic unit tests give most coverage at lowest cost, while listener behavior does need a server.

**Alternatives considered.** *MockBukkit for listeners*: deferred until 26.x compatibility confirmed; open question flagged as such.

### D12 — Data shape: a JSON payload in a single PDC key

**Decision.** One PDC key, `brewing:payload`, value is JSON string with schema version (`"v": 1`) with fields `recipe_id`, `quality`, `score`, `brewer_uuid`, `brewer_name`, `brewed_at_epoch`, `heat_source`, and empty `ext` object. Reading rejects payload versions newer than known.

**Rationale.** This is exactly what GDD v1.3 §2.4 wrote, so no need to change direction. `ext` space for Update 1.1 (`charges`) and Update 1.2 (`water_origin`) without changing schema version. JSON string avoids dependency on changing per-field PDC serializer.

## Risks / Trade-offs

- **[Vanilla may reject cauldron placement above `CAMPFIRE`/`SOUL_CAMPFIRE`]** → Wiki doesn't mention supporting blocks; this determines the shape of setup rules. **Mitigation:** first task spike before coding (see tasks.md §0); if vanilla rejects, fallback option is allowing cauldron *adjacent* to heat source with a stove marker, which means revising spec `brew-extraction-loop` (requirement "Valid brewing station") before continuing. All implementation tasks locked after this spike.
- **Paper can remove APIs in the next 26.x release** → **Mitigation:** compilation baseline at lowest API (D4), banned deprecated APIs, cross-version smoke tests, and runtime warning if server version newer than tested version. 26.4+ releases cannot be guaranteed, only via policy.
- **Adventure 4 vs 5 split across Paper releases** → **Mitigation:** D5 (no shading, no 5-only APIs). 26.2 will test whether MiniMessage and `Component` are still compatible.
- **Sessions surviving across chunk unload could increase RAM usage** → **Mitigation:** per-chunk cauldron cap, sweeps canceling invalid sessions, and total limit. No disk persistence (D2), so server restart still removes sessions.
- **Shared cauldron allows one player to ruin another's brew** (wrong ingredient → `RUINED`) → **Mitigation:** accepted as intentional social friction; GDD and spec explicitly state this. If too destructive, per-session permission is a separate update, not Phase 1.
- **Waiting for second ingredient without timer can feel "stuck"** to player → **Mitigation:** Action Bar status from `messages.yml` showing `INFUSING` state and ingredients still needed.
- **`window_time` zero or very small makes ripening window nearly impossible** → **Mitigation:** validator rejects negative values; example presets must use reasonable window.

## Migration Plan

There is no data migration because no installation exists. For future implementation:

1. Install new release: place plugin jar + data folder (config, messages, recipes) → server start.
2. Initial `recipes.yml` preset includes 2–3 recipes without prefix of each other (examples: `[HONEY, CHAMOMILE]`, `[COFFEE_BEANS, HONEY]`, `[LEAVES, MINT, HONEY]` — two 3-ingredient recipes must not start with a 2-ingredient recipe).
3. Rollback: stop plugin, delete jar, (optionally) delete data folder. No server state left because sessions live only in RAM.

## Open Questions

- Is MockBukkit (or its equivalent) already supporting Paper 26.x so listener behavior can be tested automatically? If so, the manual verification layer in D11 can be reduced.
- Final form of example `recipes.yml` (number of recipes and ingredient composition) determines whether locale messages need extra domain terms; no decisions depend on it yet.