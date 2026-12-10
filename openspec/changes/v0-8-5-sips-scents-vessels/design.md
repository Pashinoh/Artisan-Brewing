# Design

## Context

The machine of v0.8.0 is finished and verified: a water cauldron over a heat source becomes a timed extraction station, the harvest yields one bottle per water level, and the bottle carries a versioned payload with a batch index and an optional potency bonus. The brewing loop itself does not change in v0.8.5.

What changes starts at the bottle. Today a brewed bottle is a single dose: drinking it ends the brew, the effect durations live only on the potion metadata, and the lore states the tier, the score, the heat, and the brewer. There is no place to record how many sips a drink holds, no object that can hold a brew across a journey, and no way to look at a brew before committing to it.

The change adds four behaviors that meet at the same item: a portioned drink, a vessel that decides the portion, a framed bottle that can be smelled, and a public view of the brew. The seams are where the risk sits. The payload schema version is `1` and stays `1`, so every new piece of state has to fit into the `ext` object that v0.8.0 already reserves for future properties. The effect durations live on the potion metadata, and a sip is one full dose, so those durations have to survive a pour, a decant, and a drink without ever being divided. The vessel is a new item shape, so it must not break the potion pipeline that v0.8.0 already verifies.

See `proposal.md` for the motivation and the specs for the behavior contract.

## Goals / Non-Goals

**Goals**
- A drink can be divided into sips, and every sip carries the full undivided dose of the bottle it came from.
- A vessel holds several sips of one brew, survives being drunk from, and is crafted by the player.
- A framed brew can be smelled without being drunk.
- Another plugin can read a brew and observe a sip without touching internals.
- The payload schema version stays `1`, and a bottle of v0.8.0 keeps working.

**Non-Goals**
- No change to the extraction curve, the quality tiers, the score, the heat multipliers, or the cauldron harvest ratio.
- No change to `active-sessions.json`, to the session schema, or to the session persistence rules.
- No liquid transfer through a crafting grid, no new heat source, no new recipe preset.
- No services registration and no mutation API yet; those belong to v1.0.0.
- No change to the `brew-extraction-loop` capability beyond what the new capabilities state.

## Decisions

### Decision 1: The payload version stays `1` and the new state lives in `ext`

Decision D4 of the roadmap fixes the schema version at `1` and reserves `ext` for new properties. Every new piece of state is therefore an entry of `ext`:

| Entry | Type | Meaning |
| --- | --- | --- |
| `vessel_id` | String | the preset that holds the drink |
| `sips_left` | Int | sips still present |
| `sips_total` | Int | the number of sips the liquid is currently divided into |
| `base_duration_ticks` | Int or Map | the undivided duration of the effects, in ticks |
| `is_water` | Boolean | true when the vessel holds clean water |

`base_duration_ticks` is a number when every effect of the drink has the same duration and a map from effect type to duration when they differ, because a drink with two effects of different length cannot be described by one number.

The alternative — a schema version `2` with explicit fields — was rejected because it would invalidate every bottle that exists in the world, and because the roadmap already committed to keeping `ext` as the extension point.

### Decision 2: The undivided duration and the remaining count are separate numbers

`base_duration_ticks` holds the **undivided** effect time of the liquid. `sips_total` is the number of sips that liquid is currently divided into. `sips_left` is how many of those sips are still present.

```
dose(effect) = base_duration_ticks[effect]
```

A sip is one full dose, so the duration of a sip is the undivided duration of the drink it came from. A pour into an empty vessel and a decant never cut the power of a brew, and no integer division ever happens on the effect time.

`base_duration_ticks` never changes while the liquid is divided, and `sips_total` changes only when the division changes. That is what keeps repeated decanting free of any drift: the duration of every sip is read from the original total, never from an already-divided number. Only a pour of another bottle into a vessel that already holds a brew replaces the number, with the blended duration of the mix.

The alternative — storing the per-sip duration and re-dividing it — was rejected because every pour and every decant would then shave off the remainder again, and a drink that passed through a carafe twice would end up weaker than the same drink poured once.

The life of the numbers through the flows:

| Flow | `base_duration_ticks` | `sips_total` | `sips_left` |
| --- | --- | --- | --- |
| harvested bottle | not written | not written | not written |
| poured into an empty vessel | duration of the bottle | capacity of the preset | sips per bottle |
| poured into a partly filled vessel | the blended duration | capacity of the preset | old left + sips per bottle |
| a sip is drunk | unchanged | unchanged | one less |
| sips are decanted | unchanged | unchanged | the decanted count less |
| the decanted bottle | the duration of the vessel | one | one |

A drink that was never divided carries no portion entries at all and is read as one sip out of one in a standard bottle, exactly like a bottle of v0.8.0. The entries appear the moment the drink is divided, and the numbers always describe the liquid that is actually inside: a vessel that is emptied is reset to the state of the next bottle that is poured into it.

The number of pip slots of a vessel is always the capacity of its preset, never the number of sips it happens to hold. The slots are a property of the vessel, the sips are a property of the liquid, and a vessel that is poured into never grows a slot.

### Decision 3: The score of a vessel is averaged and cut down

When a bottle of the same brew is poured into a vessel that already holds that brew, the score of the vessel becomes the weighted average of the two scores, weighted by their sips:

```
newScore = (oldScore * oldSips + addedScore * addedSips) / newSips
```

The division is an integer division, so the average is **cut down and never rounded up**. A vessel of score 98 that receives a bottle of score 99 stays at 98, and a vessel of score 94 that receives a bottle of score 95 stays at 94. The vessel never reaches a score that its bottles did not reach, so a rounding can never promote a brew to the high precision mark by accident. The potency bonus follows the blended score: it is present when the blended score reaches the high precision threshold and absent otherwise.

The quality follows the same rule: the same quality keeps its tier, a different quality dilutes the vessel to the weak tier, and two artisan brews keep the artisan tier while their potency bonus follows the blended score.

The duration of every effect follows the same average as the score, so a vessel that receives a weaker bottle ends up with a weaker dose, and the dose of the bottle it received is never the dose of the vessel alone.

The alternative — rounding the average to the nearest whole number — was rejected because it can lift a vessel above every score it was poured from, and the star of a high precision brew would then depend on the order of the pours.

### Decision 4: `SipEngine` is a pure object without a server dependency

`SipEngine` lives in `com.server.brewing.engine` next to `ExtractionEngine` and answers with plain numbers:

```
doseTicks(baseTicks: Int): Int
pour(vesselSipsLeft: Int, addedSips: Int, capacity: Int): PourResult
decant(vesselSipsLeft: Int, sipsPerBottle: Int): DecantResult
blendScore(oldScore: Int, oldSips: Int, addedScore: Int, addedSips: Int): Int
blendDuration(oldTicks: Int, oldSips: Int, addedTicks: Int, addedSips: Int): Int
blendDuration(oldTicks: Map<String, Int>, oldSips: Int, addedTicks: Map<String, Int>, addedSips: Int): Map<String, Int>
blendQuality(oldTier: QualityTier, addedTier: QualityTier): QualityTier
```

The vessel arithmetic — how many sips a pour adds, how many a decant moves, what the new count is, and what the blended score is — is expressed as data transformations over plain numbers, so it is exercised by JUnit without a running server. The listeners and the factory only translate between those numbers and the Bukkit objects.

### Decision 5: A filled vessel is a potion and an empty vessel is a glass bottle

A filled vessel is a `POTION` item with the payload of the brew it holds, the vessel's own name and model, and the maximum stack size set to one. A filled vessel carries the whole brew payload plus the portion state; an empty vessel is a `GLASS_BOTTLE` that carries the same payload with the vessel id and no brew fields.

Both shapes use the payload key rather than a second key, so there is exactly one place where the state of a drink lives. A separate `brewing:vessel` key was rejected because it would split the state of a drink across two containers and make the fallback rules ambiguous.

A potion is the right shape for a filled vessel because `PlayerItemConsumeEvent` only fires for drinkable items, and because the effect of a sip is applied by the potion metadata the way it is for a v0.8.0 bottle. The cost of that choice is the one that `event.setReplacement` solves: vanilla turns a drunk potion into a plain glass bottle, so the replacement has to carry the vessel back.

An empty vessel is a glass bottle because it holds nothing: an empty vessel that looked like a brew would invite a player to drink it, and a vessel that looks like a full brew but holds no brew is a lie the item itself tells. The glass bottle also keeps the empty vessel useful as the ingredient of an upgrade, where the exact choice of the empty vessel is compared item by item.

Every drink is built from scratch: a new item, a new `PotionMeta`, and the effects of the recipe of the brew it holds. A rebuild never reuses the metadata of the item it replaces, so a vessel that is emptied and filled with another brew carries only the effects of the new brew.


### Decision 6: Transfers happen through one interaction listener at the lowest priority

Pour and decant are both `PlayerInteractEvent` cases: the vessel is in one hand and the bottle in the other. The rule is symmetric — the hand that holds the vessel is the vessel hand and the other hand is the bottle hand, whichever hand that is — so a player who holds the bottle in the main hand pours into the vessel of the off hand, and a player who holds the vessel in the off hand decants into the bottle of the main hand.

The listener runs at `EventPriority.LOWEST`, ignores cancelled events, and cancels the event it handles, so the brewing station listener never sees a vessel as an ingredient. That requires the brewing station listener to return early on a cancelled event, which is a one-line change to existing behavior.

The alternative — separate listeners per direction, or a check inside the brewing station listener — was rejected because the two hands make it one decision, and one decision belongs in one place.

### Decision 7: One click moves liquid once, and a refusal cancels the click

The server reports one right click twice: once for the main hand and once for the off hand. Only the main hand moves liquid, so a click never pours and then decants what it just poured.

A refusal is a decision too, so a refused pour or decant cancels the interaction. Without that, the click that was refused would fall through to the drinking of the held potion, and a player who tried to pour into a full vessel would drink a bottle of the brew instead of being told that the vessel is full.

Two empty containers are not a refusal and not a transfer: an empty vessel and an empty glass bottle do nothing and say nothing. The Action Bar stays free for the refusals that carry information.

### Decision 8: A vessel stores clean water

A vessel is a container for liquids. Left to vanilla, a player who right-clicks a water source with an empty glass bottle ends up with a bottle of water. The plugin replaces this behavior to keep the vessel as a vessel: it takes a pip of water from a water source, a waterlogged block, or an idle water cauldron (the source and the waterlogged block are found with the trace `player.rayTraceBlocks(5.0, FluidCollisionMode.SOURCE_ONLY)`, the cauldron is the clicked block) and stores it as clean water, marked by `is_water: true` in the payload's `ext` object.

A vessel that holds clean water is built as a brand-new `Material.POTION` of the vanilla water type, with no custom effect, named after the vessel and the clean water, and showing one pip per slot (one filled pip per sip of water, one empty pip per free slot). The maximum stack size is one. The trace decides where the water is: a water source or a waterlogged block; an idle cauldron (no session, water level >= 1) is the clicked block.

Scooping: right-clicking a water source or a waterlogged block with an empty vessel (or a water vessel that still has room) adds one pip of water and plays `ITEM_BOTTLE_FILL`. When the water comes from a cauldron, that cauldron loses one water level.

Refilling: right-clicking an empty `Material.CAULDRON` or an idle water cauldron below level 3 with a vessel that holds water pours one water level into the cauldron, takes one pip out of the vessel, plays `ITEM_BOTTLE_EMPTY`, and leaves the empty vessel (`VesselRegistry.createEmptyVessel`) in the hand when the last pip leaves the vessel.

Drinking: a water vessel extinguishes a burning player, grants no potion effect at all, loses one pip, and leaves the empty vessel when the last pip is drunk.

Decanting: a water vessel decanted into a plain `GLASS_BOTTLE` yields a vanilla water bottle and the vessel keeps one pip less.

The blanket water refusal was dropped because the vessel is a container for liquids, and vanilla would otherwise turn the glass bottle of an empty vessel into a bottle of water, which the plugin would then lose control of. Now the plugin takes the water over itself and never leaves the vessel to vanilla.

A cauldron that carries a brewing session holds brew water, not clean water, so it is never scooped; the brewing station still refuses a vessel with `feedback.vessel-blocked`.

### Decision 9: The vessel recipes are shapeless and namespaced

Each preset declares a list of materials. The recipe is a shapeless recipe under the key `artisanbrewing:vessel_<id>`, and the result is the empty vessel item. Shapeless keeps the configuration flat: a preset that declares four materials is a recipe of four materials, and no shaped pattern has to be specified or validated.

The recipes are registered when the plugin is enabled and after every configuration reload, and the recipes of presets that are no longer loaded are removed first, so a reload never leaves a duplicate or an orphaned recipe behind. Every recipe is removed on disable.

### Decision 10: The aroma inspection is a frame change, not a scan

The frame change event alone answers the click. The handler at `AromaInspectListener` is a single `@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) fun onItemFrameChange(event: PlayerItemFrameChangeEvent)`. There is no `PlayerInteractEntityEvent` or `PlayerInteractAtEntityEvent` handler, and the listener never scans the world.

The handler returns without cancelling when the action is not `ROTATE`, when the player sneaks, when the item carries no brewing payload, or when the payload has no recipe id (an empty custom vessel and a non-brew item stay untouched). Otherwise the rotation is cancelled (`event.isCancelled = true`), so the frame never turns while it shows a brew. A per-player cooldown of 500 milliseconds (measured with `System.nanoTime()`, a fastutil map, a lazy sweep, no scheduled tasks) holds back the feedback only: a rapid click keeps the frame locked but releases no motes, no wisps, no cue, and no hint a second time.

The recipe is looked up case-insensitively. When the registry does not know the recipe id, the answer still completes: the hint names the recipe in readable words (the id split on `_`, `-`, and spaces, each word capitalized) and the color is the warm amber `#D9822B`. The Action Bar hint is sent while `HudPriorityLock` holds the line for 1.5 seconds (30 ticks) for `player.uniqueId`, before the send, so `CauldronVisualTask` cannot overwrite the hint on the next tick with the status of a brewing station.

The built-in fallback of the message configuration is the text `<gray>Aroma:</gray> <recipe> <dark_gray>•</dark_gray> <tier> <dark_gray>•</dark_gray> <heat>`. A missing AND an empty `aroma.hint` in the messages file of the server fall back to the packaged text and then to that built-in text. Every `aroma.*` key is treated that way.

The visible answer: 6 `Particle.DUST` motes with the data `Particle.DustOptions(color, 1.35f)` and 3 `Particle.EFFECT` wisps with the data `Particle.Spell(color, 1.0f)`, spawned at `frame.location.clone().add(frame.facing.direction.multiply(0.35))` with a spread of `0.12` on each axis. The inspection is visual only, so it plays no sound. The numbers live in `SensoryCues` (`AROMA_DUST_COUNT`, `AROMA_DUST_SIZE`, `AROMA_WISP_COUNT`, `AROMA_OFFSET`, `AROMA_SPREAD`, `AROMA_COOLDOWN_NANOS`).

Rotation of a framed brew is cancelled at `EventPriority.LOWEST` with `ignoreCancelled = true`, unless the player sneaks. This prevents a player from turning an aromatic brew to face the wall.

### Decision 11: The public surface is one interface and one event

`com.server.brewing.api` gains `BrewData`, a read-only interface, and `BrewSippedEvent`, a Bukkit event. `BrewData` reports the recipe id, the quality tier, the score, the heat source, the brewer UUID and name, the remaining sips, the total sips, and the potency bonus of the brew. The interface has no mutating operation, and it exposes no item and no payload.

The sip event is published from the same place that replaces the consumed item, so a listener sees exactly the state the player sees.

The existing lifecycle events stay in `com.server.brewing.event`; they are internal today and the roadmap moves them into the public surface at v1.0.0, when the services manager is introduced.

### Decision 12: The lore shows pips and never a number of seconds

The lore of every brewed drink shows one pip per slot of the drink: a filled pip for a dose that is still present and an empty pip for a slot that is free. The pips are `◉` and `○`. A plain bottle shows one filled pip, and a vessel shows one pip per slot of its capacity.

The number of slots is the capacity of the vessel, not the number of sips it happens to hold, so the pips of a vessel never grow past the preset and never shrink when a sip is taken.

No line of the lore shows a remaining duration. The v0.8.0 lore already states the tier, the score, the heat, and the brewer, and the pips are added as one more line; the score stays a score, because a score is a quality and not a countdown.

### Decision 13: The empty vessel is a glass bottle without effects

The empty vessel is built by the beverage factory, next to the drink, because it is the same state with the same payload key. It carries the vessel id, no brew, and **no effect at all**: the drink builder applies the effects of a tier, and an empty vessel has no tier, so the builder clears the effects instead of falling back to a tier. The earlier build let the empty vessel fall through to the burnt tier, which handed an empty vessel the nausea of a burnt brew.

Its lore states the capacity of the preset and shows one empty pip per slot, so a player can see what the vessel will hold before filling it.

Drinking an empty vessel is refused rather than answered: the consume event is cancelled, the glass taps dull, and the Action Bar says that the vessel is empty. Spending the vessel on a click that grants nothing would be the worse outcome.

A separate builder for the empty vessel was rejected because the payload key, the lore, the name, and the visual overrides of a vessel are the same code as for a drink, and a second builder would be a second place where they could drift apart.

### Decision 14: A prerequisite vessel is an exact choice

An ingredient of a vessel preset is either a material or `vessel:<id>`, which asks for the empty vessel of another preset and upgrades one vessel into another. The registry loads in two passes, so a prerequisite may be declared later in the file, and it drops a preset whose prerequisite is missing or whose prerequisites form a cycle, logging the reason in both cases.

The prerequisite is registered as `RecipeChoice.ExactChoice` of the empty vessel, not as a material, so only the empty vessel satisfies it: a filled carafe and a plain glass bottle never craft the traveler's flask. The exact choice is also what makes the prerequisite an upgrade rather than a second way to make the same item.

A material-only ingredient list was rejected because it cannot express an upgrade, and a separate `upgrades:` field was rejected because it would split the crafting rule of a preset across two places.

### Decision 15: The score bands and the artisan scale are one curve

The score of a harvest follows its tier band instead of the distance to the ideal time: a burnt or ruined brew has no score, a weak brew climbs from 40 at the steep threshold to 69 at the ideal time, and an artisan brew falls from 100 at the ideal time to 70 at the end of the ripening window.

```
weakScore = 40 + 29 * (effective - minSteep) / (ideal - minSteep)
artisanScore = 100 - 30 * (effective - ideal) / effectiveWindow
```

The duration of an artisan brew follows the same score, without a gap: the multiplier runs from 0.90 at a score of 70 to `high-precision-duration-multiplier` at a score of 100, and the scaled duration of every effect is recorded as `base_duration_ticks`.

```
artisanMultiplier = 0.90 + (highPrecisionMultiplier - 0.90) * (score - 70) / 30
```

The high precision mark is only a mark: it names the brews that reach the threshold, it never changes a duration, and the duration it used to add is now the top of the scale. The alternative — keeping the duration at the length of the recipe until the threshold and jumping to the multiplier above it — was rejected because it made two brews with the scores 94 and 95 differ by a quarter of their effect time.

The stored dose of a drink decides how long its effects last, so the duration of a vessel is the blended duration and never the duration of the recipe alone. A drink that carries no stored dose is built from its recipe and its tier, which is the path of a bottle that was just harvested.

## Risks / Trade-offs

- **The extension object holds numbers that arrive as doubles.** The payload is parsed into a map of untyped values, so `sips_left` arrives as `2.0`. Every read has to go through a numeric conversion, and a value that is not a number has to be treated as absent rather than crash the item. The reading helpers are therefore the single place where the portion state is interpreted.
- **A vessel is a bottle, and a bottle is stackable by default.** The maximum stack size of one has to be set on the filled and on the empty vessel, otherwise two vessels of different sip states merge into one stack and one state disappears.
- **The empty vessel still carries a payload.** The payload reader has to accept a payload without a brew, and the API has to report "no brew" for it rather than a half-filled view.
- **A water vessel is built as a potion, and vanilla would scoop water with a glass bottle.** The plugin takes the water over itself and never leaves the vessel to vanilla: the listener looks along the sight of the player with `player.rayTraceBlocks(5.0, FluidCollisionMode.SOURCE_ONLY)`, and the click is answered by the plugin before vanilla can fill the bottle. The click of the off hand is cancelled when it touches water, so vanilla never gets the chance there either.
- **Two listeners look at the same interaction.** The brewing station listener and the vessel listener both handle `PlayerInteractEvent`. The priority and the cancel rule keep them apart, and the brewing station listener has to respect the cancelled flag.
- **A drink that is not in a vessel can hold several sips.** The decant produces a standard bottle that holds the decanted sips, so the sip logic on a plain bottle is not the single-sip case only. The bottle is still a potion, so the same replacement rule applies.
- **The payload version stays `1` while the meaning of `ext` grows.** A plugin that reads `ext` directly sees new keys. That is the price of the roadmap decision D4, and the keys are additive, so an older reader that ignores them keeps working.
- **A missing tier now means an empty effect list.** The drink builder used to fall back to a tier when the tier was missing, and that fallback handed the empty vessel the nausea of a burnt brew. Every new caller of the builder has to pass a tier for every drink it builds.
- **A prerequisite can name a preset that does not exist.** The registry resolves the prerequisites in a second pass and drops a preset whose prerequisite is missing or cyclic, logging the reason in both cases, so a typo costs one vessel rather than the whole file.
- **The prerequisite is registered as a snapshot of the empty vessel.** The item the recipe asks for is built when the recipe is registered, so a change to the look of a vessel is only picked up by the next configuration reload.
- **The blended score is cut down, so a vessel drifts downward as it is filled.** A vessel that receives bottles of a slightly better score never rises above the score it already had. That is the price of never promoting a brew by a rounding, and it is the reason the rule is stated as a floor rather than as an average.
- **A different quality dilutes a vessel to the weak tier.** When a brew of a different quality is poured into a vessel, the vessel becomes `QualityTier.WEAK` and loses its potency bonus. Two artisan brews keep the artisan tier, and their potency bonus follows the blended score.
- **A vessel that is diluted keeps the effects of its recipe, but the dose of its mix.** A vessel that falls to the weak tier carries the first effect of its recipe like any weak brew, and its duration is the blended duration of the doses it holds. The blend is stored per effect type, so an effect that only one of the bottles carries is diluted by the sips of the other one.
- **A rapid click is silent on the second click.** A player who clicks twice in half a second sees the answer once, which keeps the screen calm and the cue quiet, and the frame still stays locked.
- **The CI pipeline runs on Linux and on Windows, the three Paper versions run in parallel, and the workflow only reads the repository, so a release is published by hand from the verified artifact.**

## Migration Plan

None of the stored data is rewritten. The payload schema version stays `1`, and the `ext` object gains keys that older readers ignore.

- A bottle written by v0.8.0 has no `sips_left` and no `sips_total` and is read as one sip out of one in a standard bottle.
- A bottle whose `vessel_id` names a vessel that is not loaded is read as one sip out of one in a standard bottle, and the item stays usable.
- `active-sessions.json` is untouched and its schema version stays `1`.
- The new `vessels.yml` is written on first enable; a server that already has a data folder gets the file next to `recipes.yml` and `messages.yml`.
- The new `is_water` flag in `ext` is absent for v0.8.0 bottles and bottles that hold brews, and those are read as not-water vessels.

Rolling back to v0.8.0 leaves vessels in the world as potions that the old plugin does not recognize. Their payload still parses, because the version is unchanged, and the old plugin treats them as ordinary bottles.

## CI Pipeline

The GitHub Actions pipeline has two jobs: `verify` and `smoke-test`. The `verify` job runs on a matrix of `ubuntu-latest` and `windows-latest` with the fail-fast switch off; the Linux leg builds with `./gradlew build --no-daemon`, audits the jar with `pwsh -File scripts/audit-jar.ps1`, validates the specs with OpenSpec on Node 22, and uploads the jar as the `plugin-jar` artifact, and the Windows leg builds with `.\gradlew.bat build --no-daemon`. The `smoke-test` job needs `verify`, runs on `ubuntu-latest`, and tests Paper 26.1.2, 26.2, and 26.3 in parallel. The workflow asks for `contents: read` only: there is no tag trigger, no release job, and no bot, so a release is published by hand from the artifact. A newer run for the same ref cancels the older one, except on `main`.

## Open Questions

None.
