# Artisan Brewing — Design & Technical Specification

**Status:** v0.9.0 *Terroir & Mortar* — the unit suite and the smoke test on Paper 26.1.2 / 26.2 / 26.3 pass
**Baseline:** PaperMC 26.1+ (`api-version: '26.1'`), Java 25, Kotlin 2.4.21, Gradle 9.9.3
**Contract:** `openspec/specs/` is the **sole normative source**. `docs/DESIGN.md` and `docs/ROADMAP.md` are narrative and never override it; when they disagree, the spec wins.

## 1. Architecture

A water cauldron over a heat source becomes a timed thermal-extraction brewing station: the player forages ingredients, reads the machine by eye and ear, and pulls a bottle at the right moment. No client mod, no resource pack, no NMS. Visuals are vanilla-first — liquid colour via `PotionMeta` RGB, optional glint via `setEnchantmentGlintOverride`, particles, procedural audio. The machine answers with sound, particles, and liquid colour; during play text only ever appears in the Action Bar, never in chat — only the administrator commands answer in chat. Every behavioural rule lives in `openspec/specs/` with its scenarios — the specs win on any conflict.

The loop is one sentence: **insert → lock → wait → pull**. A `BrewContext` holds the session in RAM, `ExtractionEngine` turns elapsed time into a tier, `BeverageFactory` turns a tier into an item.

## 2. Core Extraction Loop

### 2.1 Stations: active versus idle

A block is a **valid brewing station** only if it is a `WATER_CAULDRON` with water level ≥ 1 and exactly one block below it is a lit heat source: `CAMPFIRE` (`lit=true`), `SOUL_CAMPFIRE` (`lit=true`), or `MAGMA_BLOCK`. Water level is read from block data (`Levelled#getLevel()`); the block state class `org.bukkit.block.Cauldron` no longer exists in paper-api 26.1.

| | **Idle station** (no session) | **Active session** (`INFUSING`, `BREWING`, `RUINED`) |
| :--- | :--- | :--- |
| Empty `BUCKET` / `GLASS_BOTTLE` | **vanilla** — takes clean water | `BUCKET` dumps the batch, `GLASS_BOTTLE` harvests one bottle |
| `WATER_BUCKET` / plain water potion | **vanilla** — pours clean water in, level `1 → 2 → 3` | refused with `feedback.refill-blocked` |
| Ingredient | starts a session | is matched against the recipe |
| Empty hand | splash particle + sound | stir swirl, or dark smoke when ruined |
| Surface | one `BUBBLE_POP` + quiet ambient sound every 20 ticks | the brew colour, wisps, celebration, smoke |

Unheated cauldrons, `LAVA_CAULDRON`, and `POWDER_SNOW_CAULDRON` stay **100% vanilla**.

Idle stations are tracked per world in a FastUtil `LongOpenHashSet` inside `ActiveCauldronRegistry`, so the visual task never scans the world for blocks. The set is filled by `CauldronLevelChangeEvent`, by `BlockPlaceEvent` and `BlockIgniteEvent` when a heat source appears underneath, by the end of a session that leaves water behind, and lazily by the first empty-hand touch. It is **self healing**: an entry is dropped when the water empties, the heat dies, or the cauldron breaks.

The off hand never feeds the machine: an `OFF_HAND` interaction on a station block is cancelled before any other handling, and the off-hand item is never consumed. Sneaking with an item that cannot be used at the station cancels the interaction silently, so builders can work around a brew.

**Scalding.** A heated cauldron hurts the player who stands in it. The check runs inside the visual task loop — one block lookup per player per tick, no `PlayerMoveEvent` — and asks whether the feet are inside the water or on the rim: `BrewStation.scaldsFeet` accepts everything from the bottom of the block up to `baseY + 1.05`. A caught player takes **1.0 damage** per visual tick, hears `BLOCK_FIRE_EXTINGUISH` at volume `0.2` and pitch `1.8`, and sees one `BUBBLE_POP`. Under vanilla's 20-tick invulnerability frames that works out to 1 HP per second. Only three kinds of player are spared: **fire resistance**, **boots with frost walker**, and **creative or spectator** mode. Sneaking does **not** spare anyone — the brew keeps boiling.

### 2.2 State machine and matching

| State | Enters when | Timer |
| :--- | :--- | :--- |
| `INFUSING` | first valid ingredient inserted; `BrewContext` created in RAM | not running |
| `BREWING` | collected ingredients match exactly one recipe; recipe locked | running since the lock |
| `RUINED` | a pool ingredient cannot continue the sequence | frozen at the time of damage |
| `HARVESTED` | last bottle of the batch drawn; entry removed from the registry | stopped |

Before the first ingredient there is **no entry** in the registry — the cauldron is simply idle. `RecipeRegistry` rejects a preset in which one recipe's ingredient list prefixes another's (including identical lists), logs an error naming **both ids**, and still loads the remaining recipes.

One material is accepted only if a recipe exists whose ingredient list is prefixed by `(collected + material)`. The **global ingredient pool** is the union of the ingredient materials of the accepted recipes, computed once when `recipes.yml` loads. A material **outside** the pool is foreign: rejected silently, **not** consumed, never ruins a session. A **pool** material that fails the prefix match is consumed and moves the session to `RUINED`. An accepted ingredient is consumed one from the hand and returns its crafting remainder to the inventory, or drops it at the player when the inventory is full.

A **spoiled** batch — a `RUINED` session, or a `BREWING` session past `ideal + effective window` — refuses every ingredient before the registry is consulted: the item stays in the hand, the session does not change, no second `BrewRuinedEvent` is published, and the Action Bar shows the refusal — `feedback.ruined-locked` for a ruined batch, `feedback.burnt-locked` for a burnt one. The predicate is defined once, in `BrewContext.isSpoiled`, and drives the ingredient guard, the surface colour, the smoke, the status word, and the burnt potion. An input within **250 ms** of the last accepted one is ignored, so a mouse bounce cannot ruin a fresh batch.

### 2.3 Extraction curve, tiers, and score

Extraction time uses the monotonic clock `System.nanoTime()`, never wall-clock time:

$$\text{effective} = (\text{now} - \text{lockNano}) \times \text{heatMultiplier} \qquad \text{effectiveWindow} = \text{window\_seconds} \times \text{heatWindowMultiplier}$$

| Heat source | Speed multiplier | Window multiplier |
| :--- | :--- | :--- |
| `CAMPFIRE` | 1.0 | 1.0 |
| `SOUL_CAMPFIRE` | 0.75 (slower, more forgiving) | 1.25 (wider) |
| `MAGMA_BLOCK` | 1.4 (faster, brittle) | 0.75 (narrower) |

Both multipliers are configurable in `config.yml`.

- `RAW` — `effective < min-steep-ratio × ideal` (default `0.5`): never produced, the harvest is refused.
- `WEAK` — threshold ≤ `effective` < `ideal`: first recipe effect only, 50% duration, colour blended 50% to white.
- `ARTISAN` — `ideal` ≤ `effective` ≤ `ideal + effectiveWindow`: every recipe effect, full colour, glint.
- `BURNT` — past the window, or `RUINED`: colour `#4A3B2C`, `NAUSEA` for 300 ticks (15 s).

The score follows the tier band, not the distance to the ideal time:

$$\text{weak} = \operatorname{round}\bigl(40 + 29 \times \tfrac{\text{effective} - \text{minSteep}}{\text{ideal} - \text{minSteep}}\bigr) \qquad \text{artisan} = \operatorname{round}\bigl(100 - 30 \times \tfrac{\text{effective} - \text{ideal}}{\text{effectiveWindow}}\bigr)$$

A burnt or ruined brew has no score at all (0), a weak brew runs from 40 at the steep threshold up to 69 at the ideal time, and an artisan brew runs from 100 at the ideal time down to 70 at the end of the window.

The duration of an artisan brew follows the same score, and the scale has no gap in it:

$$\text{artisanMultiplier} = 0.90 + (\text{highPrecisionMultiplier} - 0.90) \times \tfrac{\text{score} - 70}{30}$$

A brew that just entered the artisan band lasts 0.90 times the length of the recipe, a perfect brew lasts `high-precision-duration-multiplier` times (default 1.25), and every brew in between lies on the line between them. The scaled duration of every effect is recorded as `base_duration_ticks`, so a sip carries exactly the dose of the brew it came from.

`high-precision-threshold` (default 95) is only a mark: an `ARTISAN` result at or above it carries the `★` in its name and lore and records `potency_bonus` on the payload, but the mark itself never changes a duration.

### 2.4 Feedback

The Action Bar belongs to the cauldron the player is looking at: `CauldronVisualTask` resolves `player.getTargetBlockExact(5)` once per player per tick. Particles and sounds are radius-scoped (default 24 blocks) because they are diegetic.

| Tier | Surface |
| :--- | :--- |
| `INFUSING` / raw | pale `ENTITY_EFFECT` surface + one `BUBBLE_POP` — never a cloud |
| weak | pale surface + one `EFFECT` wisp in the surface colour |
| ripe | one-time chime + a burst of four `HAPPY_VILLAGER`, then saturated surface + one villager every 20 ticks |
| burnt / ruined | murky surface + one `SMOKE` wisp every 30 ticks |

Every surface particle uses the tight offsets `0.16 / 0.02 / 0.16`, so nothing bursts past the rim. `Particle.EFFECT` carries a `Particle.Spell`, built once with the colour — on the recipe for the ripe tint, on the cached session tint otherwise — so the loop allocates no particle data. Paper rejects a missing or mistyped particle data object with `missing required data class org.bukkit.Particle$Spell`.

The acoustic curve tells the player how far the brew has come without a number: bubble pitch `0.6` while raw, rising linearly from `0.9` to `1.4` across the weak band, `1.6` at the ripe tier, plus a lava pop during the final 15% of the ripe window.

The status word never spoils the recipe. A raw brew shows `hud.simmering` with the whole seconds left, and only to a player who looks at the cauldron; a weak or ripe brew shows the same neutral `hud.ready` `Brewing • Ready to bottle` with no second count. A ruined batch shows `hud.ruined` `Ruined • Spoiled`, and a burnt batch shows `hud.burnt` `Ruined • Burnt`. A transient refusal (`feedback.*`) owns the Action Bar for **1.5 seconds** through `HudPriorityLock`, so the status line cannot overwrite it, and a refusal to pull a raw brew reads `Still simmering` with no countdown — the timing stays a guess. A spoiled batch also refuses every ingredient with its own words: a ruined batch reads `This batch is spoiled…` and a burnt batch reads `This brew burned through its window…`.

Every sound volume, sound pitch, particle offset, particle count, and cadence lives in the pure `SensoryCues` object, so the feel of the machine is tuned in one file and testable without a server. In a chunk with more than six cauldrons the surface particle count drops from four to one, and idle cauldrons bubble every 40 ticks instead of 20 and stay silent.

### 2.5 Terroir: the environment of a brew

The traits are sampled **once**, when the recipe locks and the session enters `BREWING`, and frozen for the whole session. The sample is stored in the session and copied into the `ext.env` entry of every bottle. No trait ever promotes a tier: a `WEAK` brew stays between 40 and 69, an `ARTISAN` brew between 70 and 100, and no modifier changes the tier itself.

| Trait | Condition | Effect | Cap |
| --- | --- | --- | --- |
| `NETHER` | world environment is `NETHER` | speed ×1.25, window ×0.75 | score +3 and potency +0.15, only for `ARTISAN`; duration never exceeds ×1.40 |
| `RAINWATER` | the cauldron holds rain water | window ×1.25 | with `HIGH_ALTITUDE`, window ×1.35 |
| `HIGH_ALTITUDE` | cauldron at or above `terroir.high-altitude-y` (200) | window ×1.25 | with `RAINWATER`, window ×1.35 |
| `FULL_MOON` | the day count of the world is a multiple of eight | score +3 | with `THUNDERSTORM`, score +5 |
| `THUNDERSTORM` | the world has an active thunderstorm | score +3 | with `FULL_MOON`, score +5 |

The two timing traits (`RAINWATER` and `HIGH_ALTITUDE`) together cap the window multiplier at ×1.35. The two quality traits (`FULL_MOON` and `THUNDERSTORM`) together cap the score bonus at +5. Only `NETHER` adds a potency bonus, and it is capped at ×1.40 total duration multiplier.

On lock, the system answers with two particles per active trait, three when exactly one trait is active, never more than nine in total, spread by an offset of 0.18. The trait particles are: `SOUL_FIRE_FLAME` for `NETHER`, `FALLING_WATER` for `RAINWATER`, `SNOWFLAKE` for `HIGH_ALTITUDE`, `END_ROD` for `FULL_MOON`, and `ELECTRIC_SPARK` for `THUNDERSTORM`. The finished bottle lore names the traits in one qualitative line without a number. `/brew info` prints every field of `ext.env` for debugging.

### 2.6 Rain water provenance

A cauldron filled by `NATURAL_FILL` during a storm, with open sky above it, is marked as rain water. The mark lives in memory only: a per-world `LongOpenHashSet` of packed block positions inside `ActiveCauldronRegistry`; no new file is written to disk.

When the cauldron empties, breaks, or receives water from a bucket or bottle, the rain water mark ends. A vessel that scoops from a rain water cauldron carries `ext.water_origin` with value `rainwater`; plain water carries no origin entry. Rain water stays rain water only when it meets rain water: an empty vessel takes the origin of the water that arrives, plain water mixed into rain water drops the origin, and a vessel poured back into a cauldron gives the origin back to the cauldron.

### 2.7 Preparations

`preparations.yml` declares, for every preparation, the base material, the kind (`crushed` or `dried`), the station that produces it, the persistent data tag the result carries, and its optional `item_model`.

A `crushed` preparation is produced at a shapeless recipe in a Crafting Table and by a stonecutting recipe at the Stonecutter. A `dried` preparation is produced at a smoking recipe with 100 ticks cooking time in a Campfire or Smoker. The shipped preparations are `WHEAT:crushed` (tag `wheat_crushed`) and `APPLE:dried` (tag `apple_dried`).

One matcher resolves every item: the ingredient key of a raw item is its material (`WHEAT`), the key of a prepared item is the material and its kind separated by a colon (`WHEAT:crushed`). An item with an unknown preparation tag is not an ingredient at all. The recipe keys are `artisanbrewing:prep_<tag>_<station>`. The shipped preparation recipe is `crushed_honey_tea` (WHEAT:crushed + HONEY_BOTTLE).

On the first interaction with a valid brewing station (a `CAULDRON` with water level ≥ 1 over a lit heat source: `CAMPFIRE`, `SOUL_CAMPFIRE`, or `MAGMA_BLOCK`), the plugin discovers all recipes with keys `artisanbrewing:prep_*` and `artisanbrewing:vessel_*` in the vanilla recipe book, once per player. The flag lives in the player persistent data container. No plugin interface is opened.

### 2.8 Harvesting and the item

`GLASS_BOTTLE` on a `BREWING` or `RUINED` session gives one bottle and consumes the glass, but it removes **one water level**: a full cauldron yields up to three bottles from one batch, and the extraction clock keeps running between them. Harvesting on `INFUSING` is rejected without consuming the bottle — the bottle only taps the glass (`BLOCK_GLASS_HIT`, volume `0.4`, pitch `0.7`).

The lore of a finished bottle tells the story in six lines: the recipe flavour text in italic gray, a blank line, one merged line with the tier name, the score, and the precision bonus, the heat source in title case, the terroir traits line (when active), and the brewer. The statistic lines carry no italic decoration and **no lore line carries a second count**. `<score>` is a tag MiniMessage knows on its own, so `MessageConfig` lists it as a reserved placeholder and resolves it with `Placeholder.unparsed`.

Potion effects are built with the explicit visibility flags `ambient = false`, `particles = true`, `icon = true`, so the inventory shows the dark-gray potion border instead of the beacon style one, the status icon appears in the top right of the screen, and the swirl particles blend with the effects of any other active potion. The flags are set explicitly because the three argument constructor of Paper 26.1 assumes an ambient effect.

A drink item carries the full dose of every effect stored in the potion metadata: a sip is one full dose, so a pour into an empty vessel and a decant never cut the power of a brew. The lore of every brewed drink shows one pip per slot (`◉` for remaining, `○` for consumed); the slots of a vessel are the capacity of its preset, so the pip count never grows past it. When a player drinks one sip, the consumed item is replaced by the same drink carrying one sip less and an updated pip lore. The last sip of a custom vessel leaves the empty custom vessel; a standard drink of one sip leaves a plain glass bottle.

Every drink is built from scratch: a new item, a new `PotionMeta`, and the effects of the recipe of the brew it holds, at the dose the drink carries. A rebuild never reuses the metadata of the item it replaces, so a vessel that is emptied and filled with another brew carries only the effects of the new brew.

A water vessel is a `Material.POTION` of the vanilla water type, with no custom effect, named after the vessel and the clean water it holds, showing one pip per slot (one filled pip per sip of water, one empty pip per free slot), and maximum stack size one. Drinking it extinguishes a burning player, grants no effect at all, loses one pip, and leaves the empty vessel when the last pip is drunk. Decanting it into a plain glass bottle yields a vanilla water bottle and the vessel keeps one pip less.

An empty vessel is a plain glass bottle with no effect at all: it never carries a tier, and a missing tier means an empty effect list instead of the nausea of a burnt brew. Its lore states the capacity of the preset and shows one empty pip per slot. Drinking it is refused — the consume event is cancelled, the glass taps dull, and the Action Bar says that the vessel is empty — so an empty vessel is never spent for nothing.

An empty `BUCKET` on an active session cancels **and clears** the batch in one click: the cauldron becomes `Material.CAULDRON` and the bucket stays **empty**, because infused brew water cannot be reclaimed as clean water. A `WATER_BUCKET` cannot refill a station that carries a session.

### 2.9 Transfers and vessels

Vessel transfer is handled by `VesselTransferListener` at the lowest priority, ignoring cancelled events and cancelling what it answers. The rule is symmetric: the hand that holds the vessel is the vessel hand and the other hand is the bottle hand, whichever hand that is, so a bottle in the main hand is poured into the vessel in the off hand and a vessel in the off hand is decanted into the bottle in the main hand.

**Pouring** a brewed bottle into the vessel of the other hand adds the sips the vessel takes from one bottle and replaces the bottle with an empty glass bottle. A pour is refused when the vessel cannot take the whole contribution, when the recipe of the bottle differs from the brew in the vessel, when the bottle was already partly drunk, or when the vessel holds clean water. A different quality is blended into the vessel and lowers it to the weak tier. When the recipe matches, a vessel that receives another bottle of the same brew gets the weighted average of the two scores, weighted by their sips and **cut down to the next lower whole number** — a vessel of score 98 that receives a bottle of score 99 stays at 98 — and the potency bonus follows that blended score, so a rounding can never promote a brew to the high precision mark by accident. The duration of every effect is blended with the same weighted average, per effect type: a vessel that receives a weaker bottle ends up with a weaker dose, and the dose of the bottle it received is never the dose of the vessel alone. A vessel that was diluted to the weak tier carries no `★` and no precision bonus.

**Decanting** moves up to the sips the vessel takes from one bottle into an empty glass bottle in the other hand and keeps the rest in the vessel; a stack of glass bottles loses exactly one bottle to the decant. Only a plain `GLASS_BOTTLE` takes a decant — a vessel is a container, never the bottle of another vessel.

**One click, one transfer.** Only the main hand moves liquid, so the click the server also reports for the off hand never pours and then decants what it just poured. A refusal cancels the click, so a bottle that was refused is never drunk by the same click. Two empty containers are neither a transfer nor a refusal: an empty vessel and an empty glass bottle do nothing and say nothing. The Action Bar stays free for the refusals that carry information.

**A vessel stores clean water.** A vessel may hold clean water up to the capacity of its preset, marked by `is_water: true` in the payload's `ext` object. Right-clicking a water source, a waterlogged block, or an idle water cauldron with an empty vessel (or a water vessel that still has room) adds one pip of water and answers; when the water comes from a cauldron, that cauldron loses one water level. Right-clicking an empty cauldron or an idle water cauldron below level 3 with a vessel that holds clean water pours one water level into the cauldron, takes one pip out of the vessel, and leaves the empty vessel in the hand when the last pip leaves the vessel. Drinking a water vessel extinguishes a burning player, grants no effect at all, loses one pip, and leaves the empty vessel when the last pip is drunk. Decanting a water vessel into a plain glass bottle yields a vanilla water bottle. Water and brew never share a vessel: pouring a brew into a water vessel or scooping water into a brew vessel is refused with `feedback.vessel-water-mixed`. A cauldron that carries a brewing session holds brew water, not clean water, so it is never scooped; the brewing station still refuses a vessel with `feedback.vessel-blocked`.

The brewing station never sees a vessel as an ingredient — it refuses a vessel with an Action Bar hint that tells the player to bottle the brew first — no liquid moves through a crafting grid, and the brewing station still yields one bottle per cauldron water level.

### 2.10 Aroma inspection

Right-clicking an `ITEM_FRAME` or `GLOW_ITEM_FRAME` that holds a brewed drink shows six `Particle.DUST` motes and three `Particle.EFFECT` wisps 0.35 blocks in front of the frame with a spread of 0.12 and shows a hint on the Action Bar. The inspection is visual only: it plays no sound. The recipe is found without regard to case, and an unknown recipe answers with a readable name and the warm amber color `#D9822B`. The hint is shown even when the messages file of the server is older or empties the key.

The frame change event alone answers the click. A per-player cooldown of 500 milliseconds (measured with `System.nanoTime()`, a fastutil map, a lazy sweep, no scheduled tasks) holds back the feedback only: a rapid click keeps the frame locked but releases no motes, no wisps, no cue, and no hint a second time. The Action Bar hint is sent while `HudPriorityLock` holds the line for 1.5 seconds (30 ticks) for `player.uniqueId`, before the send, so `CauldronVisualTask` cannot overwrite the hint on the next tick with the status of a brewing station.

The built-in fallback ensures the aroma hint is shown even when the server's messages file predates the key or empties it: the fallback text is `<gray>Aroma:</gray> <recipe> <dark_gray>•</dark_gray> <tier> <dark_gray>•</dark_gray> <heat>`, and every `aroma.*` key is treated that way.

The handler returns without cancelling when the action is not `ROTATE`, when the player sneaks, when the item carries no brewing payload, or when the payload has no recipe id (an empty custom vessel and a non-brew item stay untouched). Otherwise the rotation is cancelled (`event.isCancelled = true`), so the frame never turns while it shows a brew. There is no `PlayerInteractEntityEvent` or `PlayerInteractAtEntityEvent` handler, and the listener never scans the world. The handler runs at `EventPriority.LOWEST` with `ignoreCancelled = true`.

### 2.11 Public API

The package `com.server.brewing.api` provides two interfaces:

**`BrewData`**: a read-only view of a brew, reporting recipe id, quality tier, score, heat source, brewer UUID, brewer name, remaining sips, total sips, and potency bonus. `BrewData.of(item)` returns the view for an item that carries a brew, or null.

**`BrewSippedEvent`**: published whenever a player consumes a sip, carrying the view of the brew and the player.

### 2.12 Persistence and events

On `onDisable()` the plugin writes the active `INFUSING` and `BREWING` sessions to `plugins/ArtisanBrewing/active-sessions.json` (schema `v: 2`), recording the world UUID, the block coordinates, the state, the recipe ID, the heat source, the collected ingredients, the number of bottles already drawn, `elapsed_nanos`, and the sampled environmental traits. On `onEnable()` the file is read and **deleted immediately** — consume-on-load, so a crash can never restore the same batch twice — and the lock timestamp is rebuilt as `System.nanoTime() - elapsed_nanos`, so the extraction clock pauses while the server is down. A session whose world or recipe no longer exists is dropped; a session in an unloaded chunk is validated lazily when that chunk loads.

The lifecycle publishes `BrewLockedEvent`, `BrewRuinedEvent`, and `BrewHarvestedEvent` from the same call sites that mutate the session, so a listener can never observe a state the session itself does not have.

## 3. Payload PDC v1

`BeverageFactory` stores one key `brewing:payload` (`PersistentDataType.STRING`) containing versioned JSON:

```json
{
  "v": 1, "recipe_id": "honey_sweet_tea", "quality": "ARTISAN", "score": 100,
  "brewer_uuid": "00000000-0000-0000-0000-000000000000", "brewer_name": "Pashinoh",
  "brewed_at_epoch": 1796028420, "heat_source": "CAMPFIRE",
  "ext": { "batch_index": 1, "potency_bonus": 1.25 }
}
```

### 3.1 Portion state and multi-sip payload

The `ext` object extends with `vessel_id` (string), `sips_left` (int), `sips_total` (int), `base_duration_ticks` (int or map from effect type to ticks), and `is_water` (boolean). The existing `batch_index` and `potency_bonus` entries are untouched. A payload without sip entries reads as one sip out of one, so bottles from earlier releases remain a single dose in a glass bottle. A payload whose `vessel_id` names an unloaded vessel falls back to a glass bottle with one sip and never fails; `active-sessions.json` is not affected. A bottle that is harvested from a cauldron or handed out by `/brew give` always carries `sips_left = 1` and `sips_total = 1`.

### 3.2 Dose rules

A sip is one full dose. The duration of an effect is the undivided duration of the bottle it came from, stored in `base_duration_ticks`, and neither a pour nor a decant ever divides it, so no integer-division drift can accumulate through a vessel. The undivided duration never changes while the liquid is divided, so repeated pours and decants lose no remainder. The stored dose also decides how long the effects of a drink last, so a vessel hands out the dose of its mix and never a stronger one.

`SipEngine.doseTicks` returns the duration of a dose; `SipEngine.pour` and `SipEngine.decant` handle the arithmetic of transferring between vessel and bottle; `SipEngine.blendScore` returns the weighted average of two scores, weighted by their sips and cut down to the next lower whole number; `SipEngine.blendDuration` returns the same average for the duration of one effect or of every effect of a drink; `SipEngine.blendQuality` returns the blended quality tier (same quality keeps tier, different quality dilutes to WEAK, two ARTISAN keep ARTISAN).

The number of pip slots of a drink is the capacity of the vessel that holds it, never the number of sips it happens to hold, and `sips_total` never exceeds that capacity. A payload without sip entries reads as one sip out of one, so a bottle of an earlier release stays a single dose.

### 3.3 Vessels

Vessel presets are defined in a `vessels.yml` file shipped in the plugin data folder. Each preset declares its id, display name, sip limit (`max_sips`), sips per poured bottle (`sips_per_bottle`), crafting ingredients, and optional `item_model` and `custom_model_data`. An ingredient is either a material or `vessel:<id>`, which asks for the empty vessel of another preset and upgrades one vessel into another. A faulty preset is skipped with an error in the console; the valid ones still load.

| Preset | Sip limit | Sips per bottle | Ingredients |
| :--- | ---: | ---: | :--- |
| `carafe` | 3 | 1 | glass, brick, honeycomb |
| `travelers_flask` | 6 | 1 | the empty carafe, leather, a copper ingot, an amethyst shard |

The registry loads in two passes, so a prerequisite may be declared later in the file. A preset whose prerequisite is missing, or whose presets form a cycle, is dropped with an error in the console; a dropped preset registers no recipe.

Every filled and empty vessel has a maximum stack size of one. Each preset gets one shapeless crafting recipe under the key `artisanbrewing:vessel_<id>`; a prerequisite is registered as an exact choice of the empty vessel, so only an empty vessel upgrades a vessel — a filled carafe and a plain glass bottle never craft the traveler's flask. Recipes are registered on enable and on every reload, the recipes of presets no longer loaded are removed on a reload, and every recipe is removed on disable.

### 3.4 Portion state example

A bottle decanted from a vessel carries portion state in `ext`; it is a plain glass bottle without `vessel_id`:

```json
{
  "v": 1, "recipe_id": "herbal_longbrew", "quality": "WEAK", "score": 75,
  "brewer_uuid": "00000000-0000-0000-0000-000000000000", "brewer_name": "Pashinoh",
  "brewed_at_epoch": 1796028420, "heat_source": "CAMPFIRE",
  "ext": {
    "sips_left": 1,
    "sips_total": 1,
    "base_duration_ticks": 200
  }
}
```

A water vessel carries no brew at all: the recipe, the quality, and the heat source are empty, and the `ext` object marks the vessel as water:

```json
{
  "v": 1, "recipe_id": null, "quality": null, "score": 0,
  "brewer_uuid": null, "brewer_name": null,
  "brewed_at_epoch": 0, "heat_source": null,
  "ext": {
    "vessel_id": "carafe",
    "sips_left": 2,
    "sips_total": 3,
    "is_water": true
  }
}
```

The `ext` object gains `water_origin` for vessels holding rain water, and `env` for the sampled environment. The `env` entry has the shape:

```jsonc
{
  "traits": ["NETHER", "FULL_MOON"],
  "speed_multiplier": 1.25,
  "window_multiplier": 0.75,
  "score_bonus": 3,
  "potency_bonus": 0.15
}
```

The `score_bonus` of the entry counts the quality traits only (`FULL_MOON`, `THUNDERSTORM`), while the three points of the Nether are added to the score of an artisan brew at harvest time.

A brewed bottle that carries traits records `ext.env`; a plain bottle of clean water records no payload at all, while a vessel records `ext.is_water: true` and `ext.water_origin: "rainwater"` when its water came from a rain cauldron.

### 3.5 Ingredient keys

The ingredient matcher resolves the key of a raw item to its material (`WHEAT`), and the key of a prepared item to material and kind (`WHEAT:crushed`). The shipped matcher entries are `WHEAT:crushed` (tag `wheat_crushed`) and `APPLE:dried` (tag `apple_dried`).

Tests live in `src/test/kotlin/` mirroring the same package layout and cover only the pure domain: the extraction curve and tiers, recipe matching and the ingredient pool, the spoiled state, the station geometry and scald rules, the payload schema, session persistence, and the packed coordinates.

## 4. Package layout

```text
src/main/kotlin/com/server/brewing/
├── BrewingPlugin.kt          // lifecycle, wiring, reload, session restore, version warning
├── api/                      // BrewData, BrewSippedEvent
├── command/BrewCommand.kt    // /brew reload, /brew give, /brew info (permission brewing.admin)
├── config/                   // BrewPayload, MessageConfig, PluginConfig, PotionEffectSpec, PortionState, Recipe, RecipeRegistry, VesselIngredient, VesselPreset, VesselRegistry, IngredientMatcher, Preparation, PreparationRegistry
├── event/                    // BrewLockedEvent, BrewRuinedEvent, BrewHarvestedEvent
├── state/                    // ActiveCauldronRegistry, BrewContext, BrewState, PackedBlockPos, PackedChunkPos, SessionPersistence
├── engine/                   // BeverageFactory, BrewStation, ExtractionEngine, HeatSource, QualityTier, SensoryCues, SipEngine, Terroir
├── listener/                 // CauldronInteractListener, CauldronProtectionListener, SipConsumeListener, VesselTransferListener, AromaInspectListener, TerroirListener
└── task/                     // CauldronVisualTask, HudPriorityLock
```

## 5. Resources & configuration

| File | Content |
| :--- | :--- |
| `plugin.yml` | `main: com.server.brewing.BrewingPlugin`, `version` injected from the Gradle project version, `api-version: '26.1'`, `license: GPL-3.0`, `libraries:` (Kotlin standard library, resolved by the server), command `/brew` with the subcommands `reload`, `give`, and `info`, permission `brewing.admin` |
| `config.yml` | `visual-task-interval-ticks: 10`, `max-active-cauldrons-per-chunk: 16`, `visual-radius-blocks: 24`, `min-steep-ratio: 0.5`, `high-precision-threshold: 95`, `high-precision-duration-multiplier: 1.25`, `heat-multipliers`, `heat-window-multipliers`, `terroir.high-altitude-y` |
| `recipes.yml` | recipe list: `id`, `display_name`, `ingredients` (2–3), `ideal_time_seconds`, `window_seconds`, `color_hex`, `lore`, `effects`, optional `item_model` / `custom_model_data`; six starter presets are shipped, two- and three-ingredient sequences with ideal times from 45 to 120 seconds |
| `preparations.yml` | prepared ingredients: material, kind (`crushed` or `dried`), stations, tag, optional `item_model`; two shipped preparations: `WHEAT:crushed` (tag `wheat_crushed`) at crafting table and stonecutter, `APPLE:dried` (tag `apple_dried`) at campfire and smoker; recipes `artisanbrewing:prep_<tag>_<station>` and `artisanbrewing:vessel_<id>` are discovered in the recipe book |
| `vessels.yml` | vessel presets with id, display_name, max_sips, sips_per_bottle, ingredients (a material or `vessel:<id>`), optional item_model / custom_model_data; two shipped presets: `carafe` and `travelers_flask` |
| `messages.yml` | all MiniMessage in five sections: `hud.*` (status words), `feedback.*` (the twelve refusals, six of them about a vessel), `command.*` (the answers of `/brew reload`, `/brew give`, and `/brew info`), `item.*` (beverage name, water name, and lore), `aroma.*` (the aroma hint) |

`/brew reload` reloads `config.yml`, `messages.yml`, `recipes.yml`, `preparations.yml`, and `vessels.yml` without a restart; bad recipes are skipped and logged.

`/brew give <recipe> <tier> [player]` hands out a bottle of a loaded recipe. The recipe id is matched case-insensitively, the tier is one of `WEAK`, `ARTISAN`, or `BURNT` (`RAW` cannot be harvested and is refused), and the target defaults to the sender when a player runs it and must be named when the console runs it. The bottle is built by `BeverageFactory` with the campfire heat source and a representative score, so it carries the same `brewing:payload` version 1, the same five lore lines, and the same potion flags as a bottle taken from a cauldron. It goes into the inventory of the target, or drops at their feet when the inventory is full.

`/brew info` reads the `brewing:payload` key of the item in the sender's main hand and prints the parsed fields — `recipe_id`, `quality`, `score`, `heat_source`, `brewer_name`, and every entry of `ext` — in chat, so an administrator can debug a bottle without a database.

The subcommands, recipe ids, tiers, and online players are offered by tab completion.

`config.yml` and `messages.yml` are read with a built-in default for every key, and a `messages.yml` written for an older release is completed from the messages packaged with the plugin, so a missing key never leaves an administrator with a raw key name in chat. Startup and `/brew reload` log one line with the loaded recipe count, the ingredient pool size, and the number of sessions.

`MessageConfig` inspects every entry while loading: a text without a placeholder is deserialized once into an immutable `Component` and reused, so the per-tick Action Bar update costs no MiniMessage parsing; a text with a placeholder is rendered on demand with a `TagResolver` for that call.

## 6. Verification

| Layer | Command |
| :--- | :--- |
| Pure unit tests (JUnit 5) — 254 tests | `.\gradlew.bat test --no-daemon` |
| Build gate — warnings as errors, unused imports, jar packaging | `.\gradlew.bat build --no-daemon` |
| Jar audit — no shaded libraries, no `net/minecraft` references | `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` |
| Cross-version load test on Paper 26.1.2 / 26.2 / 26.3 | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` |
| Normative spec validation | `openspec validate --all --strict` |

Gameplay that cannot be asserted from a unit test — the ruin path, the graduated harvest, the clean water reclaim and refill, the idle bubbles, the peak chime, the simmering countdown, the crosshair-targeted status, and the scalding — is verified manually on a local Paper 26.1.2 server (`gradlew runServer`).

## CI Pipeline

The GitHub Actions pipeline has two jobs and read-only permissions. The `verify` job runs on a matrix of `ubuntu-latest` and `windows-latest` (fail-fast disabled): the Linux leg builds with `./gradlew build --no-daemon`, audits the jar with `pwsh -File scripts/audit-jar.ps1`, validates the specs with OpenSpec on Node 22, and uploads the jar as the `plugin-jar` artifact for seven days, while the Windows leg builds with `.\gradlew.bat build --no-daemon` and proves the build and the test suite on Windows. The `smoke-test` job needs `verify`, runs on `ubuntu-latest`, and tests Paper 26.1.2, 26.2, and 26.3 in parallel. The workflow only reads the repository: there is no tag trigger, no release job, and no bot, so a release is published by hand from the artifact. A newer run for the same ref cancels the older one, except on `main`.

## A. Appendix — Paper 26.x compatibility

### A.1 Forbidden deprecated APIs

| Method | Replacement used by plugin |
| :--- | :--- |
| `PotionMeta#setBasePotionData(PotionData)` | `setBasePotionType(PotionType)` |
| `PotionMeta#getBasePotionData()` | `getBasePotionType()` |
| `PotionMeta#hasCustomName()` | `ItemMeta#customName(Component)` |
| `PotionMeta#getCustomName()` | `ItemMeta#customName(Component)` |
| `PotionMeta#setCustomName(String)` | `ItemMeta#customName(Component)` |
| `PotionMeta#setMainEffect(PotionEffectType)` | `PotionMeta#addCustomEffect` |
| `ItemMeta#setCustomModelData(Integer)` | `setCustomModelDataComponent(CustomModelDataComponent)` |
| `PotionEffectType#getByName(String)` | `Registry.EFFECT` (used in `PotionEffectSpec.resolveType`) |
| `CauldronLevelChangeEvent#getOldLevel()` / `#getNewLevel()` | `Levelled#getLevel()` from the block data |

The first five are **deprecated for removal** (`@Deprecated(forRemoval = true)` on paper-api 26.1.2); the rest are deprecated without that flag. Both kinds are forbidden. **Enforcement:** the Kotlin compiler runs with `allWarningsAsErrors`, so any deprecated Java API called from Kotlin fails the build. Kotlin has no unused-import lint, so the `checkUnusedImports` Gradle task covers that case and is wired into `check`.

### A.2 Runtime library provisioning

The plugin is written in Kotlin, so the Kotlin standard library must be on the server's plugin classpath. It is declared in `src/main/resources/plugin.yml`:

```yaml
libraries:
  - org.jetbrains.kotlin:kotlin-stdlib:2.4.21
```

Paper resolves it from Maven Central on first load and caches it under the server's `libraries/` directory. The standard library is **not** bundled in the plugin jar — `scripts\audit-jar.ps1` confirms zero `org/jetbrains/**` entries. The primitive collection library `it.unimi.dsi:fastutil` is a **compile-scope dependency of paper-api** and Paper ships it in its own runtime library folder, so the plugin never bundles a copy of it either — the audit confirms zero `it/**` entries.

> **Operational note.** A server with no outbound network access to Maven Central must pre-seed `kotlin-stdlib:2.4.21` (and its transitive `org.jetbrains:annotations:13.0`) into the Paper library cache. This is the only user-visible behavior change introduced by the Kotlin migration.

### A.3 Cauldron placement above heat sources

Verified from Paper 26.1 vanilla bytecode that the "cauldron **on top of** a heat source" model holds: `BlockItem.place` performs no support-block rejection, `BlockState.canSurvive` returns `true` unconditionally, the cauldron blocks do not override `canSurvive` or `updateShape`, and the campfire only intercepts cooking input — `CAULDRON` is not cooking input. `CAULDRON` may therefore be placed directly above `CAMPFIRE`, `SOUL_CAMPFIRE`, and `MAGMA_BLOCK`.

### A.4 Release policy

- The plugin release version has one source of truth: `version` in `build.gradle.kts`. `processResources` injects it into `plugin.yml`, and the runtime reads it back from the plugin meta (`PluginMeta#getVersion`, not the deprecated `PluginDescriptionFile#getVersion`). The jar is built as `artisan-brewing-<version>.jar`.
- The data schemas are versioned separately: the `brewing:payload` item data stays at schema version `1`, and the `active-sessions.json` file moves to schema version `2`. A release never changes a data version without a migration.
- Releases 26.1–26.3 are supported and are in the automatic smoke test (plugin loading).
- `HIGHEST_TESTED_VERSION = "26.3"`: a newer server stays active but logs a warning naming the server version and the bound.
- Releases 26.4+ are policy only — the plugin still tries to load, but behaviour is not guaranteed.
- The deprecation audit must be repeated for each new Paper release; deprecation status changes go into §A.1 before any code uses that API.
