# Tasks

## 1. Payload: the portion state

- [x] 1.1 Extend `config/BrewPayload.kt` with typed accessors for the portion state (`vessel_id`, `sips_left`, `sips_total`, `base_duration_ticks`) that read the untyped `ext` map without failing on a missing key or a value that is not a number Ã¢â‚¬â€ verify: `BrewPayloadTest` asserts the accessors read a written payload and return the defaults for a payload without them
- [x] 1.2 Add the portion state to the extension entries that `BeverageFactory` writes, keeping the schema version at `1` and leaving the existing `batch_index` and `potency_bonus` entries untouched Ã¢â‚¬â€ verify: `BrewPayloadGoldenFixtureTest` still parses the v0.8.0 fixture and a new assertion covers the written portion entries
- [x] 1.3 Make the payload reader fall back to one sip out of one for a payload without `sips_left` and `sips_total`, and for a payload whose `vessel_id` names a vessel that is not loaded, without throwing Ã¢â‚¬â€ verify: a new test covers the legacy payload and the unknown vessel payload

## 2. SipEngine: the division rules

- [x] 2.1 Add `engine/SipEngine.kt` as a pure object with `perSipTicks(baseTicks, sipsTotal)` that rounds the share down, lifts a share below 20 ticks to 20 ticks when the undivided duration is at least 20 ticks, keeps a share of at least one tick otherwise, and never returns more than the undivided duration Ã¢â‚¬â€ verify: `SipEngineTest` covers the proportional split, the floor, the sub-second case, and the single-sip case
- [x] 2.2 Add the vessel arithmetic to `SipEngine` as transformations over the base duration, the total, and the left count: the sips a pour adds, the sips a decant moves, and the new base, total, and left of each side Ã¢â‚¬â€ verify: `SipEngineTest` covers a pour into an empty vessel, a pour into a partly filled vessel, a decant that leaves sips behind, and a decant that empties the vessel, and asserts that the base duration of the liquid never changes while it is divided

## 3. The drink item: divided durations and pips

- [x] 3.1 Change `engine/BeverageFactory.kt` so the duration of every effect on the item is the per-sip duration from `SipEngine`, with the flags `ambient = false`, `particles = true`, and `icon = true` kept Ã¢â‚¬â€ verify: `BeverageFactoryTest` asserts the durations of a divided drink and the visibility flags
- [x] 3.2 Add the pip line to the lore of a drink that was divided, one pip per sip with a filled pip for a sip that is present, and leave the lore of a drink that was never divided unchanged Ã¢â‚¬â€ verify: `BeverageFactoryTest` asserts the pip line for a divided drink, asserts that an undivided drink keeps the lines it had before, and asserts that no lore line shows a duration
- [x] 3.3 Add the pip characters and the number of pips to `engine/SensoryCues.kt` so the lore and the API read them from one place Ã¢â‚¬â€ verify: `SensoryCues` exposes the filled and the empty pip and the test asserts them

## 4. The drink item: the sip consumption

- [x] 4.1 Add `listener/SipConsumeListener.kt` that answers `PlayerItemConsumeEvent` in the main hand and in the off hand, replacing the consumed item with the same drink carrying one sip less and an updated pip lore Ã¢â‚¬â€ verify: a test asserts the replacement of a drink with more than one sip
- [x] 4.2 Make the replacement of the last sip of a custom vessel the empty custom vessel instead of a plain glass bottle, and keep the plain glass bottle for a standard drink of one sip Ã¢â‚¬â€ verify: a test asserts both replacements
- [x] 4.3 Publish the sip event from the same place that replaces the consumed item, carrying the view of the brew and the player Ã¢â‚¬â€ verify: a test asserts that the event is published once per consumed sip and not for an item without a payload

## 5. Vessels: the configuration and the recipes

- [x] 5.1 Add `src/main/resources/vessels.yml` with the `carafe` preset (at most four sips, two sips per poured bottle) and the `travelers_flask` preset (at most six sips, two sips per poured bottle), each with its crafting materials and its optional `item_model` and `custom_model_data` Ã¢â‚¬â€ verify: `ShippedVesselPresetsTest` asserts the two presets and their numbers
- [x] 5.2 Add `config/VesselRegistry.kt` and `config/VesselPreset.kt` that load the presets from the `vessels` section of `vessels.yml` and skip a preset with an empty id, a non-positive sip limit, a non-positive sips per bottle, or a sips per bottle above the limit, reporting every error Ã¢â‚¬â€ verify: `VesselRegistryTest` asserts the valid presets load, the invalid ones are skipped with an error, and the valid ones still load beside an invalid one
- [x] 5.3 Write `vessels.yml` into the data folder on first enable and read it on every configuration reload Ã¢â‚¬â€ verify: the file exists in the data folder after an enable and a reload picks up a changed file
- [x] 5.4 Register one shapeless crafting recipe per loaded preset under the key `artisanbrewing:vessel_<id>`, remove the recipes of presets that are no longer loaded on a reload, and remove every recipe on disable Ã¢â‚¬â€ verify: the recipe exists after an enable, the recipe of a removed preset is gone after a reload, and no recipe is left after a disable
- [x] 5.5 Set the maximum stack size of every filled and every empty vessel to one Ã¢â‚¬â€ verify: a test asserts the stack size of both states

## 6. Vessels: the transfers

- [x] 6.1 Add `listener/VesselTransferListener.kt` that pours a brewed bottle from the off hand into the vessel in the main hand, adding the sips the vessel takes from one bottle without passing its sip limit, and replacing the bottle in the off hand with an empty glass bottle Ã¢â‚¬â€ verify: a test asserts the sips of the vessel and the empty glass bottle
- [x] 6.2 Refuse a pour when the vessel cannot take the whole contribution, and refuse a pour when the recipe or the quality of the bottle differs from the brew in the vessel, keeping both items and showing the refusal in the Action Bar Ã¢â‚¬â€ verify: a test asserts the three refusals and that the items did not change
- [x] 6.3 Make the same listener decant sips from a filled vessel in the main hand into an empty glass bottle in the off hand, moving up to the sips the vessel takes from one bottle and keeping the rest in the vessel Ã¢â‚¬â€ verify: a test asserts the split of the sips and the bottle that was produced
- [x] 6.4 Run the vessel listener at `EventPriority.LOWEST`, ignore a cancelled event, and cancel the event it handles, and make the brewing station listener return early on a cancelled event Ã¢â‚¬â€ verify: a test asserts that a vessel in the main hand never reaches the brewing station as an ingredient
- [x] 6.5 Make sure no crafting recipe moves liquid, so that a filled vessel in a crafting grid never yields sips Ã¢â‚¬â€ verify: a test asserts that the registered recipes of the plugin produce no result that carries a payload

## 7. Aroma inspection

- [x] 7.1 Add `listener/AromaInspectListener.kt` that answers `PlayerInteractEntityEvent` for an item frame or a glowing item frame that holds an item with a valid payload, cancelling the interaction Ã¢â‚¬â€ verify: a test asserts that the interaction of a framed brew is cancelled and that the interaction of a frame without a brew is not
- [x] 7.2 Release two subtle wisps in the tint of the recipe of the brew and play a quiet inhale cue, both taken from `SensoryCues` Ã¢â‚¬â€ verify: the test asserts the particle count and the sound of the answer
- [x] 7.3 Show the aroma hint in the Action Bar for 1.5 seconds through `HudPriorityLock`, naming the display name of the recipe, the qualitative tier cue, and the heat source, and carrying no number Ã¢â‚¬â€ verify: a test asserts the content of the hint and that no second count is in it
- [x] 7.4 Leave a sneaking player alone, so that the frame still rotates and the interaction is not cancelled Ã¢â‚¬â€ verify: a test asserts that a sneaking click is not answered and not cancelled

## 8. The public API

- [x] 8.1 Add `api/BrewData.kt` as a read-only interface that reports the recipe id, the quality tier, the score, the heat source, the brewer UUID, the brewer name, the remaining sips, the total sips, and the potency bonus of a brew, and exposes no way to change the brew Ã¢â‚¬â€ verify: a test asserts every reported field and asserts that the interface has no mutating operation
- [x] 8.2 Add `api/BrewSippedEvent.kt` as a Bukkit event that carries the view of the brew and the player who drank it Ã¢â‚¬â€ verify: the event has a handler list and is published once per consumed sip
- [x] 8.3 Build the view of a brew from the payload of an item, and report no brew for an item that carries no payload Ã¢â‚¬â€ verify: a test asserts the view of a brewed bottle and the absence of a view for an empty hand

## 9. Documentation

- [x] 9.1 Update `docs/DESIGN.md` with the portion state of the payload, the division rules, the vessel presets and their transfers, the aroma inspection, and the public API Ã¢â‚¬â€ verify: the document has no stale statement that a bottle is always a single dose and it names the new file `vessels.yml`
- [x] 9.2 Update `README.md` with the new `vessels.yml` file in the plugin data folder and the two-hand transfer and the aroma inspection Ã¢â‚¬â€ verify: the operational notes match the implemented behavior
- [x] 9.3 Update `docs/ROADMAP.md` so the v0.8.5 entry matches the shipped behavior Ã¢â‚¬â€ verify: the entry names the two presets, the sips, and the aroma inspection

## 10. Verification

- [x] 10.1 Run the full build and confirm it is warning-free Ã¢â‚¬â€ verify: `.\gradlew.bat build --no-daemon` reports `BUILD SUCCESSFUL` with no compiler warnings and no unused-import failures
- [x] 10.2 Run the jar audit Ã¢â‚¬â€ verify: `scripts\audit-jar.ps1` exits 0 with `OVERALL: PASS`, `Forbidden libraries: 0`, `Internal references: 0`, and every resource of the plugin found in the jar
- [x] 10.3 Run the cross-version smoke test Ã¢â‚¬â€ verify: `scripts\smoke-test.ps1` exits 0 with 26.1.2, 26.2, and 26.3 all `PASS`, and each log contains `Artisan Brewing active`
- [x] 10.4 Validate the OpenSpec change and the main specs Ã¢â‚¬â€ verify: `openspec validate --all --strict` reports 0 failed
