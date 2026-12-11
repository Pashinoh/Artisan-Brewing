# Tasks

## 1. Payload: the portion state

- [x] 1.1 Extend `config/BrewPayload.kt` with typed accessors for the portion state (`vessel_id`, `sips_left`, `sips_total`, `base_duration_ticks`) that read the untyped `ext` map without failing on a missing key or a value that is not a number — verify: `BrewPayloadTest` asserts the accessors read a written payload and return the defaults for a payload without them
- [x] 1.2 Add the portion state to the extension entries that `BeverageFactory` writes, keeping the schema version at `1` and leaving the existing `batch_index` and `potency_bonus` entries untouched — verify: `BrewPayloadGoldenFixtureTest` still parses the v0.8.0 fixture and a new assertion covers the written portion entries
- [x] 1.3 Make the payload reader fall back to one sip out of one for a payload without `sips_left` and `sips_total`, and for a payload whose `vessel_id` names a vessel that is not loaded, without throwing — verify: a new test covers the legacy payload and the unknown vessel payload

## 2. SipEngine: the dose rules

- [x] 2.1 Add `engine/SipEngine.kt` as a pure object with `doseTicks(baseTicks)` that returns the undivided duration of a dose, so that a sip is one full dose and is never cut down — verify: `SipEngineTest` asserts that a dose keeps the whole duration and that the duration never changes while the liquid is divided
- [x] 2.2 Add the vessel arithmetic to `SipEngine` as transformations over the base duration, the total, and the left count: the sips a pour adds, the sips a decant moves, and the new base, total, and left of each side — verify: `SipEngineTest` covers a pour into an empty vessel, a pour into a partly filled vessel, a decant that leaves sips behind, and a decant that empties the vessel, and asserts that the base duration of the liquid never changes while it is divided
- [x] 2.3 Add `SipEngine.blendScore` for weighted average blending cut down — verify: tests assert 98+99=98, 94+95=94, 99+99=99
- [x] 2.4 Add `SipEngine.blendQuality` for quality blending, same quality keeps tier, different quality dilutes to WEAK, two ARTISAN keep ARTISAN — verify: tests assert ARTISAN+ARTISAN=ARTISAN, ARTISAN+WEAK=WEAK, WEAK+WEAK=WEAK

## 3. The drink item: the full dose and the pips

- [x] 3.1 Change `engine/BeverageFactory.kt` so the duration of every effect on the item is the full undivided dose from `SipEngine`, with the flags `ambient = false`, `particles = true`, and `icon = true` kept — verify: `BeverageFactoryTest` asserts the duration of a divided drink and the visibility flags
- [x] 3.2 Add the pip line to the lore of every brewed drink, one pip per slot with a filled pip for a dose that is present and an empty pip for a free slot, and never a duration in seconds — verify: `BeverageFactoryTest` asserts the pip line for a divided drink, asserts that a plain bottle shows one filled pip, and asserts that no lore line shows a duration
- [x] 3.3 Add the pip characters and the number of pips to `engine/SensoryCues.kt` so the lore and the API read them from one place — verify: `SensoryCues` exposes the filled and the empty pip and the test asserts them

## 4. The drink item: the sip consumption

- [x] 4.1 Add `listener/SipConsumeListener.kt` that answers `PlayerItemConsumeEvent` in the main hand and in the off hand, replacing the consumed item with the same drink carrying one sip less and an updated pip lore — verify: a test asserts the replacement of a drink with more than one sip
- [x] 4.2 Make the replacement of the last sip of a custom vessel the empty custom vessel instead of a plain glass bottle, and keep the plain glass bottle for a standard drink of one sip — verify: a test asserts both replacements
- [x] 4.3 Publish the sip event from the same place that replaces the consumed item, carrying the view of the brew and the player — verify: a test asserts that the event is published once per consumed sip and not for an item without a payload

## 5. Vessels: the configuration and the recipes

- [x] 5.1 Add `src/main/resources/vessels.yml` with the `carafe` preset (at most three sips, one sip per poured bottle) and the `travelers_flask` preset (at most six sips, one sip per poured bottle), each with its crafting materials and its optional `item_model` and `custom_model_data` — verify: `ShippedVesselPresetsTest` asserts the two presets and their numbers
- [x] 5.2 Add `config/VesselRegistry.kt` and `config/VesselPreset.kt` that load the presets from the `vessels` section of `vessels.yml` and skip a preset with an empty id, a non-positive sip limit, a non-positive sips per bottle, or a sips per bottle above the limit, reporting every error — verify: `VesselRegistryTest` asserts the valid presets load, the invalid ones are skipped with an error, and the valid ones still load beside an invalid one
- [x] 5.3 Write `vessels.yml` into the data folder on first enable and read it on every configuration reload — verify: the file exists in the data folder after an enable and a reload picks up a changed file
- [x] 5.4 Register one shapeless crafting recipe per loaded preset under the key `artisanbrewing:vessel_<id>`, remove the recipes of presets that are no longer loaded on a reload, and remove every recipe on disable — verify: the recipe exists after an enable, the recipe of a removed preset is gone after a reload, and no recipe is left after a disable
- [x] 5.5 Set the maximum stack size of every filled and every empty vessel to one — verify: a test asserts the stack size of both states

## 6. Vessels: the transfers

- [x] 6.1 Add `listener/VesselTransferListener.kt` that pours a brewed bottle from the off hand into the vessel in the main hand, adding the sips the vessel takes from one bottle without passing its sip limit, and replacing the bottle with an empty glass bottle — verify: a test asserts the sips of the vessel and the empty glass bottle
- [x] 6.2 Refuse a pour when the vessel cannot take the whole contribution, when the recipe of the bottle differs from the brew in the vessel, when the bottle was already partly drunk, or when the vessel holds clean water, keeping both items and showing the refusal in the Action Bar — verify: the test asserts the four refusals and that the items did not change
- [x] 6.3 Blend the quality: when the recipe matches, a different quality is blended and dilutes the vessel to the weak tier; same quality keeps the tier; two artisan brews keep artisan tier — verify: tests assert the quality blending rules and the score blending
- [x] 6.4 Make the same listener decant sips from a filled vessel in the main hand into an empty glass bottle in the off hand, moving up to the sips the vessel takes from one bottle and keeping the rest in the vessel — verify: a test asserts the split of the sips and the bottle that was produced
- [x] 6.5 Run the vessel listener at `EventPriority.LOWEST`, ignore a cancelled event, and cancel the event it handles, and make the brewing station listener return early on a cancelled event — verify: a test asserts that a vessel in the main hand never reaches the brewing station as an ingredient
- [x] 6.6 Make sure no crafting recipe moves liquid, so that a filled vessel in a crafting grid never yields sips — verify: a test asserts that the registered recipes of the plugin produce no result that carries a payload

## 7. Aroma inspection

- [x] 7.1 Add `listener/AromaInspectListener.kt` that answers `PlayerItemFrameChangeEvent` for an item frame or a glowing item frame that holds an item with a valid payload, cancelling the rotation — verify: a test asserts that the rotation of a framed brew is cancelled and that the rotation of a frame without a brew is not
- [x] 7.2 Release six motes of daylight and three wisps, and play no sound — verify: the test asserts the particle count and that no sound is played
- [x] 7.3 Show the aroma hint in the Action Bar for 1.5 seconds through `HudPriorityLock`, naming the display name of the recipe, the qualitative tier cue, and the heat source, and carrying no number — verify: a test asserts the content of the hint and that no second count is in it
- [x] 7.4 Leave a sneaking player alone, so that the frame still rotates and the interaction is not cancelled — verify: a test asserts that a sneaking click is not answered and not cancelled
- [x] 7.5 Handle `PlayerItemFrameChangeEvent` at `EventPriority.LOWEST` with `ignoreCancelled = true`: cancel rotation of a frame that holds a brew unless the player sneaks — verify: tests assert rotation is cancelled for a brew, allowed for empty vessel, allowed for sneaking player
- [x] 7.6 Answer the click from the frame change event alone, so that no entity interaction event can answer it a second time — verify: the listener test asserts that one click releases the motes, the wisps, and the cue once
- [x] 7.7 Provide `aroma.hint` as a built-in fallback in `MessageConfig` — verify: test asserts hint is shown even when messages file lacks the key

## 8. The public API

- [x] 8.1 Add `api/BrewData.kt` as a read-only interface that reports the recipe id, the quality tier, the score, the heat source, the brewer UUID, the brewer name, the remaining sips, the total sips, and the potency bonus of a brew, and exposes no way to change the brew — verify: a test asserts every reported field and asserts that the interface has no mutating operation
- [x] 8.2 Add `api/BrewSippedEvent.kt` as a Bukkit event that carries the view of the brew and the player who drank it — verify: the event has a handler list and is published once per consumed sip
- [x] 8.3 Build the view of a brew from the payload of an item, and report no brew for an item that carries no payload — verify: a test asserts the view of a brewed bottle and the absence of a view for an empty hand

## 9. Documentation

- [x] 9.1 Update `docs/DESIGN.md` with the portion state of the payload, the division rules, the vessel presets and their transfers, the aroma inspection, and the public API — verify: the document has no stale statement that a bottle is always a single dose and it names the new file `vessels.yml`
- [x] 9.2 Update `README.md` with the new `vessels.yml` file in the plugin data folder and the two-hand transfer and the aroma inspection — verify: the operational notes match the implemented behavior
- [x] 9.3 Update `docs/ROADMAP.md` so the v0.8.5 entry matches the shipped behavior — verify: the entry names the two presets, the sips, and the aroma inspection

## 10. Verification

- [x] 10.1 Run the full build and confirm it is warning-free — verify: `.\gradlew.bat build --no-daemon` reports `BUILD SUCCESSFUL` with no compiler warnings and no unused-import failures
- [x] 10.2 Run the jar audit — verify: `scripts\audit-jar.ps1` exits 0 with `OVERALL: PASS`, `Forbidden libraries: 0`, `Internal references: 0`, and every resource of the plugin found in the jar
- [x] 10.3 Run the cross-version smoke test — verify: `scripts\smoke-test.ps1` exits 0 with 26.1.2, 26.2, and 26.3 all `PASS`, and each log contains `Artisan Brewing active`
- [x] 10.4 Validate the OpenSpec change and the main specs — verify: `openspec validate --all --strict` reports 0 failed

## 11. Stabilization of the released beta

- [x] 11.1 Give the aroma wisps the spell data of the recipe, so that the particle carries the color of the recipe instead of a bare color — verify: the test asserts that the released particle is a `Particle.Spell` whose data holds the color of the recipe
- [x] 11.2 Answer a single click on a frame once, and leave a frame that holds a vessel without a brew alone — verify: the tests assert that one click smells once and that a frame with an empty vessel is untouched
- [x] 11.3 Build the empty vessel as a potion without any effect, so that it never grants the nausea of a burnt brew — verify: the test asserts that the effect list of an empty vessel is empty
- [x] 11.4 Refuse the consumption of an empty vessel with a cancelled event, a dull tap, and a hint in the Action Bar — verify: the tests assert the cancellation, the sound, and the message
- [x] 11.5 Make the transfer symmetric, so that the vessel and the bottle may each be in either hand, refuse a bottle that was already partly drunk, and take exactly one bottle out of a stack on a decant — verify: the tests assert the pour and the decant in both directions, the refusal, and the stack size
- [x] 11.6 Let a vessel preset name a prerequisite vessel with `vessel:<id>`, resolve the prerequisites in a second pass, and drop a preset whose prerequisite is missing or cyclic — verify: the tests assert the resolution, a prerequisite declared later in the file, a missing prerequisite, a cycle, and a self-reference
- [x] 11.7 Register the prerequisite as an exact choice of the empty vessel, so that a filled vessel and a plain bottle never craft an upgrade — verify: the tests assert that a plain bottle and a filled carafe do not craft the traveler's flask
- [x] 11.8 Ship the carafe from glass, brick, and honeycomb, and the traveler's flask from the empty carafe, leather, a copper ingot, and an amethyst shard — verify: the test asserts the ingredients of the shipped presets
- [x] 11.9 Write `CONTRIBUTING.md`, simplify `README.md`, and sync `docs/DESIGN.md`, `docs/ROADMAP.md`, and the changelog — verify: the documents name the prerequisites, the empty vessel, the symmetric transfer, and the four gates

## 12. Stabilization of the released beta: the second round

- [x] 12.1 Keep a vessel away from the water: look along the sight of the player with `player.rayTraceBlocks(5.0, FluidCollisionMode.SOURCE_ONLY)` whenever a vessel is held in either hand, and cancel the interaction when the ray hits a water source or a waterlogged block — verify: the listener test asserts the cancellation for a water source, for a waterlogged block, and for a vessel in the off hand
- [x] 12.2 Cut the blended score down instead of rounding it up, so a vessel never reaches a score that its bottles did not reach, and recompute the potency bonus from the blended score — verify: `SipEngineTest` asserts that 98 and 99 blend to 98, that 94 and 95 blend to 94, and that 99 and 99 blend to 99
- [x] 12.3 Cancel the interaction on every refused pour and decant, so a refused bottle is never drunk by the same click — verify: the listener test asserts the cancellation of a refused pour and of a refused decant
- [x] 12.4 Move liquid only on the main hand, so one click never pours and then decants what it just poured — verify: the listener test asserts that an off hand event moves nothing
- [x] 12.5 Do nothing and say nothing when both hands hold empty containers — verify: the listener test asserts that neither item changes and that no refusal is shown
- [x] 12.6 Tell the player at the brewing station to bottle the brew first before pouring it into a vessel — verify: the listener test asserts the wording of the Action Bar refusal
- [x] 12.7 Sync the change folder, `docs/DESIGN.md`, `docs/ROADMAP.md`, `CHANGELOG.md`, and `README.md` with the floor averaging and the source-only water protection — verify: the documents name both rules and carry no stale statement about divided sips or the old sip counts
- [x] 12.8 Run the four gates on the settled state — verify: `.\gradlew.bat clean build --no-daemon` reports `BUILD SUCCESSFUL`, the jar audit reports `OVERALL: PASS`, the smoke test reports 26.1.2, 26.2, and 26.3 all `PASS`, and `openspec validate --all --strict` reports 0 failed

## 13. Stabilization of the released beta: the third round

- [x] 13.1 Blend quality: same quality keeps tier, different quality dilutes to WEAK, two ARTISAN keep ARTISAN — verify: `SipEngine.blendQuality` tests assert the three cases
- [x] 13.2 The score is weighted average cut down: 99+97=98, 98+99=98, 99+99=99 — verify: `SipEngine.blendScore` tests assert these exact values
- [x] 13.3 Scoop water into an empty vessel from a water source, waterlogged block, or idle cauldron — verify: tests assert the vessel gains a pip, the cauldron loses one level, and the click is answered
- [x] 13.4 Refill a cauldron from a water vessel, leaving the empty vessel in hand when the last pip is poured — verify: test asserts the cauldron gains a water level, the vessel loses a pip, and the empty vessel appears in hand
- [x] 13.5 Drink a water vessel: extinguish fire, grant no effect, leave empty vessel in hand — verify: test asserts the player is no longer on fire, has no potion effect, and receives an empty vessel
- [x] 13.6 Decant water into a plain glass bottle as a vanilla water bottle — verify: test asserts the bottle is a water potion and the vessel loses one pip
- [x] 13.7 Refuse pouring brew into a water vessel and refuse scooping water into a brew vessel — verify: listener tests assert refusal with `feedback.vessel-water-mixed`
- [x] 13.8 Cancel rotation of a framed brew, allow sneaking to rotate — verify: rotation tests assert the frame is not rotated for a brew, allowed for empty vessel, allowed for sneaking
- [x] 13.9 Answer one click once, because the answer comes from the frame change event alone — verify: test asserts that one click releases the motes, the wisps, and the cue once
- [x] 13.10 Built-in fallback for aroma hint — verify: `MessageConfig` test asserts the hint is shown even when the messages file lacks `aroma.hint`
- [x] 13.11 Sync documentation with all changes — verify: docs/DESIGN.md, docs/ROADMAP.md, CHANGELOG.md, README.md reflect all new behaviors
- [x] 13.12 Run documentation validation and four gates — verify: `openspec validate --all --strict` reports 0 failed, build passes, jar audit passes, smoke test passes

## 14. The release of v0.8.5

- [x] 14.1 Release six motes of daylight and three wisps 0.35 blocks in front of the frame and play no sound — verify: `AromaInspectListenerTest` asserts the particle types, the counts, the spell and dust data, the offset, and that no sound is played
- [x] 14.2 Hold the answer back for 500 milliseconds per player — verify: the listener test asserts that a second click inside the cooldown releases no mote and no cue, and that the answer returns after the cooldown
- [x] 14.3 Send the hint while the HUD lock holds the line for 1.5 seconds — verify: the listener test asserts that the HUD is held after the answer
- [x] 14.4 Never let the aroma hint go silent — verify: the listener test asserts that a missing and a blank aroma hint still render the hint
- [x] 14.5 Promote the project version to 0.8.5 and sync the changelog, the design document, the roadmap, and the readme — verify: the documents name the release version and carry no stale beta version
- [x] 14.6 Run the four gates on the settled state — verify: `.\gradlew.bat clean build --no-daemon` reports `BUILD SUCCESSFUL`, the jar audit reports `OVERALL: PASS`, the smoke test reports 26.1.2, 26.2, and 26.3 all `PASS`, and `openspec validate --all --strict` reports 0 failed

## 15. The visible aroma and the pipeline

- [x] 15.1 Answer the click from the frame change event alone — verify: `AromaInspectListenerTest` asserts that the rotation of a framed brew is cancelled and that the rotation of a frame without a brew is not
- [x] 15.2 Release six motes of daylight and three wisps 0.35 blocks in front of the frame and play no sound — verify: the listener test asserts the particle types, the counts, the spell and dust data, the offset, and that no sound is played
- [x] 15.3 Answer an unknown recipe with a readable name and a warm amber color — verify: the listener test asserts the name of an unknown recipe and the amber color of the mote
- [x] 15.4 Hold the feedback back for 500 milliseconds per player — verify: the listener test asserts that a second click inside the cooldown releases no mote and no cue, and that the answer returns after the cooldown
- [x] 15.5 Ship the pipeline — verify: `.github\workflows\ci.yml` runs the build, the jar audit, and the spec validation on Linux, the build on Windows, and the parallel smoke test on Paper 26.1.2, 26.2, and 26.3, and it never publishes a release
- [x] 15.6 Run the scripts on Linux and on Windows — verify: `.gitattributes` keeps `gradlew` and `*.sh` on LF and `*.bat` on CRLF, `gradlew` is executable in git, and the scripts build every path with `Join-Path`
- [x] 15.7 Run the pipeline once per pull request — verify: `on.push` is limited to `main`, so a push to a branch runs only the pull request pipeline

## 16. The calibration of the score and the duration

- [x] 16.1 Score a harvest by its tier band: 0 for a burnt or ruined brew, 40 to 69 for a weak brew, 70 to 100 for an artisan brew — verify: `ExtractionEngineTest` asserts the bottom and the top of the weak band, the bottom and the top of the artisan band, and that a burnt or raw brew has no score
- [x] 16.2 Scale the duration of an artisan brew with its score, from 0.90 to `high-precision-duration-multiplier`, without a gap, and record the scaled duration as `base_duration_ticks` — verify: `BeverageFactoryTest` asserts the multiplier of a score of 70, 85, and 100 and the duration of the effect of such a brew
- [x] 16.3 Keep the high precision mark a mark: the `★` and the `potency_bonus` stay tied to the threshold and never change a duration — verify: the listener test asserts that a brew below the threshold carries no bonus and that a brew above it does
- [x] 16.4 Blend the duration of a vessel with the same weighted average that blends its score, per effect type — verify: `SipEngineTest` asserts the blend of one duration and of a map of durations, and the listener test asserts the duration of a vessel and of a vessel that was diluted
- [x] 16.5 Let the stored dose decide how long the effects of a drink last, so a vessel never hands out a stronger sip than the brew it holds — verify: `BeverageFactoryTest` asserts that a divided drink keeps the dose it carries
- [x] 16.6 Sync the specs, `docs/DESIGN.md`, `docs/ROADMAP.md`, and `CHANGELOG.md` with the calibration — verify: the documents name the bands, the scale, and the blend, and carry no stale statement about the old score curve or the old duration rule
