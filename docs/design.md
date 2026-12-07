# Artisan Brewing — Design & Technical Specification

**Status:** Phase 1 implemented and verified — 160 unit tests, cross-version smoke test PASS on Paper 26.1.2 / 26.2 / 26.3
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
| `HARVESTED` | Last bottle of the batch drawn; entry removed from registry | Stopped |

`INFUSING` continues until exact match — not just "minimum 2 ingredients". This rule eliminates
ambiguity when two recipes share a prefix; as a safeguard, `RecipeRegistry` **rejects** presets that
load recipes with a prefix-sharing ingredient list (including identical lists), logs an error naming
**both ids**, and still loads the remaining recipes without issues.

**Ingredient matching rules (`RecipeRegistry.evaluate`).** One material is accepted only if a recipe
exists whose ingredients are prefixed by `(collected_ingredient + material)`. The **global ingredient
pool** is the union of the ingredient materials of the *accepted* recipes, computed once when
`recipes.yml` loads. Materials outside that pool are **foreign**: they are rejected **silently**, are
**not** consumed, and never ruin a running `INFUSING` or `BREWING` session. Only a pool ingredient
that fails the prefix match is consumed and moves the session to `RUINED`. Accepted ingredients are
consumed one from the player's hand and return their crafting remainder (the glass bottle of a honey
bottle) to the inventory, or drop it at the player when the inventory is full.

**Spoiled batches refuse ingredients.** Before the registry is consulted at all, the active
session is checked. A `RUINED` session and a `BREWING` session whose effective time passed
`ideal + effectiveWindow` — the burnt band — are **one spoiled state**, defined once in
`BrewContext.isSpoiled(effective, ideal, window)`. A spoiled batch refuses the insertion: the item
**stays in the player's hand**, the session does not change, no second `BrewRuinedEvent` is
published, and the Action Bar shows `feedback.ruined-locked` together with a soft
`BLOCK_FIRE_EXTINGUISH` at volume `0.25`. The same predicate drives the murky `#4A3B2C` surface, the
throttled `SMOKE` wisp, and the burnt potion, so the machine never disagrees with itself. A ruined
session **and** a brew that burned through its window both show `hud.ruined`
`<red>Ruined <gray>• <dark_gray>Burnt`: the machine states the loss instead of pretending the batch
is still drinkable.

**Anti-double-click.** `BrewContext` remembers the timestamp of the last accepted ingredient input.
An input on the same cauldron within **250 ms** of that timestamp is ignored, so a mouse bounce cannot
ruin a freshly locked batch. The window is `CauldronInteractListener.INPUT_DEBOUNCE_NANOS`.

**Hand discipline.** The off hand never feeds the machine. An `OFF_HAND` interaction on a station block
is cancelled at the top of the handler, before any other logic, and the off-hand item is never consumed.
Sneaking with an item that cannot be used at the station cancels the interaction **silently**, so
builders can place blocks around a station without disturbing the brew.

**State-aware empty hand.** An empty main hand is a read-only touch whose answer depends on the
session state. It never shows text:

| State | Answer |
| :--- | :--- |
| no session, heated | `SPLASH` particles + `ENTITY_GENERIC_SPLASH` at volume `0.25`, pitch `1.2`; the cauldron is registered as an idle station |
| no session, not heated | nothing happens, vanilla stays in charge |
| `INFUSING` | **stir**: the liquid-color swirl at the water surface + `ENTITY_GENERIC_SWIM` at volume `0.25`, pitch `1.0` |
| `BREWING` | **stir**: the same swirl with the color of the current tier + `ENTITY_GENERIC_SWIM` |
| `RUINED` | Dark smoke, no text |

The off hand is never read any more. It never feeds the machine, and it no longer hints at the next
ingredient: the recipe stays the player's problem.

**Water potion.** A `POTION` whose base potion type is `WATER`, `MUNDANE`, `THICK`, or `AWKWARD` is
refused with `feedback.refill-blocked` before any recipe evaluation, unless `POTION` is itself declared as
an ingredient in the global pool.

**Harvesting — graduated.** `GLASS_BOTTLE` on a `BREWING` or `RUINED` session gives one potion item and
consumes the bottle, but it removes **one water level** instead of emptying the cauldron. A full cauldron
(level 3) therefore yields up to three bottles in sequence (`3 → 2 → 1 → Material.CAULDRON`), and a
partial cauldron yields exactly the number of levels it has. The extraction clock keeps running between
bottles, so the second bottle of a batch is judged against the same curve as the first. The session is
removed from the registry only when the water reaches 0. Harvesting on `INFUSING` is rejected **without**
consuming the bottle and **without** changing state: the bottle only taps the glass
(`BLOCK_GLASS_HIT`, volume `0.4`, pitch `0.7`) and no text appears. The `batch_index` on the payload
counts up from `1` for every session, whatever water level the cauldron started with.

**Minimum steep threshold.** A `BREWING` session cannot be harvested before `min-steep-ratio` (default
`0.5`) of the recipe's ideal time has passed. The refusal consumes nothing, changes nothing, and shows
`feedback.too-early` in the Action Bar. That hint reads `<#F16D34>Still simmering` and carries **no**
second count: the countdown lives on the status line of the player who is looking at the cauldron, so
the refusal itself never spoils the timing.

**Cancellation.** Breaking the cauldron, breaking the heat source, empty `BUCKET` on a cauldron with
an active session, or the heat source going out cancels the session. Ingredients already entered
remain consumed. Feedback: `SMOKE` particles and `BLOCK_FIRE_EXTINGUISH` sound. The empty `BUCKET` is
the single-action way to cancel **and clear** a batch: it cancels the session, removes it from the
registry, and empties the cauldron to `Material.CAULDRON` in one click. The bucket itself **stays
empty** — infused or burnt brew water cannot be reclaimed as clean water — and the dump is answered
with `ITEM_BUCKET_EMPTY` + `BLOCK_FIRE_EXTINGUISH` at volume `0.4` and the Action Bar notice
`feedback.batch-dumped`. A `WATER_BUCKET` cannot refill a cauldron that has an active session — the
interaction is cancelled and `feedback.refill-blocked` is shown.
(`Material.WATER_BOTTLE` does not exist in paper-api 26.1, so only the bucket is covered.)

**Chunk unload.** `BrewContext` **is not removed** when the chunk is unloaded: the entry only
disappears due to cancellation, harvest, or plugin shutdown. The visual task passes through sessions
whose chunk is not loaded, so there is no `getBlockAt` that forces a chunk load or incorrectly
cancels sessions.

**Shared cauldron.** Any player may add ingredients to a currently active session. The identity of
the brewer recorded on the result item is the player who performed **the harvest**, not the player
who started (`brewer_uuid` and `brewer_name` on the payload).

**Cauldron cap per chunk.** The number of active sessions per chunk is limited by
`max-active-cauldrons-per-chunk` (default 16). New sessions exceeding the limit are rejected
**without** consuming ingredients; the player gets `feedback.cauldron-limit` in the Action Bar.

**Clean water reclaim.** A heated cauldron that carries **no session** is not a brewing machine yet,
so the plugin keeps its hands off it: an empty `BUCKET` or a `GLASS_BOTTLE` right-click is **not
cancelled** and vanilla fills it with clean water. The isolation stays strict as soon as a session
exists (`INFUSING`, `BREWING`, `RUINED`): the bucket dumps the batch and the bottle draws the brew.

**Idle heated cauldrons.** A `WATER_CAULDRON` with water above a lit heat source and no session is an
*idle station*. Its position is tracked in a per-world FastUtil `LongOpenHashSet` inside
`ActiveCauldronRegistry`, so the visual task never scans the world for blocks. The set is filled by
`CauldronLevelChangeEvent`, by `BlockPlaceEvent` and `BlockIgniteEvent` when a heat source appears
under a cauldron, by the end of a session that leaves water behind, and lazily by the first empty-hand
touch. It is **self healing**: the visual task drops an entry whose water emptied, whose heat died, or
whose cauldron broke, and `CauldronLevelChangeEvent` drops it as soon as the last water level is
taken out with a bucket. An idle station releases one `BUBBLE_POP` and a quiet
`BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT` (volume `0.15`, pitch `0.7`) every 20 ticks for the players in
range.

**Scalding.** A heated cauldron hurts the player who stands in it. The check runs inside the visual
task loop — one block lookup per player per tick, no `PlayerMoveEvent` — and asks whether the feet
are inside the water or on the lip of the cauldron: `BrewStation.scaldsFeet(baseY, feetY)` accepts
everything from the bottom of the block up to `baseY + 1.0 − 0.1`, the lip of the rim. A caught player
takes `1.0` damage, hears `BLOCK_FIRE_EXTINGUISH` at volume `0.2` and pitch `1.8`, and sees one
`BUBBLE_POP`. Four kinds of player are spared by `BrewStation.takesScald`: a **sneaking** player, a
player with **fire resistance**, a player whose **boots carry frost walker**, and a player in
**creative** or **spectator** mode. The damage is applied once per visual task tick, so with the
default 10-tick interval a player who stays in the brew loses 4 health per second — stepping out is
the only way out.

**Crosshair-targeted status.** The Action Bar status line belongs to the cauldron the player is looking
at, not to every cauldron nearby. `CauldronVisualTask` resolves `player.getTargetBlockExact(5)` once per
player per tick and only renders the status of the cauldron that block points at. Particles and the
single peak chime stay radius-scoped, because they are diegetic.

**Blind guessing.** Accepting an ingredient and locking a recipe show **no text at all**. The player
reads the machine instead: an accepted ingredient splashes (`ENTITY_GENERIC_SPLASH`, volume `0.35`,
pitch `1.1 + 0.15 × collected ingredients`), two `BUBBLE_POP` particles rise from the surface, and the
liquid color changes. A locked recipe answers with a low simmer
(`BLOCK_BUBBLE_COLUMN_WHIRLPOOL_AMBIENT`, volume `0.45`, pitch `0.85`). The text keys
`ingredient-accepted` and `recipe-locked` no longer exist.

**Zero chat spam.** The listeners never write to chat at all. `sendMessage` is reserved for
`BrewCommand`, because a command answer belongs in chat. Everything else is a sound, a particle, or
an Action Bar line: the refusals that cannot be shown otherwise live in `feedback.*` and own the
Action Bar for 1.5 seconds.

**Session persistence.** On `onDisable()` the plugin writes the active `INFUSING` and `BREWING` sessions
to `plugins/ArtisanBrewing/active-sessions.json` (schema `v: 1`), recording the world UUID, the block
coordinates, the state, the recipe ID, the heat source, the collected ingredients, the number of bottles
already drawn, and `elapsed_nanos = System.nanoTime() - lockNano`. On `onEnable()` the file is read and
**deleted immediately** — consume-on-load, so a crash during startup can never restore the same batch
twice. The lock timestamp is rebuilt as `System.nanoTime() - elapsed_nanos`, so the extraction clock
pauses while the server is down. A session whose world or recipe no longer exists is dropped; a session
in a chunk that is not loaded yet is validated lazily when that chunk loads.

**Lifecycle events.** The extraction lifecycle publishes `BrewLockedEvent`, `BrewRuinedEvent`, and
`BrewHarvestedEvent` from the same call sites that mutate the session, so a listener can never observe a
state the session itself does not have. Each event carries the world UUID, the packed block position, and
the data of that step (recipe ID, tier, score, brewer, batch index).

### 2.2 Recipe Matching & Extraction Curve

* Recipes in `recipes.yml` define `ingredients` in sequence (2–3 materials), `ideal_time_seconds`,
  `window_seconds`, `color_hex`, `lore`, and `effects`.
* Effective extraction time is calculated with the monotonic clock `System.nanoTime()` — not
  `System.currentTimeMillis()` — so system clock jumps don't affect results:

$$
\text{effective\_elapsed} = (\text{System.nanoTime()}_{\text{now}} - \text{lockNano}) \times \text{heatMultiplier}$$

* Base multiplier: `CAMPFIRE` `1.0`, `SOUL_CAMPFIRE` `0.75`, `MAGMA_BLOCK` `1.4`; all can be changed
  in `config.yml` via `heat-multipliers`.
* The ripening window is scaled separately per heat source via `heat-window-multipliers`:
  `CAMPFIRE` `1.0`, `SOUL_CAMPFIRE` `1.25` (wider, +25%), `MAGMA_BLOCK` `0.75` (narrower, −25%).
  A soul campfire is slow but forgiving; a magma block is fast but brittle.

$$
\text{effective\_window} = \text{window\_seconds} \times \text{heatWindowMultiplier}
$$

* Visual/audio indicators run on a repeating task every `visual-task-interval-ticks` (default 10
  ticks):

| Phase | Condition | Indicator |
| :--- | :--- | :--- |
| Not steep enough | `effective < min-steep-ratio × ideal` | Pale `ENTITY_EFFECT` surface + 1 `BUBBLE_POP` |
| Not ripe | `min-steep-ratio × ideal ≤ effective < ideal` | Pale `ENTITY_EFFECT` surface + 1 `EFFECT` wisp |
| Ripe window | `ideal ≤ effective ≤ ideal + effective window` | Saturated `ENTITY_EFFECT` + `HAPPY_VILLAGER`, with `BLOCK_NOTE_BLOCK_CHIME` and a burst of 4 `HAPPY_VILLAGER` **once** when the window is first reached, then one `HAPPY_VILLAGER` every 20 ticks |
| Too late / ruined | `effective > ideal + effective window` or `RUINED` | Murky `ENTITY_EFFECT` surface + 1 `SMOKE` wisp every 30 ticks |

Sound and particles are only sent to players within `visual-radius-blocks` (default 24).

**Diegetic liquid surface.** The water surface of the cauldron carries the state of the brew as color,
not as a number. All color math lives in the pure `SensoryCues` object:

| Session | Surface color |
| :--- | :--- |
| `INFUSING` | Average of the colors of the recipes that still match |
| `BREWING`, raw or weak | Recipe color blended **50% toward white** (pale) |
| `BREWING`, ripe | The **full** recipe color, plus `HAPPY_VILLAGER` particles |
| `BURNT` / `RUINED` | Murky brown `#4A3B2C` |

The tint is cached on the session (`BrewContext.surfaceTint`), so the visual task allocates no `Color`
per tick. The tint carries its `Particle.Spell` as well, built once with the color, and the recipe
carries its own `spell` for the ripe tint whose color is the recipe color. The surface height follows
the water level via `Levelled#getLevel()`.

**Particle set per tier.** Every surface particle uses the tight offsets `0.16 / 0.02 / 0.16`, so nothing
bursts past the cauldron rim:

| Tier | Surface particles |
| :--- | :--- |
| `INFUSING` / raw | `ENTITY_EFFECT` surface tint + 1 `BUBBLE_POP` — **no `CLOUD`** |
| weak | `ENTITY_EFFECT` (50% pale) + 1 `EFFECT` wisp in the surface color |
| ripe | One-time `BLOCK_NOTE_BLOCK_CHIME` + a burst of 4 `HAPPY_VILLAGER`, then saturated `ENTITY_EFFECT` + 1 `HAPPY_VILLAGER` every **20 ticks** |
| burnt / ruined | Murky `ENTITY_EFFECT` surface + 1 `SMOKE` wisp (`extra = 0.01`) every **30 ticks** |

`Particle.EFFECT` carries a `Particle.Spell`, so the wisp wears the color of the brew; Paper rejects the
call with `missing required data class org.bukkit.Particle$Spell` when that data is missing or has the
wrong type. `Particle.ENTITY_EFFECT` carries a plain `org.bukkit.Color`. The `Spell` of the wisp is
built once — on the recipe for the ripe tint, on the cached session tint otherwise — so the 10-tick
loop never allocates particle data.

The cadence lives in `SensoryCues.smokeDue` and `SensoryCues.artisanPulseDue`, driven by a per-session
tick counter (`BrewContext.advanceVisualTicks`), so the rhythm survives a changed task interval.

**Acoustic curve.** The bubbling tells the player how far the brew has come without a number:

| Tier | `BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT` pitch |
| :--- | :--- |
| Raw | `0.6` |
| Weak | Linear `0.9` → `1.4` across the weak band |
| Ripe | `1.6`, plus `BLOCK_LAVA_POP` at volume `0.4` during the final 15% of the ripe window |

**Blind timing.** The status never names the next ingredient, shows no `?` marker, and carries no bar.
While the brew is still simmering it counts down: `hud.simmering` is
`<#F16D34>Simmering <gray>(<remaining>s)`, where `<remaining>` is the whole seconds left until the
minimum steep threshold. That countdown is shown **only** in the Action Bar of a player whose crosshair
targets that cauldron, so a player who walks past never learns the timing of a brew they are not
looking at. From the minimum steep threshold up to the ripe tier every tier — weak and ripe — shows
the same neutral `hud.ready` `<#F16D34>Brewing <gray>• <white>Ready to bottle`, so the ripe moment
has to be read from the liquid color, the bubble pitch, and the particles instead of from the Action
Bar. A burnt or ruined session shows `hud.ruined` `<red>Ruined <gray>• <dark_gray>Burnt`. Only
`hud.infusing`, `hud.ready`, `hud.ruined`, and `feedback.too-early` are placeholder-free, so they are
compiled once; `hud.simmering` is rendered per tick because its countdown changes.

**Action Bar priority.** A transient interaction message (`feedback.too-early`, `feedback.refill-blocked`,
`feedback.batch-dumped`, `feedback.ruined-locked`, `feedback.cauldron-limit`) owns the
Action Bar for **1.5 seconds**. `HudPriorityLock` stores the hold per player under
`uuid.mostSignificantBits xor uuid.leastSignificantBits` in a `Long2LongOpenHashMap`, so the visual
task skips the status line while a transient message is alive.

**Adaptive particle LOD.** When a chunk holds **more than 6** active cauldrons, each of them drops from
4 surface particles to 1, so a dense café keeps its frame rate. The count comes from
`ActiveCauldronRegistry.countInChunk` on the packed chunk position. An **idle** cauldron counts its
idle neighbours too (`cauldronsInChunk`): in a crowded chunk it bubbles every **40 ticks** instead of
every 20, and it stays silent.

**One place for the feel.** Every sound volume, sound pitch, particle offset, particle count, and
cadence of the plugin lives in the pure `SensoryCues` object, so the tuning of the machine is decided
in one file and is unit-testable without a server.

### 2.3 Quality Tiers (*Quality Tiers*)

When harvesting with `GLASS_BOTTLE` on a `BREWING` or `RUINED` state:

| Tier | Condition | Item impact |
| :--- | :--- | :--- |
| `RAW` | `effective < min-steep-ratio × ideal` | Never produces an item — the harvest is refused before the tier is built |
| `WEAK` | `min-steep-ratio × ideal ≤ effective < ideal` | **First** recipe effect only, duration 50%, liquid color blended 50% to white (pale) |
| `ARTISAN` | `ideal ≤ effective ≤ ideal + effective window` | **Every** recipe effect, duration 100%, full color, glint `setEnchantmentGlintOverride(true)` |
| `BURNT` | `effective > ideal + effective window` or `RUINED` | Color `#4A3B2C`, effect `NAUSEA` 300 ticks (15 seconds) |

**Item lore.** The lore of a finished bottle tells the story in five lines: the recipe flavor text in
italic gray, a blank line, one merged line with the tier name, the score, and the precision bonus, the
heat source in title case, and the brewer. The data lines are plain (`<!i>`), the flavor line stays
italic, and **no lore line carries a second count** — once the bottle is drawn, the timing stays a
guess. The names come from `QualityTier.displayName` and `HeatSource.displayName`, so `BURNT` reads as
`Burnt Sludge` and `MAGMA_BLOCK` as `Magma Block`. The score is filled with
`Placeholder.unparsed("score", …)`; `<score>` is a tag MiniMessage knows on its own, so `MessageConfig`
lists it as a reserved placeholder and renders the line on demand instead of compiling it.

**Effect synergy.** The tier decides *how many* effects the drink carries, not only how strong they are.
`WEAK` carries only the first effect in the recipe's `effects` list at half duration, `ARTISAN` carries
every effect at full duration. Because the shipped presets declare at least two distinct effects each,
the difference between the tiers is visible in game rather than being a number on the lore.

**High precision.** An `ARTISAN` result whose score reaches `high-precision-threshold` (default `95`)
extends every effect duration by `high-precision-duration-multiplier` (default `1.25`), marks the item
name and lore with `★`, and records `potency_bonus` in the payload `ext`. High precision is decided by
score, so it is independent of the window multiplier.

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
  "ext": {
    "batch_index": 1,
    "potency_bonus": 1.25
  }
}
```

`BrewPayload.parse` rejects foreign versions and corrupted payloads as `null` without
throwing an exception, so items with corrupt metadata can still be processed as normal items. The `ext`
object carries `batch_index` (the 1-based index of the bottle inside its batch) on every harvested
bottle and `potency_bonus` on every high-precision bottle; it stays empty for a ruined item that never
had a recipe. It is also the extension point prepared for `charges` (Update 1.1) and `water_origin`
(Update 1.2).

### 2.5 26.x Compatibility Policy

* Compile baseline `paper-api:26.1.+` and `api-version: '26.1'`; the plugin loads on
  26.1/26.2/26.3 and is rejected on servers < 26.1.
* No deprecated / deprecated-for-removal APIs, no NMS, and no reflection into the server
  implementation.
* Adventure comes from the server bundle — not shaded. The forbidden-method list and the bytecode
  evidence are in the Technical Appendix, §A.1.
* The Kotlin standard library comes from the server's library loader (`libraries:` in `plugin.yml`) —
  not shaded. See the Technical Appendix, §A.5.
* The primitive collection library `it.unimi.dsi:fastutil` comes from the Paper server runtime —
  not shaded. See the Technical Appendix, §A.5.
* Cross-version smoke test: `scripts\smoke-test.ps1` (26.1.2, 26.2, 26.3). A runtime warning appears
  when the server version exceeds the full verification bound; 26.4+ is policy only.
* Test servers start with `-Doshi.util.wmi.timeout=2000` (`scripts\smoke-test.ps1` and the Gradle
  `runServer` task). Paper 26.1.2 preloads the crash report synchronously, and OSHI's WMI query
  blocks forever on a host with an unhealthy WMI service, which would hang the server before the
  plugin loads. The cap makes the query fail fast instead.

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
├── BrewingPlugin.kt                     // Entry point, lifecycle, wiring, reload, session restore, version warning
├── command/
│   └── BrewCommand.kt                   // /brew reload (permission brewing.admin)
├── config/
│   ├── BrewPayload.kt                   // versioned JSON v1 + tolerant parser
│   ├── MessageConfig.kt                 // messages.yml → MiniMessage, static messages compiled once
│   ├── PluginConfig.kt                  // config.yml (interval, cap, radius, heat + window multipliers, steep ratio, precision)
│   ├── PotionEffectSpec.kt              // potion effects + resolver Registry.EFFECT
│   ├── Recipe.kt                        // recipe data class + prefix matching
│   └── RecipeRegistry.kt                // loader/validator + evaluate() matching
├── event/
│   ├── BrewHarvestedEvent.kt            // lifecycle event: one bottle drawn
│   ├── BrewLockedEvent.kt               // lifecycle event: recipe locked
│   └── BrewRuinedEvent.kt               // lifecycle event: session ruined
├── state/
│   ├── ActiveCauldronRegistry.kt        // sessions by packed position + per-chunk cap + idle heated cauldrons (FastUtil primitive maps)
│   ├── BrewContext.kt                   // state, ingredients, nanotime, batch counter, flag peakAnnounced, input debounce, surface tint cache, spoiled state, visual tick counter
│   ├── BrewState.kt                     // INFUSING, BREWING, RUINED, HARVESTED
│   ├── PackedBlockPos.kt                // inline value class: X/Y/Z packed into one Long
│   ├── PackedChunkPos.kt                // inline value class: chunk X/Z packed into one Long
│   └── SessionPersistence.kt            // active-sessions.json write + consume-on-load read
├── engine/
│   ├── BeverageFactory.kt               // PotionMeta RGB, lore, PDC, tier effect plan, optional model
│   ├── BrewStation.kt                   // WATER_CAULDRON + Levelled + heat source detection + surface height + scald geometry
│   ├── ExtractionEngine.kt              // effective time, tier, burnt band, score (pure, no Bukkit)
│   ├── HeatSource.kt                    // enum heat source + default speed and window multipliers
│   ├── QualityTier.kt                   // RAW, WEAK, ARTISAN, BURNT
│   └── SensoryCues.kt                   // volumes, pitches, particle geometry, cadence, liquid color blending (pure, no Bukkit state)
├── listener/
│   ├── CauldronInteractListener.kt      // ingredient input, touch, harvest, cancellation, clean water reclaim, vanilla isolation
│   └── CauldronProtectionListener.kt    // cauldron/heat source break + idle station tracking
└── task/
    ├── CauldronVisualTask.kt            // particles/audio, idle bubbles, crosshair-targeted status word, scalding, consistency sweep
    └── HudPriorityLock.kt               // Action Bar priority hold per player (FastUtil primitive map)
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
| `config.yml` | `visual-task-interval-ticks: 10`, `max-active-cauldrons-per-chunk: 16`, `visual-radius-blocks: 24`, `min-steep-ratio: 0.5`, `high-precision-threshold: 95`, `high-precision-duration-multiplier: 1.25`, `heat-multipliers` (1.0 / 0.75 / 1.4), `heat-window-multipliers` (1.0 / 1.25 / 0.75) |
| `recipes.yml` | Recipe list: `id`, `display_name`, `ingredients` (2–3), `ideal_time_seconds`, `window_seconds`, `color_hex`, `lore`, `effects` (at least two distinct effects per shipped preset), optional `item_model` / `custom_model_data` |
| `messages.yml` | All MiniMessage in four sections: `hud.*` (the status words and the simmering countdown), `feedback.*` (the five refusals), `command.*` (the `/brew reload` answers), `item.*` (beverage name and lore). Placeholder-free messages are compiled into immutable components on load, so the Action Bar costs no parsing per tick |

`/brew reload` reloads all three config files without a restart. Bad recipes are skipped, the error is
logged, and the server stays running.

**Message layout and compilation.** `messages.yml` is split into four sections so a key says where it
belongs: `hud.*` for the crosshair-targeted status word, `feedback.*` for the refusals that own the
Action Bar for a moment, `command.*` for the `/brew reload` answers, and `item.*` for the beverage name
and lore. The old sections are gone: `inspect.*`, `action.*`, and `system.*` no longer exist, and with
them the flat keys `station-ready`, `station-unheated`, `stir`, `not-locked`, and `harvested`. The
machine says everything else with sound and particles.

`MessageConfig` inspects every entry while loading: a text without a placeholder is deserialized once
into an immutable `Component` and reused for every later showing, so the per-tick Action Bar update
costs no MiniMessage parsing. A text with a placeholder — `hud.simmering`, `feedback.cauldron-limit`,
`command.reload-ok`, and friends — is rendered on demand with a `TagResolver` for that call. A reload
recompiles the whole set.

### 5.2 Verification

The normative requirement set and its scenarios live in [`openspec/specs/`](../openspec/specs/) — that
is the single source of truth for behavior, and this document never restates it.

Executable coverage lives in `src/test/kotlin/com/server/brewing/`:

| Layer | Command |
| :--- | :--- |
| Pure unit tests (JUnit 5) — extraction engine, recipe validation and matching, ingredient pool separation, input debounce, the unified spoiled state on ruined and burnt batches, idle cauldron tracking, sequential batch index on partial cauldrons, sensory pitch/color/cadence cues, splash pitch and particle geometry, the scald geometry and the spared players, the nausea duration of a burnt brew, the cached particle data, message compilation and the four-section layout, HUD priority lock, payload round-trip, config, session state, packed coordinates, session persistence, version detection | `.\gradlew.bat test --no-daemon` |
| Build gate — compiler warnings as errors, unused-import check, jar packaging | `.\gradlew.bat build --no-daemon` |
| Jar audit — no shaded libraries, no `net/minecraft` references | `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` |
| Cross-version load test on Paper 26.1.2 / 26.2 / 26.3 | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` |

Gameplay behavior that cannot be asserted from a unit test — the ruin path, the graduated harvest path,
the clean water reclaim, the idle bubbles, the single peak chime, the simmering countdown, the
crosshair-targeted status word, and the scalding of a player who stands in the brew — is verified
manually on a local Paper 26.1.2 server (`gradlew runServer`).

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
| `LivingEntity#getTargetBlockExact(int)` exists and is **not** deprecated | `javap -v` on paper-api 26.1.2 — the method carries only `@Nullable`, no `Deprecated` attribute |
| `Material.WATER_BOTTLE` **does not exist** in paper-api 26.1.2 | `javap ... org.bukkit.Material` → no such constant; `WATER_BUCKET`, `BUCKET`, and `GLASS_BOTTLE` are present |
| `Sound.BLOCK_BUCKET_EMPTY` **does not exist** in paper-api 26.1.2 — the bucket sound is `Sound.ITEM_BUCKET_EMPTY` | `javap ... org.bukkit.Sound` → `ITEM_BUCKET_EMPTY`, `ITEM_BUCKET_EMPTY_AXOLOTL/_FISH/_LAVA/_POWDER_SNOW/_TADPOLE`, `ITEM_BUCKET_FILL` |
| `Particle.BUBBLE_POP`, `Particle.EFFECT`, `Particle.ENTITY_EFFECT`, `Particle.HAPPY_VILLAGER`, `Particle.SMOKE`, `Particle.SPLASH` exist in paper-api 26.1.2 | `javap ... org.bukkit.Particle` |
| `Particle.EFFECT` and `Particle.INSTANT_EFFECT` carry a `Particle$Spell` data object, `Particle.ENTITY_EFFECT` carries an `org.bukkit.Color`, and `Particle.Spell(Color, float)` is public | `javap -p` on paper-api 26.1.2 and a probe that printed `Particle#getDataType()`; `javap -c` on `org.bukkit.craftbukkit.CraftParticle` of the Paper 26.1.2 server jar shows `missing required data %s` when the data is null or of the wrong type |
| `Sound.BLOCK_GLASS_HIT`, `Sound.ENTITY_GENERIC_SWIM`, `Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT`, `Sound.ITEM_BUCKET_EMPTY` exist in paper-api 26.1.2 | `javap ... org.bukkit.Sound` |
| `Sound.BLOCK_FIRE_EXTINGUISH`, `PotionEffectType.FIRE_RESISTANCE`, and `Enchantment.FROST_WALKER` exist and carry no `Deprecated` attribute in paper-api 26.1.2 | `javap -v` on paper-api 26.1.2 |
| `Entity#damage(double)`, `HumanEntity#getGameMode()`, `LivingEntity#hasPotionEffect(PotionEffectType)`, `PlayerInventory#getBoots()`, and `ItemStack#getEnchantmentLevel(Enchantment)` exist and are not deprecated in paper-api 26.1.2 | `javap -p` on paper-api 26.1.2 |
| `PlayerInventory#getBoots()` returns a non-null `ItemStack` (an empty stack, not `null`), so the frost walker check reads the enchantment level directly | the Kotlin compiler reported `Condition is always 'true'` for a `boots != null` check |
| `Bukkit.getCurrentTick()` exists in paper-api 26.1.2 and is used for the idle bubble cadence, so the 20-tick rhythm does not depend on the visual task interval | `javap ... org.bukkit.Bukkit` |
| `it.unimi.dsi.fastutil.longs.LongOpenHashSet` exposes `add(long)`, `remove(long)`, `contains(long)`, `iterator()`, and `toLongArray()` in fastutil 8.5.18 | `javap ... it.unimi.dsi.fastutil.longs.LongOpenHashSet` and `LongCollection` |
| Lighting a campfire fires `BlockIgniteEvent` **before** the block turns lit, so the idle station above it is registered optimistically and the self healing check of the visual task drops it again if the ignition was cancelled | `javap -c -p` on `net.minecraft.world.level.block.CampfireBlock` of the Paper 26.1.2 server jar |
| `CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL` is the bucket being filled **from** the cauldron, `BUCKET_EMPTY` is the bucket being emptied **into** it | `javap -c -p` on `net.minecraft.core.cauldron.CauldronInteractions` of the Paper 26.1.2 server jar |
| `it.unimi.dsi:fastutil:8.5.18` is a compile-scope dependency of paper-api and is present in the Paper runtime library folder | `gradlew dependencies --configuration compileClasspath`; `<run-dir>\libraries\it\unimi\dsi\fastutil\8.5.18\fastutil-8.5.18.jar` |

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

### A.6 Primitive collections from the server runtime

The session registry is keyed by packed coordinates and stores them in primitive maps, so it uses
`it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap` and `Long2IntOpenHashMap` instead of
`HashMap<BlockKey, …>`. fastutil is a **compile-scope dependency of `paper-api`**, and Paper ships it
in its own runtime library folder:

```text
<server-run-dir>\libraries\it\unimi\dsi\fastutil\8.5.18\fastutil-8.5.18.jar
```

The plugin therefore never bundles a copy of it — `scripts\audit-jar.ps1` confirms zero `it/**`
entries in the jar. `ActiveCauldronRegistry` is constructed during `onEnable()`, so a missing class
fails the cross-version smoke test immediately instead of failing later during a live session.
