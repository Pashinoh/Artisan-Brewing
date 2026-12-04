# Artisan Brewing — Design & Technical Specification

**Status:** Phase 1 implemented and verified — 38 unit tests, cross-version smoke test PASS on Paper 26.1.2 / 26.2 / 26.3
**Baseline:** PaperMC 26.1+ (`api-version: '26.1'`), Java 25, Kotlin 2.4.21, Gradle 9.9.3
**Spec Contract:** `openspec/specs/` is normative; this document is narrative and never overrides it

---

## 1. Core Design Philosophy & Scope Lock

This system stands as a *gameplay loop* that is relaxed and deep over pure Minecraft vanilla without
forcing players to download any client mod. Players play the role of *Artisan Brewer*, ingredient
forager (*Forager*), and café collector side-by-side with normal *survival* progression.

* **Visual *Fallback-First* Principle:** In **Phase 1**, the entire visual experience relies on pure
  vanilla assets: RGB liquid colors `PotionMeta`, optional glint via
  `ItemMeta#setEnchantmentGlintOverride(Boolean)`, particles, and procedural audio. The `item_model` /
  `custom_model_data` fields in `recipes.yml` are optional and applied via `ItemMeta#setItemModel(
  NamespacedKey)` / `setCustomModelDataComponent(...)` when filled in.
* **Non-Permanent Combat Buff Balance:** Potions give *Ritual Buff* with long duration but
  time-limited (not a permanent combat buff) so the brewing cycle stays alive in every play session.

### Phase 1 Focus (MVP — 1 Core Mechanic)

Early release development is locked tight on **1 Core Mechanic: *Timed Thermal Extraction &
Harvest***. Social features, aging (*aging*), ingredient preprocessing, and custom textures are
separated into sequential modular updates (*updates*).

---

## 2. Phase 1: Core Extraction Loop

### 2.1 Station, State Machine, and Vanilla Isolation

**Valid brewing station.** A block is considered a brewing station only if:

1. Its type is `Material.WATER_CAULDRON` with water level ≥ 1, **and**
2. Exactly one block below it is a lit heat source: `CAMPFIRE` (`lit=true`), `SOUL_CAMPFIRE`
   (`lit=true`), or `MAGMA_BLOCK`.

Water level **SHALL be read from block data** (`org.bukkit.block.data.Levelled#getLevel()`); the
block state class is already unavailable in paper-api 26.1, so do not reference that old class name.
A cauldron with partial water is still valid. The vanilla placement chain proves the cauldron can be
placed on top of those three heat sources — see the Technical Appendix, §A.4.

**Vanilla isolation.** Every `PlayerInteractEvent` right-click with main hand on the station is
cancelled, including glass bottles, buckets, regular items, and empty hands. All actions are directed
to the brewing machine; therefore water level does not change due to vanilla interactions.
`CauldronLevelChangeEvent` is still listened to only for giving "station active" feedback when the
player fills the cauldron.

**State cycle (`BrewState`).** The initial state is not `IDLE`: before the first ingredient arrives,
the cauldron **has no entry** in `ActiveCauldronRegistry`.

| State | Enters when | Timer |
| :--- | :--- | :--- |
| `INFUSING` | First valid ingredient inserted; `BrewContext` created in RAM | Not running |
| `BREWING` | Ingredients collected **exactly match** one active recipe; recipe locked | Running since key moment |
| `RUINED` | Ingredient that cannot continue the sequence (including foreign ingredient) in a session already running | Frozen at time of damage |
| `HARVESTED` | Harvest successful; entry removed from registry | Stopped |

`INFUSING` continues until exact match — not just "minimum 2 ingredients". This rule eliminates
ambiguity when two recipes share a prefix; as a safeguard, `RecipeRegistry` **rejects** presets that
load recipes with a prefix-sharing ingredient list (including identical lists), logs an error naming
**both ids**, and still loads the remaining recipes without issues.

**Ingredient matching rules (`RecipeRegistry.evaluate`).** One material is accepted only if a recipe
exists whose ingredients are prefixed by `(collected_ingredient + material)`. Materials that are not
recipe ingredients cannot open a session (message `ingredient-rejected`, item not used); if a session
is already running, any material that does not continue the sequence — including unknown materials —
is consumed and changes the session to `RUINED`. Accepted ingredients are consumed one from the
player's hand and rotate `BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT`. The remaining-ingredient hint in the
Action Bar is deterministic only if exactly one recipe candidate; if multiple recipes share the
current prefix, the hint is shown as `?`.

**Harvesting.** `GLASS_BOTTLE` on a `BREWING` or `RUINED` session gives one potion item, consuming
the bottle, emptying the cauldron to `Material.CAULDRON`, and removing the session. Harvesting on
`INFUSING` is rejected **without** consuming the bottle and **without** changing state.

**Cancellation.** Breaking the cauldron, breaking the heat source, empty `BUCKET` on a cauldron with
an active session, or the heat source going out cancels the session. Ingredients already entered
remain consumed. Feedback: `SMOKE` particles and `BLOCK_FIRE_EXTINGUISH` sound.

**Chunk unload.** `BrewContext` **is not removed** when the chunk is unloaded: the entry only
disappears due to cancellation, harvest, or plugin shutdown. The visual task passes through sessions
whose chunk is not loaded, so there is no `getBlockAt` that forces a chunk load or incorrectly
cancels sessions.

**Shared cauldron.** Any player may add ingredients to a currently active session. The identity of
the brewer recorded on the result item is the player who performed **the harvest**, not the player
who started (`brewer_uuid` and `brewer_name` on the payload).

**Cauldron cap per chunk.** The number of active sessions per chunk is limited by
`max-active-cauldrons-per-chunk` (default 16). New sessions exceeding the limit are rejected
**without** consuming ingredients; the player gets message `cauldron-limit`.

### 2.2 Recipe Matching & Extraction Curve

* Recipes in `recipes.yml` define `ingredients` in sequence (2–3 materials), `ideal_time_seconds`,
  `window_seconds`, `color_hex`, `lore`, and `effects`.
* Effective extraction time is calculated with the monotonic clock `System.nanoTime()` — not
  `System.currentTimeMillis()` — so system clock jumps don't affect results:

$$
\text{effective\_elapsed} = (\text{System.nanoTime()}_{\text{now}} - \text{lockNano}) \times \text{heatMultiplier}$$

* Base multiplier: `CAMPFIRE` `1.0`, `SOUL_CAMPFIRE` `0.75`, `MAGMA_BLOCK` `1.4`; all can be changed
  in `config.yml` via `heat-multipliers`.
* Visual/audio indicators run on a repeating task every `visual-task-interval-ticks` (default 10
  ticks):

| Phase | Condition | Indicator |
| :--- | :--- | :--- |
| Not ripe | `effective < ideal` | `Particle.CLOUD` (white smoke) |
| Ripe window | `ideal ≤ effective ≤ ideal + window` | `Particle.HAPPY_VILLAGER` + `BLOCK_NOTE_BLOCK_CHIME` **once** when the window is first reached |
| Too late / ruined | `effective > ideal + window` or `RUINED` | `Particle.SMOKE` (black smoke) |

Sound and particles are only sent to players within `visual-radius-blocks` (default 24).

### 2.3 Quality Tiers (*Quality Tiers*)

When harvesting with `GLASS_BOTTLE` on a `BREWING` or `RUINED` state:

| Tier | Condition | Item impact |
| :--- | :--- | :--- |
| `WEAK` | `effective < ideal` | Effect duration 50%, liquid color blended 50% to white (pale) |
| `ARTISAN` | `ideal ≤ effective ≤ ideal + window` | Effect duration 100%, full color, glint `setEnchantmentGlintOverride(true)`, lore lists the brewer |
| `BURNT` | `effective > ideal + window` or `RUINED` | Color `#4A3B2C`, effect `NAUSEA` 60 ticks (3 seconds) |

The score is a separate 0–100 value:

$$
\text{score} = \operatorname{round}\bigl(100 \times (1 - \min(1, \frac{|\text{effective} - \text{ideal}|}{\text{ideal}}))\bigr)
$$

Score is exactly 100 only at the ideal instant, and decreases symmetrically away from ideal. Tier is
purely determined by position relative to the window, so changes to the score definition do not affect
the tier.

### 2.4 Payload PDC v1

`BeverageFactory` stores one key `brewing:payload` (`PersistentDataType.STRING`) containing versioned
JSON:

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

`BrewPayload.parse` rejects foreign versions and corrupted payloads as `null` without
throwing an exception, so items with corrupt metadata can still be processed as normal items. The
empty `ext` object in Phase 1 is prepared for `charges` (Update 1.1) and `water_origin` (Update 1.2).

### 2.5 26.x Compatibility Policy

* Compile baseline `paper-api:26.1.+` and `api-version: '26.1'`; the plugin loads on
  26.1/26.2/26.3 and is rejected on servers < 26.1.
* No deprecated / deprecated-for-removal APIs, no NMS, and no reflection into the server
  implementation.
* Adventure comes from the server bundle — not shaded. The forbidden-method list and the bytecode
  evidence are in the Technical Appendix, §A.1.
* The Kotlin standard library comes from the server's library loader (`libraries:` in `plugin.yml`) —
  not shaded. See the Technical Appendix, §A.5.
* Cross-version smoke test: `scripts\smoke-test.ps1` (26.1.2, 26.2, 26.3). A runtime warning appears
  when the server version exceeds the full verification bound; 26.4+ is policy only.

---

## 3. Next Development Roadmap (*Modular Updates*)

After the Phase 1 core mechanics stabilize, the system is developed sequentially without rebuilding
the basic data structures:

### Update 1.1 — *Sensory Ritual & Showcase*

Multi-Sip (3 servings, `charges` in `ext`), Showcase Mode on `ITEM_FRAME`, and a 4-serving Carafe.

### Update 1.2 — *Terroir & Environmental Modifiers*

Morning Dew, `water_origin` in `ext`, Grind/Dry on `GRINDSTONE`/`ITEM_FRAME`.

### Update 1.3 — *Social Ledger & Signature Discovery*

First Discovery, `/brew name`, exclusive glint, Tasting Ledger, Server Almanac (`WRITTEN_BOOK`).

### Update 1.4 — *Visual Polish & Custom Textures*

Full use of `item_model` / `custom_model_data` via `ItemMeta`, optional bitmap HUD, and the RGB
fallback color stays active for players without a resource pack.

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

1. **Zero-NMS** — only `org.bukkit.*` and `io.papermc.paper.*` public; no reflection into server
   internal classes.
2. **Adventure from server bundle** — `Component`/`MiniMessage` without shading.
3. **Kotlin standard library from the server** — declared in `plugin.yml` under `libraries:`, resolved
   by Paper at load time, never bundled in the jar.
4. **Monotonic time** — all brewing delta-time uses `System.nanoTime()`.
5. **Asset-decoupled factory** — `item_model` / `custom_model_data` are optional; when empty, the
   pure vanilla view is used.
6. **Forbidden deprecated APIs** — see the Technical Appendix, §A.1. The Kotlin compiler runs with
   `allWarningsAsErrors`, and the `checkUnusedImports` Gradle task covers unused imports (Kotlin has
   no built-in lint for them).

---

## 5. Resources & Configuration

### 5.1 Resources (`src/main/resources/`)

| File | Primary content |
| :--- | :--- |
| `plugin.yml` | `main: com.server.brewing.BrewingPlugin`, `api-version: '26.1'`, `libraries:` (Kotlin standard library, resolved by the server), command `/brew`, permission `brewing.admin` |
| `config.yml` | `visual-task-interval-ticks: 10`, `max-active-cauldrons-per-chunk: 16`, `visual-radius-blocks: 24`, `heat-multipliers` (1.0 / 0.75 / 1.4) |
| `recipes.yml` | Recipe list: `id`, `display_name`, `ingredients` (2–3), `ideal_time_seconds`, `window_seconds`, `color_hex`, `lore`, `effects`, optional `item_model` / `custom_model_data` |
| `messages.yml` | All MiniMessage: `station-active`, `ingredient-accepted`, `ingredient-rejected`, `recipe-locked`, `session-ruined`, `harvest-rejected`, `harvest-done`, `no-session`, `session-cancelled`, `cauldron-limit`, `beverage.ruined-name`, `status.*`, `lore.*`, `usage`, `no-permission`, `reload-*` |

`/brew reload` reloads all three config files without a restart. Bad recipes are skipped, the error is
logged, and the server stays running.

### 5.2 Verification

The normative requirement set and its scenarios live in [`openspec/specs/`](../openspec/specs/) — that
is the single source of truth for behavior, and this document never restates it.

Executable coverage lives in `src/test/kotlin/com/server/brewing/`:

| Layer | Command |
| :--- | :--- |
| Pure unit tests (JUnit 5) — extraction engine, recipe validation and matching, payload round-trip, config, session state, version detection | `.\gradlew.bat test --no-daemon` |
| Build gate — compiler warnings as errors, unused-import check, jar packaging | `.\gradlew.bat build --no-daemon` |
| Jar audit — no shaded libraries, no `net/minecraft` references | `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` |
| Cross-version load test on Paper 26.1.2 / 26.2 / 26.3 | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` |

Gameplay behavior that cannot be asserted from a unit test — the ruin path, the harvest path, the
single peak chime, and the action-bar ingredient hint — is verified manually on a local Paper 26.1.2
server (`gradlew runServer`).

---

## A. Technical Appendix — Paper 26.x Compatibility & Bytecode Notes

### A.1 Forbidden deprecated / deprecated-for-removal APIs

The `PotionMeta` methods below are **deprecated for removal**
(`@Deprecated(forRemoval = true)` on paper-api 26.1.2) and must not be used:

| Method | Replacement used by plugin | Source |
| :--- | :--- | :--- |
| `PotionMeta#setBasePotionData(PotionData)` | `setBasePotionType(PotionType)` | [Paper javadoc — PotionMeta](https://jd.papermc.io/paper/1.21.11/org/bukkit/inventory/meta/PotionMeta.html) · [paper-api source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#getBasePotionData()` | `getBasePotionType()` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#hasCustomName()` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#getCustomName()` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#setCustomName(String)` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |

> **Note.** Deprecation status was verified directly from paper-api 26.1.2 bytecode (`javap -v`), not
> from other version documentation. `PotionMeta#setCustomPotionName(String)` and
> `#getCustomPotionName()` do **not** carry the deprecated flag on 26.1.2 — both are valid
> `PotionMeta` methods, though the plugin more often uses `ItemMeta#displayName(Component)`, which
> applies to all items.

Other methods deprecated (without the `forRemoval` flag) that remain forbidden:

| Method | Note |
| :--- | :--- |
| `PotionMeta#setMainEffect(PotionEffectType)` | Deprecated since 1.9; the plugin uses `PotionMeta#addCustomEffect` |
| `ItemMeta#setCustomModelData(Integer)` | Deprecated since 1.21.5; the plugin uses `setCustomModelDataComponent(CustomModelDataComponent)` |

Other forbidden APIs for the same reasons:

| API | Replacement | Source |
| :--- | :--- | :--- |
| `PotionEffectType#getByName(String)` | `Registry.EFFECT` (used in `PotionEffectSpec.resolveType`) | [Paper javadoc — PotionEffectType](https://jd.papermc.io/paper/1.21.11/org/bukkit/potion/PotionEffectType.html) |
| `CauldronLevelChangeEvent#getOldLevel()` / `#getNewLevel()` | Read `Levelled#getLevel()` from `getBlock().getBlockData()` and `getNewState().getBlockData()` | [Paper javadoc — CauldronLevelChangeEvent](https://jd.papermc.io/paper/1.21.11/org/bukkit/event/block/CauldronLevelChangeEvent.html) |

**Enforcement.** The Kotlin compiler runs with `allWarningsAsErrors`, so any deprecated Java API called
from Kotlin fails the build — the compiler reports `is deprecated. Deprecated in Java.` for `forRemoval`
and plain deprecations alike. This replaces the old `javac -Xlint:all -Werror` gate and keeps the ban
enforced without extra lint configuration. Kotlin has no unused-import lint, so the `checkUnusedImports`
Gradle task covers that case and is wired into `check`.

### A.2 Verified API facts from bytecode

| Fact | Evidence |
| :--- | :--- |
| `org.bukkit.block.Cauldron` **does not exist** in paper-api 26.1.2 | `javap ... org.bukkit.block.Cauldron` → class not found |
| `Levelled#getLevel()` and `CauldronLevelChangeEvent#getNewState()` exist | `javap -p` on paper-api 26.1.2 |
| `ItemMeta#setItemModel(NamespacedKey)` and `setCustomModelDataComponent(...)` exist and are not deprecated | `javap -v` on paper-api 26.1.2 |
| `Color.fromRGB(int,int,int)` exists | `javap -p` on paper-api 26.1.2 |
| `Registry.EFFECT` is available | `javap -p` on paper-api 26.1.2 |
| `PotionMeta`: 5 methods `forRemoval=true` (`setBasePotionData`, `getBasePotionData`, `hasCustomName`, `getCustomName`, `setCustomName`), 1 deprecated plain (`setMainEffect`) | `javap -v` on paper-api 26.1.2, `Deprecated` flag + `forRemoval` attribute read per method |

### A.3 New release policy

* Releases 26.1–26.3: supported; 26.1/26.2/26.3 are in the automatic smoke test (plugin loading).
* Full verification (gameplay behavior) was done on 26.1 and 26.2. Therefore
  `HIGHEST_TESTED_VERSION = "26.2"`: running on 26.3, the plugin stays active but logs a warning
  naming the server version and the bound 26.2. Evidence in `build\smoke-logs\26.3.log`.
* Releases 26.4+: policy only — the plugin still tries to load, but the runtime warning names that
  version and behavior is not guaranteed.
* The deprecation audit must be repeated for each new Paper release; deprecation status changes go
  into §A.1 before any code uses that API. How to audit:

```powershell
$jp = "C:\Program Files\Java\Eclipse Temurin jdk-25.0.5+8\bin\javap.exe"
& $jp -v -cp "$env:LOCALAPPDATA\Temp\opencode\paper-api\paper-api.jar" org.bukkit.inventory.meta.PotionMeta
```

### A.4 Cauldron placement above heat sources

Verified from Paper 26.1.2 build 74 vanilla bytecode (`javap -c -p` on the Mojang-mapped server jar)
that the "cauldron **on top of** heat source" design model holds:

* `BlockItem.place` performs **no** support-block-based rejection; the only placement gate is
  `BlockState.canSurvive`.
* `BlockItem.mustSurvive()` returns `true`, and `BlockBehaviour.canSurvive` returns `true`
  unconditionally — in 26.x the old "block below must be solid" rule is no longer enforced generally.
* `AbstractCauldronBlock` and `CauldronBlock` do **not** override `canSurvive` (inheriting `true`) and
  do **not** override `updateShape`, so a cauldron does not fall when the block below changes.
* `CampfireBlock.useItemOn` only intercepts items passing `RecipePropertySet.CAMPFIRE_INPUT.test(item)`
  (cookable food). `CAULDRON` is not cooking input, so it returns `TRY_WITH_EMPTY_HAND` and placement
  proceeds normally.
* Consequently `CAULDRON` may be placed directly above `CAMPFIRE`, `SOUL_CAMPFIRE` (same
  `CampfireBlock` class, `spawnParticles=false`), and `MAGMA_BLOCK`. The spec requirement **"Valid
  brewing station"** needs no revision; the fallback "adjacent cauldron + stove marker" is not used.
  The cross-version smoke test remains the regression guard for later releases.

### A.5 Runtime library provisioning

The plugin is written in Kotlin, so the Kotlin standard library must be on the server's plugin
classpath. It is declared in `src/main/resources/plugin.yml`:

```yaml
libraries:
  - org.jetbrains.kotlin:kotlin-stdlib:2.4.21
```

Paper's plugin loader resolves this from Maven Central on first load and caches it locally. The
standard library is **not** bundled in the plugin jar — `scripts\audit-jar.ps1` confirms zero
`org/jetbrains/**` entries. The declared version is the same version the plugin is compiled with, so
the compiler and the runtime agree.

**Operational note.** A server with no outbound network access to Maven Central must pre-seed
`kotlin-stdlib:2.4.21` (and its transitive `org.jetbrains:annotations:13.0`) into the Paper library
cache. This is the only user-visible behavior change introduced by the Kotlin migration.
