# GDD & Technical Specification: Artisan Brewing (Server-Side Minecraft Plugin)

**Document Version:** 1.5 (1 December 2026 — Kotlin migration)
**Target Platform:** PaperMC 26.x (`api-version: '26.1'`, compile baseline 26.1, **Java 25**) — 100% Server-Side (Zero Client Mod)
**Build Tool:** Gradle Kotlin DSL (`build.gradle.kts`, Kotlin JVM 2.4.21 toolchain targeting JVM 25 + `xyz.jpenilla.run-paper` 3.1.0)
**Visual Architecture:** Vanilla-First (Phase 1) → optional `item_model` / `custom_model_data` via `ItemMeta` (Update 1.4)
**Target Gameplay:** Cozy, Niche, Social & Discovery-Driven Sandbox Gameplay
**Architecture Principle:** Modular, Data-Driven (`YAML/JSON`), Paper/Bukkit public API only, Zero-NMS

> **Relationship with OpenSpec:** spec files in `openspec/specs/` are the **behavioral contract**
> (normative, each requirement has a scenario). This GDD document is
> a **narrative document**: explaining why and how that contract is realized, not a place for
> different rules. If they conflict, the spec wins.

---

## 1. Core Design Philosophy & Scope Lock

This system stands as a *gameplay loop* that is relaxed and deep over pure Minecraft vanilla without forcing players to download any client mod. Players can play the role of *Artisan Brewer*, ingredient forager (*Forager*), and café collector side-by-side with normal *survival* progression.

* **Visual *Fallback-First* Principle:** In **Phase 1**, the entire visual experience relies on pure vanilla assets: RGB liquid colors `PotionMeta`, optional glint via `ItemMeta#setEnchantmentGlintOverride(Boolean)`, particles, and procedural audio. The `item_model` / `custom_model_data` fields in `recipes.yml` are optional and applied via API `ItemMeta#setItemModel(NamespacedKey)` / `setCustomModelDataComponent(...)` when filled in.
* **Non-Permanent Combat Buff Balance:** Potions give *Ritual Buff* with long duration but time-limited (not a permanent combat buff) so the brewing cycle stays alive in every play session.

### Phase 1 Focus (MVP — 1 Core Mechanic)
Early release development is locked tight on **1 Core Mechanic: *Timed Thermal Extraction & Harvest***. Social features, aging (*aging*), ingredient preprocessing, and custom textures are separated into sequential modular updates (*updates*).

---

## 2. Phase 1: Core Extraction Loop

### 2.1 Station, State Machine, and Vanilla Isolation

**Valid brewing station.** A block is considered a brewing station only if:

1. Its type is `Material.WATER_CAULDRON` with water level ≥ 1, **and**
2. Exactly one block below it is a lit heat source: `CAMPFIRE` (`lit=true`), `SOUL_CAMPFIRE` (`lit=true`), or `MAGMA_BLOCK`.

Water level **SHALL be read from block data** (`org.bukkit.block.data.Levelled#getLevel()`); the block state class is already unavailable in paper-api 26.1, so do not reference that old class name. A cauldron with partial water is still valid. Spike placement in `docs/spike-cauldron-placement.md` proves by vanilla bytecode 26.1.2 that the cauldron can be placed on top of those three heat sources, so the "cauldron over furnace" model is maintained.

**Vanilla isolation.** Every `PlayerInteractEvent` right-click with main hand on the station is cancelled, including glass bottles, buckets, regular items, and empty hands. All actions are directed to the brewing machine; therefore water level does not change due to vanilla interactions. `CauldronLevelChangeEvent` is still listened to only for giving "station active" feedback when the player fills the cauldron.

**State cycle (`BrewState`).** The initial state is not `IDLE`: before the first ingredient arrives, the cauldron **has no entry** in `ActiveCauldronRegistry`.

| State | Enters when | Timer |
| :--- | :--- | :--- |
| `INFUSING` | First valid ingredient inserted; `BrewContext` created in RAM | Not running |
| `BREWING` | Ingredients collected **exactly match** one active recipe; recipe locked | Running since key moment |
| `RUINED` | Ingredient that cannot continue the sequence (including foreign ingredient) in a session already running | Frozen at time of damage |
| `HARVESTED` | Harvest successful; entry removed from registry | Stopped |

`INFUSING` continues until exact match — not just "minimum 2 ingredients". This rule eliminates ambiguity when two recipes share a prefix; as a safeguard, `RecipeRegistry` **rejects** preset that loads recipes with ingredient list prefix (including identical lists), logs an error naming **both ids**, and still loads recipes without issues.

**Ingredient matching rules (`RecipeRegistry.evaluate`).** One material is accepted only if a recipe exists whose ingredients are prefixed by `(collected_ingredient + material)`. Materials that are not recipe ingredients cannot open a session (message `ingredient-rejected`, item not used); if a session already running, any material that does not continue the sequence — including unknown materials — is consumed and changes the session to `RUINED`. Accepted ingredients are consumed one from the player's hand and rotate `BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT`. Remaining ingredient hint in Action Bar is deterministic only if exactly one recipe candidate; if multiple recipes share prefix currently, the hint is shown as `?`.

**Harvesting.** `GLASS_BOTTLE` on a `BREWING` or `RUINED` session gives one potion item, consuming the bottle, emptying the cauldron to `Material.CAULDRON`, and removing the session. Harvesting on `INFUSING` is rejected **without** consuming the bottle and **without** changing state.

**Cancellation.** Breaking the cauldron, breaking the heat source, empty `BUCKET` on a cauldron with active session, or heat source going out cancels the session. Ingredients already entered remain consumed. Feedback: `SMOKE` particles and `BLOCK_FIRE_EXTINGUISH` sound.

**Chunk unload.** `BrewContext` **is not removed** when chunk is unloaded: the entry only disappears due to cancellation, harvest, or plugin shutdown. Visual task passes through sessions whose chunk is not loaded, so there is no `getBlockAt` that forces chunk load or incorrectly cancels sessions.

**Shared cauldron.** Any player may add ingredients to a currently active session. The identity of the brewer recorded on the result item is the player who performed **the harvest**, not the player who started (`brewer_uuid` and `brewer_name` on payload).

**Cauldron cap per chunk.** The number of active sessions per chunk is limited `max-active-cauldrons-per-chunk` (default 16). New sessions exceeding the limit are rejected **without** consuming ingredients; the player gets message `cauldron-limit`.

### 2.2 Recipe Matching & Extraction Curve

* Recipes in `recipes.yml` define `ingredients` in sequence (2–3 materials), `ideal_time_seconds`, `window_seconds`, `color_hex`, `lore`, and `effects`.
* Effective extraction time is calculated with monotonic clock `System.nanoTime()` — not `System.currentTimeMillis()` — so system clock jumps don't affect results:

$$
\text{effective\_elapsed} = (\text{System.nanoTime()}_{\text{now}} - \text{lockNano}) \times \text{heatMultiplier}$$

* Base multiplier: `CAMPFIRE` `1.0`, `SOUL_CAMPFIRE` `0.75`, `MAGMA_BLOCK` `1.4`; all can be changed in `config.yml` via `heat-multipliers`.
* Visual/audio indicators run repeating task every `visual-task-interval-ticks` (default 10 ticks):

| Phase | Condition | Indicator |
| :--- | :--- | :--- |
| Not ripe | `effective < ideal` | `Particle.CLOUD` (white smoke) |
| Ripe window | `ideal ≤ effective ≤ ideal + window` | `Particle.HAPPY_VILLAGER` + `BLOCK_NOTE_BLOCK_CHIME` **once** when window first reached |
| Too late / ruined | `effective > ideal + window` or `RUINED` | `Particle.SMOKE` (black smoke) |

Sound and particles are only sent to players within `visual-radius-blocks` (default 24).

### 2.3 Quality Tiers (*Quality Tiers*)

When harvesting with `GLASS_BOTTLE` on `BREWING` or `RUINED` state:

| Tier | Condition | Item impact |
| :--- | :--- | :--- |
| `WEAK` | `effective < ideal` | Effect duration 50%, liquid color blended 50% to white (pale) |
| `ARTISAN` | `ideal ≤ effective ≤ ideal + window` | Effect duration 100%, full color, glint `setEnchantmentGlintOverride(true)`, lore lists the brewer |
| `BURNT` | `effective > ideal + window` or `RUINED` | Color `#4A3B2C`, effect `NAUSEA` 60 ticks (3 seconds) |

Score 0–100 stands separate from tier:

$$\text{score} = \operatorname{round}\bigl(100 \times (1 - \min(1, \frac{|\text{effective} - \text{ideal}|}{\text{ideal}}))\bigr)$$

Score exactly 100 only at ideal instant, and decreases symmetrically away from ideal. Tier is purely determined by position relative to window, so score definition changes do not affect tier.

### 2.4 Payload PDC v1

`BeverageFactory` stores one key `brewing:payload` (`PersistentDataType.STRING`) containing versioned JSON:

```json
{
  "v": 1,
  "recipe_id": "honey_sweet_tea",
  "quality": "ARTISAN",
  "score": 100,
  "brewer_uuid": "00000000-0000-0000-0000-000000000000",
  "brewer_name": "Pashinoh",
  "brewed_at_epoch": 1796028420,
  "heat_source": "CAMPFIRE",
  "ext": {}
}
```

`BrewPayload.parse` rejects foreign versions and corrupted payloads as `Optional.empty()` without throwing exception, so items with corrupt metadata can still be processed as normal items. Empty `ext` object in Phase 1 and prepared for `charges` (Update 1.1) and `water_origin` (Update 1.2).

### 2.5 26.x Compatibility Policy

* Compile baseline `paper-api:26.1.+` and `api-version: '26.1'`; plugin loads on 26.1/26.2/26.3 and is rejected on servers < 26.1.
* Not using deprecated / deprecated-for-removal APIs, not using NMS or reflection to server implementation.
* Adventure comes from server bundle — not shaded. List of forbidden methods and bytecode proof is in `docs/compat-26x.md`.
* Kotlin standard library comes from the server's library loader (`libraries:` in `plugin.yml`) — not shaded.
* Cross-version smoke test: `scripts/smoke-test.ps1` (26.1.2, 26.2, 26.3). Runtime warning appears when server version exceeds full verification bound; 26.4+ is only policy.

---

## 3. Next Development Roadmap (*Modular Updates*)

After Phase 1 core mechanics stabilize, the system is developed sequentially without rebuilding basic data structures:

### Update 1.1 — *Sensory Ritual & Showcase*
Multi-Sip (3 servings, `charges` in `ext`), Showcase Mode on `ITEM_FRAME`, and 4-serving Carafe.

### Update 1.2 — *Terroir & Environmental Modifiers*
Morning Dew, `water_origin` in `ext`, Grind/Dry on `GRINDSTONE`/`ITEM_FRAME`.

### Update 1.3 — *Social Ledger & Signature Discovery*
First Discovery, `/brew name`, exclusive glint, Tasting Ledger, Server Almanac (`WRITTEN_BOOK`).

### Update 1.4 — *Visual Polish & Custom Textures*
Full use of `item_model` / `custom_model_data` via `ItemMeta`, optional bitmap HUD, and RGB fallback color stays active for players without resource pack.

### Update 1.5 — *Endgame Mastery & Legacy*
Score decay > 95, *Mastery Perks*, and Cask Aging with `BARREL`.

---

## 4. Project Architecture & Package Structure

```text
src/main/kotlin/com/server/brewing/
├── BrewingPlugin.kt                     // Entry point, lifecycle, wiring, reload, version warning
├── command/
│   └── BrewCommand.kt                   // /brew reload (permission brewing.admin)
├── config/
│   ├── BrewPayload.kt                   // versioned JSON v1 + tolerant parser
│   ├── MessageConfig.kt                 // messages.yml → MiniMessage Component
│   ├── PluginConfig.kt                  // config.yml (interval, cap, radius, heat multipliers)
│   ├── PotionEffectSpec.kt              // potion effects + resolver Registry.EFFECT
│   ├── Recipe.kt                        // recipe data class + prefix matching
│   └── RecipeRegistry.kt                // loader/validator + evaluate() matching
├── state/
│   ├── ActiveCauldronRegistry.kt        // sessions by coordinates + chunk cap
│   ├── BlockKey.kt                      // key (world UUID, x, y, z) + chunk
│   ├── BrewContext.kt                   // state, ingredients, nanotime, flag peakAnnounced
│   └── BrewState.kt                     // INFUSING, BREWING, RUINED, HARVESTED
├── engine/
│   ├── BeverageFactory.kt               // PotionMeta RGB, lore, PDC, effects, optional model
│   ├── BrewStation.kt                   // WATER_CAULDRON + Levelled + heat source detection
│   ├── ExtractionEngine.kt              // effective time, tier, score (pure, no Bukkit)
│   ├── HeatSource.kt                    // enum heat source + default multiplier
│   └── QualityTier.kt                   // WEAK, ARTISAN, BURNT
├── listener/
│   ├── CauldronInteractListener.kt      // ingredient input, harvest, cancellation, vanilla isolation
│   └── CauldronProtectionListener.kt    // cauldron/heat source break + fill feedback
└── task/
    └── CauldronVisualTask.kt            // particles/audio, action bar, consistency sweep
```

Tests live in `src/test/kotlin/` mirroring the same package layout.

### Compatibility Rules (*future-proof*)

1. **Zero-NMS** — only `org.bukkit.*` and `io.papermc.paper.*` public; no reflection to server internal classes.
2. **Adventure from server bundle** — `Component`/`MiniMessage` without shading.
3. **Kotlin standard library from the server** — declared in `plugin.yml` under `libraries:`, resolved by Paper at load time, never bundled in the jar.
4. **Monotonic time** — all brewing delta-time uses `System.nanoTime()`.
5. **Asset-decoupled factory** — `item_model` / `custom_model_data` optional; when empty, pure vanilla view.
6. **Forbidden deprecated APIs** - see `docs/compat-26x.md`; the Kotlin compiler runs with `allWarningsAsErrors`, and the `checkUnusedImports` Gradle task covers unused imports (Kotlin has no built-in lint for them).

---

## 5. Operations, Configuration & Acceptance Criteria (Phase 1)

### 5.1 Resources (`src/main/resources/`)

| File | Primary content |
| :--- | :--- |
| `plugin.yml` | `main: com.server.brewing.BrewingPlugin`, `api-version: '26.1'`, `libraries:` (Kotlin standard library, resolved by the server), command `/brew`, permission `brewing.admin` |
| `config.yml` | `visual-task-interval-ticks: 10`, `max-active-cauldrons-per-chunk: 16`, `visual-radius-blocks: 24`, `heat-multipliers` (1.0 / 0.75 / 1.4) |
| `recipes.yml` | Recipe list: `id`, `display_name`, `ingredients` (2–3), `ideal_time_seconds`, `window_seconds`, `color_hex`, `lore`, `effects`, optional `item_model` / `custom_model_data` |
| `messages.yml` | All MiniMessage: `station-active`, `ingredient-accepted`, `ingredient-rejected`, `recipe-locked`, `session-ruined`, `harvest-rejected`, `harvest-done`, `no-session`, `session-cancelled`, `cauldron-limit`, `beverage.ruined-name`, `status.*`, `lore.*`, `usage`, `no-permission`, `reload-*` |

`/brew reload` reloads all three config files without restart. Bad recipes are skipped, error is logged, server stays running.

### 5.2 Layered test strategy

1. **Pure unit test (JUnit 5)** — logic without server: `ExtractionEngine`, `RecipeRegistry` (validation + prefix + `evaluate`), `RecipeMatchingTest`, `BeverageFactoryTest` (tier colors), `BrewPayload`, `PluginConfig`, `BrewContext`, `ActiveCauldronRegistry`, version detection. Command: `.\gradlew.bat test --no-daemon`.
2. **Manual verification on Paper 26.1.2** — cauldron interactions: `runPaper`/`runServer`, or server from smoke test. Steps for each scenario in table §5.3.
3. **Cross-version smoke test** — `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` runs 26.1.2/26.2/26.3 and requires log `Artisan Brewing active` without errors.
4. **Jar audit** — `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` ensures no Adventure/Gson bundled and no `net/minecraft`.

### 5.3 Acceptance Criteria — scenario table

| # | Scenario | Verification (executable) |
| :-- | :--- | :--- |
| AC-1 | Invalid preset (duplicate id, unknown material, duration ≤ 0) skipped, valid recipes loaded | `gradlew test` → `RecipeRegistryTest` (7 tests) |
| AC-2 | Recipe prefix rejected with message naming both ids | `gradlew test` → `presetWithPrefixIsRejectedAndNamesBothIds` |
| AC-3 | Correct input → `ACCEPTED`/`COMPLETE`; wrong & 3rd input → `MISMATCH` → `RUINED`; unknown material cannot open session | `gradlew test` → `RecipeMatchingTest` (6 tests) |
| AC-4 | Chunk unload does not remove session; chunk cap rejects new sessions | `gradlew test` → `ActiveCauldronRegistryTest` (3 tests) |
| AC-5 | Harvest on `INFUSING` rejected without consuming bottle | `gradlew test` → `BrewContextTest` (4 tests) + manual: click bottle on `INFUSING` cauldron, bottle stays in hand |
| AC-6 | 3rd ingredient on 2-ingredient recipe → `RUINED`, harvest gives `BURNT` (nausea 3 seconds) | Manual: insert 2 ingredients then 3rd, harvest, check lore `BURNT` and effect `NAUSEA` |
| AC-7 | Effective time, tier, and score match formula; score 100 at ideal instant | `gradlew test` → `ExtractionEngineTest` (7 tests) |
| AC-8 | v1 payload round-trip; foreign/corrupt version rejected without exception | `gradlew test` → `BrewPayloadTest` (3 tests) |
| AC-9 | Version warning names server number above verification bound | `gradlew test` → `BrewingPluginVersionTest` (3 tests) + log `26.3.log` |
| AC-10 | Three Paper versions load plugin without errors | `scripts\smoke-test.ps1` → exit 0, log `build\smoke-logs\<version>.log` |
| AC-11 | Jar contains no Adventure/Gson/NMS | `scripts\audit-jar.ps1` → OVERALL PASS |
| AC-12 | `/brew reload` reloads presets without restart | Manual: change `recipes.yml`, run `/brew reload` as OP, watch recipe count change |
| AC-13 | Peak chime only once; particles radius-limited | Manual: harvest inside window, hear single chime; move player > 24 blocks, no particles |
| AC-14 | Action Bar `INFUSING` shows correct next ingredient | Manual: insert first ingredient on cauldron, read action bar — next material name appears, not empty string |
| AC-15 | Optional visual field used when filled | Manual: fill `item_model` or `custom_model_data` on a recipe, `/brew reload`, harvest, check item uses that model |
| AC-16 | Correct liquid color per tier (WEAK pale, ARTISAN full, BURNT brown) | `gradlew test` → `BeverageFactoryTest` (3 tests) |
| AC-17 | No unused imports and no compiler warnings | `gradlew build` → `checkUnusedImports` and `allWarningsAsErrors` both clean |

### 5.4 Spec requirement → GDD section mapping

| Requirement spec | GDD section |
| :--- | :--- |
| `brew-extraction-loop` — Valid brewing station | §2.1 |
| `brew-extraction-loop` — A brewing session starts from a valid ingredient | §2.1 |
| `brew-extraction-loop` — Unambiguous recipes during matching | §2.1 |
| `brew-extraction-loop` — An unsuitable ingredient ruins the session | §2.1, AC-3, AC-6 |
| `brew-extraction-loop` — Thermal extraction curve | §2.2 |
| `brew-extraction-loop` — Brew quality tiers and score | §2.3, AC-7, AC-16 |
| `brew-extraction-loop` — Harvesting with a glass bottle | §2.1 |
| `brew-extraction-loop` — Harvest rejected while the session is unlocked | §2.1, AC-5 |
| `brew-extraction-loop` — Session cancellation | §2.1 |
| `brew-extraction-loop` — The session survives a chunk reload | §2.1, AC-4 |
| `brew-extraction-loop` — Brewer attribution on a shared cauldron | §2.1, §2.4 |
| `brew-extraction-loop` — Vanilla interaction isolation | §2.1 |
| `brew-extraction-loop` — Visual and audio feedback | §2.2, AC-13, AC-14 |
| `brew-extraction-loop` — Active cauldron cap per chunk | §2.1, AC-4 |
| `brew-recipe-data-model` — Recipe file schema | §5.1, AC-15 |
| `brew-recipe-data-model` — Recipe validation rules | §5.1, AC-1, AC-2 |
| `brew-recipe-data-model` — Loading a faulty recipe does not stop the server | §5.1, AC-1 |
| `brew-recipe-data-model` — Versioned payload on the beverage item | §2.4 |
| `brew-recipe-data-model` — A corrupt payload does not break the item | §2.4 |
| `brew-recipe-data-model` — Payload storage key | §2.4 |
| `brew-platform-compat` — Lowest API baseline | §2.5, §4 |
| `brew-platform-compat` — Declared api-version value | §2.5, §4 |
| `brew-platform-compat` — Deprecated API ban | §2.5, §4 |
| `brew-platform-compat` — Zero NMS | §2.5, §4 |
| `brew-platform-compat` — Build toolchain | §2.5, §4 |
| `brew-platform-compat` — Runtime library provisioning | §2.5, §4, §5.1, AC-11 |
| `brew-platform-compat` — Plugin release identity | §5.1, §4 |
| `brew-platform-compat` — Source repository hygiene | §4 |
| `brew-platform-compat` — Adventure from the server bundle | §4, `docs/compat-26x.md`, AC-11 |
| `brew-platform-compat` — Cross-version testing | §2.5, AC-9, AC-10 |
| `brew-platform-compat` — Reporting an unknown server version | §2.5, AC-9 |