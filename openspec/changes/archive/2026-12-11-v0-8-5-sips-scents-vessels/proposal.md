# Proposal

## Why

A brewed bottle today is a single dose: drinking it ends the brew, there is no way to look at a bottle before committing to it, no way to carry a brew on a journey, and no way for another plugin to read a brew without reaching into the internals of this plugin. v0.8.5 turns the bottle into a portion, lets a vessel decide how large a portion is, adds a way to smell a brew instead of drinking it, and opens the first public API surface.

## What Changes

- **Multi-sip drinks.** The payload extension object gains `vessel_id`, `sips_left`, `sips_total`, and `base_duration_ticks` (Decision D4). A sip is one full dose, so the effect time of a drink is never divided and never cut down. The duration lives on the potion metadata with the visibility flags `ambient = false`, `particles = true`, `icon = true`, and the lore shows pips (`◉ ◉ ○ ○`) instead of seconds.
- **Drinking one sip returns the vessel.** A `PlayerItemConsumeEvent` in either hand replaces the consumed item with the vessel that holds one sip less, and the last sip returns the empty vessel instead of a plain glass bottle, so a custom vessel is never lost to vanilla.
- **Parametric vessels.** A new `vessels.yml` ships two presets, a carafe that holds three sips and a traveler's flask that holds six, each taking one sip from a bottle and craftable from configured materials. Filled and empty vessels never stack, and their crafting recipes are registered on enable and reload and unregistered on disable.
- **Vessels upgrade each other.** An ingredient of a vessel preset may be `vessel:<id>`, which asks for the empty vessel of another preset, so the traveler's flask is crafted from the empty carafe. The registry resolves the prerequisites in a second pass, so a prerequisite may be declared later in the file, and it drops a preset whose prerequisite is missing or cyclic, logging the reason.
- **An empty vessel is empty.** The empty vessel is a glass bottle without any effect, so it never grants the nausea of a burnt brew, and drinking it is refused with a dull tap and a hint in the Action Bar.
- **Transfer by hand.** A bottle in one hand is poured into the vessel in the other hand, and a filled vessel is decanted into an empty glass bottle in the other hand, in either direction. A different recipe is refused, a different quality dilutes the vessel to the weak tier, the score and the duration of every effect are the weighted average cut down, and a vessel stores clean water instead of never scooping it. Water and brew never share a vessel. A partly drunk bottle is refused, a refused transfer cancels the click, one click moves liquid once, and no liquid moves through a crafting grid.
- **Diegetic aroma inspection.** Right-clicking a frame that holds a brewed drink shows six motes of daylight and three wisps in the tint of the recipe and shows a hint on the Action Bar. The inspection is visual only and makes no sound. The frame never rotates unless the player sneaks. A rapid click is answered once. An unknown recipe answers with a readable name and a warm amber color. The hint is shown even when the messages file of the server is older or empties the key.
- **Public API foundation.** The package `com.server.brewing.api` gains a read-only `BrewData` view of a brew and a `BrewSippedEvent` that is published whenever a player consumes a sip.
- **Payload compatibility.** The payload schema version stays `1` and `active-sessions.json` is untouched. A bottle from an earlier release without sip entries reads as one sip out of one, and an unknown or removed vessel falls back to a standard glass bottle with one sip (Decision D7).

## Capabilities

### New Capabilities

- `brew-multi-sip`: how a brewed drink is portioned into sips, how the full dose of a sip is built and stored, how the remaining sips are shown, and what a sip consumption does to the item.
- `brew-vessels`: the configurable vessel presets, their crafting recipes, the hand-driven pour and decant transfers, and the rules that keep two brews apart.
- `brew-aroma-inspection`: how a framed drink answers a right click, what the aroma hint says, and when the frame keeps its vanilla behavior.
- `brew-public-api`: the read-only view of a brew that other plugins can read, and the event that reports a sip.

### Modified Capabilities

- `brew-recipe-data-model`: the payload extension object carries the portion state of a drink, a payload without that state reads as one sip in a standard glass bottle, and an unknown vessel falls back to the standard glass bottle.

## Impact

- **Configuration**: a new `src/main/resources/vessels.yml` with the `carafe` and `travelers_flask` presets; `messages.yml` gains the transfer refusals, the empty-vessel hint, the aroma hint, `feedback.vessel-water-mixed`, and `item.water-name`; `config.yml` is unchanged.
- **Sources**: new `api/BrewData.kt`, `api/BrewSippedEvent.kt`, `engine/SipEngine.kt`, `config/VesselRegistry.kt`, `config/VesselPreset.kt`, `config/VesselIngredient.kt`, `listener/SipConsumeListener.kt`, `listener/VesselTransferListener.kt`, and `listener/AromaInspectListener.kt`; `config/BrewPayload.kt`, `engine/BeverageFactory.kt`, `engine/SensoryCues.kt`, and `BrewingPlugin.kt` are extended.
- **Tests**: new unit tests for `SipEngine`, `VesselRegistry`, the v0.8.5 payload parsing, and the shipped vessel presets; the existing suite keeps passing.
- **Runtime**: no new dependency, no NMS, no deprecated Paper API, and the payload schema version stays `1`.
- **Documentation**: `docs/DESIGN.md`, `README.md`, and `CONTRIBUTING.md` describe the vessels file, the sip rules, the aroma inspection, and the contribution workflow.
- **CI pipeline**: the build, the jar audit, the spec validation, and the parallel smoke test on Paper 26.1.2, 26.2, and 26.3 run on Linux and on Windows for every push and pull request; a release is published by hand from the verified artifact.
