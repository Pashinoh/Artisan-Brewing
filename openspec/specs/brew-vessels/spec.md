# brew-vessels Specification

## Purpose
Establishing the configurable vessels that carry a brew: the presets in `vessels.yml`, their crafting recipes, the hand-driven pour and decant transfers between a bottle and a vessel, and the rules that keep two brews apart.

## Requirements

### Requirement: Vessel presets are configurable
The system SHALL load vessel presets from `vessels.yml`, where each preset declares its id, the maximum number of sips it holds, the number of sips one poured bottle contributes, the materials and the prerequisite vessels that craft it, and the optional visual fields `item_model` and `custom_model_data`.

#### Scenario: A valid preset loads
- **WHEN** `vessels.yml` declares a preset with a positive sip limit and a positive sips per bottle within that limit
- **THEN** the system loads that preset with its sip limit, its sips per bottle, and its crafting ingredients

#### Scenario: A preset without visual fields loads
- **WHEN** a preset declares no `item_model` and no `custom_model_data`
- **THEN** the system loads that preset and the vessel it makes uses the vanilla appearance

### Requirement: An invalid vessel preset is skipped
The system SHALL skip a preset whose id is empty, whose sip limit is not positive, whose sips per bottle is not positive, or whose sips per bottle exceeds its sip limit, and SHALL record an error naming the preset, without stopping the server.

#### Scenario: A preset without an id is rejected
- **WHEN** a preset in `vessels.yml` declares no id
- **THEN** the system skips that preset and records an error naming the missing id

#### Scenario: A preset with a broken sip limit is rejected
- **WHEN** a preset declares a sip limit of zero or fewer, or declares more sips per bottle than its limit
- **THEN** the system skips that preset and records an error naming the offending values

#### Scenario: A faulty vessel file does not stop the server
- **WHEN** `vessels.yml` contains an invalid preset beside valid ones
- **THEN** the server keeps running, the valid presets load, and the error is logged to the console

### Requirement: The shipped vessel presets exist
The system SHALL ship a `carafe` preset that holds at most three sips and takes one sip from one poured bottle, and a `travelers_flask` preset that holds at most six sips and takes one sip from one poured bottle, so that both a small and a large vessel are available out of the box.

#### Scenario: The carafe is shipped
- **WHEN** the shipped `vessels.yml` presets are inspected
- **THEN** the `carafe` preset holds at most three sips and takes one sip from one poured bottle

#### Scenario: The traveler's flask is shipped
- **WHEN** the shipped `vessels.yml` presets are inspected
- **THEN** the `travelers_flask` preset holds at most six sips and takes one sip from one poured bottle

#### Scenario: The shipped presets craft from materials
- **WHEN** the crafting ingredients of the shipped presets are inspected
- **THEN** the carafe asks for glass, brick, and honeycomb, and the traveler's flask asks for the empty carafe, leather, a copper ingot, and an amethyst shard

### Requirement: A vessel is crafted from its materials
The system SHALL register one crafting recipe per loaded vessel preset, so that a player crafts an empty vessel from the ingredients the preset declares, and SHALL remove those recipes again when the plugin is disabled. A recipe for a preset that is no longer loaded SHALL be removed when the configuration is reloaded.

#### Scenario: A vessel is crafted
- **WHEN** a player crafts the ingredients of a loaded vessel preset
- **THEN** the player receives an empty vessel of that preset

#### Scenario: The recipes are registered on enable and reload
- **WHEN** the plugin is enabled or its configuration is reloaded
- **THEN** one crafting recipe exists for every loaded vessel preset

#### Scenario: The recipes are removed on disable
- **WHEN** the plugin is disabled
- **THEN** no crafting recipe of a vessel preset remains registered

#### Scenario: A recipe of a removed preset is withdrawn
- **WHEN** the configuration is reloaded without a preset that was loaded before
- **THEN** the crafting recipe of that preset no longer exists

### Requirement: A vessel can be the ingredient of another vessel
The system SHALL accept the ingredient `vessel:<id>` in a vessel preset, where it asks for the empty vessel of the preset with that id, and SHALL resolve it even when the prerequisite preset is declared later in the file.

#### Scenario: A prerequisite vessel is resolved
- **WHEN** a player crafts the ingredients of a preset that names a prerequisite vessel
- **THEN** the player receives the empty vessel of that preset

#### Scenario: The prerequisite may be declared later
- **WHEN** a preset names a prerequisite vessel that is declared after it in `vessels.yml`
- **THEN** the system loads both presets and registers the recipe of the dependent one

#### Scenario: A missing prerequisite is skipped
- **WHEN** a preset names a prerequisite vessel that is not loaded
- **THEN** the system skips that preset, registers no recipe for it, and logs an error naming the prerequisite

#### Scenario: A cyclic prerequisite is skipped
- **WHEN** two presets name each other as prerequisite, or a preset names itself
- **THEN** the system skips every preset of that cycle and logs an error naming the cycle

#### Scenario: Only the empty vessel satisfies a prerequisite
- **WHEN** a player offers a filled vessel where a prerequisite vessel is asked for
- **THEN** the craft does not happen and the filled vessel stays in the grid

### Requirement: Vessels never stack
The system SHALL set the maximum stack size of every filled and every empty custom vessel to one, so that vessels of different sip states never stack with each other.

#### Scenario: A filled vessel does not stack
- **WHEN** a player holds two filled vessels of the same preset
- **THEN** the two vessels occupy separate slots

#### Scenario: An empty vessel does not stack
- **WHEN** a player holds two empty vessels of the same preset
- **THEN** the two vessels occupy separate slots

### Requirement: The empty vessel is a glass bottle
The system SHALL build an empty vessel as a `Material.GLASS_BOTTLE` whose payload names the vessel, holds no brew, and records no sips left, and SHALL show the capacity of the preset and one empty pip per slot in its lore, so that an empty vessel never grants the nausea of a burnt brew.

#### Scenario: An empty vessel is a glass bottle
- **WHEN** the empty vessel of a preset is inspected
- **THEN** it is a glass bottle whose payload names the vessel and records no sips left

#### Scenario: An empty vessel shows its capacity
- **WHEN** the empty vessel of a preset is inspected
- **THEN** its lore shows the capacity of the preset and one empty pip per slot

#### Scenario: An empty vessel grants no nausea
- **WHEN** a player holds an empty vessel
- **THEN** the vessel grants no potion effect of any kind

### Requirement: A filled vessel is a fresh potion
The system SHALL build a filled vessel as a brand-new `Material.POTION` that carries the effects of the recipe of its brew and nothing else, so that a rebuilt vessel never carries an effect of the brew it replaces.

#### Scenario: A filled vessel carries only its own effects
- **WHEN** a vessel is filled with a brew
- **THEN** its potion metadata carries the effects of that recipe and no effect of another recipe

#### Scenario: A rebuilt vessel carries no old effect
- **WHEN** a vessel that held another brew is emptied and filled again
- **THEN** the new item carries only the effects of the new brew

### Requirement: A bottle is poured into a vessel
The system SHALL pour a brewed bottle into a custom vessel when the player holds the vessel in one hand and the brewed bottle in the other hand, adding the number of sips the vessel takes from one bottle to the vessel without exceeding its sip limit, and the bottle SHALL be replaced by an empty glass bottle.

#### Scenario: A bottle is poured into an empty vessel
- **WHEN** a player right-clicks with an empty carafe in the main hand and a brewed bottle in the off hand
- **THEN** the carafe holds one sip of that brew and the off hand holds an empty glass bottle

#### Scenario: The vessel may be in the off hand
- **WHEN** a player right-clicks with a brewed bottle in the main hand and an empty carafe in the off hand
- **THEN** the carafe holds one sip of that brew and the main hand holds an empty glass bottle

#### Scenario: A vessel is filled to its limit
- **WHEN** a player pours a second bottle into the carafe that already holds two sips
- **THEN** the carafe holds three sips and the second bottle is still poured

#### Scenario: A pour that would overflow the vessel is refused
- **WHEN** a player pours a bottle into a vessel that cannot take the whole contribution
- **THEN** the vessel keeps its sips, the bottle stays in its hand, and the refusal is shown in the Action Bar

### Requirement: Two recipes never share a vessel
The system SHALL refuse a pour when the brewed bottle and the vessel hold a different recipe, so that the contents of a vessel always belong to a single brew, and SHALL blend the quality of the bottle into the vessel when the recipe matches.

#### Scenario: A different recipe is refused
- **WHEN** a player pours a bottle of another recipe into a filled vessel
- **THEN** the vessel keeps its sips, the bottle stays in its hand, and the refusal is shown in the Action Bar

#### Scenario: A different quality is blended
- **WHEN** a player pours a bottle of another quality into a vessel that holds the same recipe
- **THEN** the vessel holds that pour and its quality becomes the weak tier

### Requirement: The score of a vessel is the weighted average of its bottles
The system SHALL blend the score of a vessel that receives another bottle of the same recipe as the weighted average of the score of the vessel and the score of the bottle, weighted by their sips and cut down to the next lower whole number, and SHALL recompute the potency bonus of the vessel from that blended score and the high precision threshold.

#### Scenario: The blended score is cut down
- **WHEN** a vessel of score 98 receives a bottle of score 99
- **THEN** the score of the vessel becomes 98

#### Scenario: Equal scores stay equal
- **WHEN** a vessel of score 99 receives a bottle of score 99
- **THEN** the score of the vessel stays 99

#### Scenario: The potency bonus follows the blended score
- **WHEN** the blended score of a vessel falls below the high precision threshold
- **THEN** the vessel carries no potency bonus

### Requirement: The duration of a vessel is the weighted average of its bottles
The system SHALL blend the duration of every effect of a vessel that receives another bottle of the same recipe as the weighted average of the duration in the vessel and the duration of the bottle, weighted by their sips and cut down to the next lower whole number.

#### Scenario: The blended duration is cut down
- **WHEN** a vessel whose effect lasts 1500 ticks receives a bottle whose effect lasts 1080 ticks
- **THEN** the effect of the vessel lasts 1290 ticks

#### Scenario: A diluted vessel keeps the blended duration
- **WHEN** a player pours a weak bottle into a vessel that holds an artisan brew of the same recipe
- **THEN** the duration of the vessel is the blended duration and never the duration of the artisan brew alone

### Requirement: A different quality dilutes the vessel
The system SHALL keep the quality of a vessel when the bottle poured into it has the same quality, SHALL lower the vessel to the weak tier when the two qualities differ, and SHALL keep the artisan tier of two artisan brews while their potency bonus follows the blended score.

#### Scenario: An artisan brew mixed with a weak brew becomes weak
- **WHEN** a player pours a weak bottle into a vessel that holds an artisan brew of the same recipe
- **THEN** the vessel holds the weak tier and carries no potency bonus

#### Scenario: Two artisan brews stay artisan
- **WHEN** a player pours an artisan bottle into a vessel that holds an artisan brew of the same recipe
- **THEN** the vessel keeps the artisan tier and its potency bonus follows the blended score

### Requirement: A vessel is decanted into a bottle
The system SHALL decant sips from a filled custom vessel into a plain glass bottle when the player holds the filled vessel in one hand and an empty glass bottle in the other hand, moving up to the number of sips the vessel takes from one bottle into that bottle, and the vessel SHALL keep the sips that were not moved.

#### Scenario: A vessel is decanted
- **WHEN** a player right-clicks with a carafe of three sips in the main hand and an empty glass bottle in the off hand
- **THEN** the glass bottle holds one sip of that brew and the carafe keeps two sips

#### Scenario: The vessel may be in the off hand
- **WHEN** a player right-clicks with an empty glass bottle in the main hand and a carafe of three sips in the off hand
- **THEN** the glass bottle holds one sip of that brew and the carafe keeps two sips

#### Scenario: The last sips are decanted
- **WHEN** a player decants a vessel that holds fewer sips than the vessel takes from one bottle
- **THEN** the glass bottle holds exactly the sips that were left and the vessel is empty afterwards

#### Scenario: An empty vessel is not decanted
- **WHEN** a player uses a vessel without sips and an empty glass bottle together
- **THEN** the glass bottle stays empty and the vessel is unchanged

#### Scenario: A stack of bottles loses exactly one bottle
- **WHEN** a player decants into a stack of glass bottles
- **THEN** the stack keeps its size minus one bottle and the decanted bottle is the one that was added

### Requirement: Only a plain bottle takes a decant
The system SHALL decant only into a `Material.GLASS_BOTTLE` that is not a custom vessel, so that a vessel is never used as the bottle of another vessel.

#### Scenario: A vessel never takes a decant
- **WHEN** a player uses two custom vessels together
- **THEN** neither vessel changes and no sips move

### Requirement: A partly drunk bottle is refused
The system SHALL refuse a pour or a decant when the bottle that takes part in it holds fewer sips than its total, so that a bottle that was already divided is never poured as a whole.

#### Scenario: A partly drunk bottle is refused
- **WHEN** a player offers a bottle that holds fewer sips than its total
- **THEN** neither item changes and the refusal is shown in the Action Bar

### Requirement: A refused transfer cancels the click
The system SHALL cancel the interaction of every refused transfer, so that a bottle that was refused is never drunk by the same click.

#### Scenario: A refused pour cancels the click
- **WHEN** a pour is refused because the vessel is full
- **THEN** the interaction is cancelled and the held bottle is not drunk

#### Scenario: A refused decant cancels the click
- **WHEN** a transfer is refused because the bottle is partly drunk
- **THEN** the interaction is cancelled and the held bottle is not drunk

### Requirement: One click moves liquid once
The system SHALL move liquid only on the interaction of the main hand, so that the click that the server also reports for the off hand never pours or decants a second time.

#### Scenario: The off hand never moves liquid
- **WHEN** the server reports the click of a vessel and a bottle for the off hand
- **THEN** no sips move and both items keep their state

### Requirement: Two empty containers do nothing
The system SHALL do nothing and say nothing when both hands hold empty containers, so that an empty vessel and an empty glass bottle never make a word or a sound.

#### Scenario: An empty vessel and an empty bottle stay silent
- **WHEN** a player right-clicks with an empty vessel and an empty glass bottle
- **THEN** neither item changes and no refusal is shown

### Requirement: A vessel holds clean water
The system SHALL let a custom vessel hold clean water up to the sip limit of its preset, marked by the extension entry `is_water`, so that a vessel can carry water from a source to a cauldron.

#### Scenario: A vessel takes a pip of water
- **WHEN** a player right-clicks a water source or a waterlogged block with an empty vessel
- **THEN** the vessel holds one pip of clean water and the click is answered

#### Scenario: A vessel takes a pip from an idle cauldron
- **WHEN** a player right-clicks a water cauldron that carries no session with an empty vessel
- **THEN** the vessel holds one pip of clean water and the cauldron loses one water level

### Requirement: A water vessel is a potion of water
The system SHALL build a vessel that holds clean water as a brand-new `Material.POTION` of the vanilla water type that carries no effect, is named after the vessel and the clean water it holds, and shows one pip per slot, so that it never grants a brew effect.

#### Scenario: A water vessel carries no effect
- **WHEN** a vessel that holds clean water is inspected
- **THEN** it is a potion of the vanilla water type with no custom effect and a maximum stack size of one

#### Scenario: A water vessel shows its pips
- **WHEN** a vessel that holds two pips of clean water is inspected
- **THEN** its lore shows two filled pips and one empty pip

### Requirement: A water vessel gives its water back
The system SHALL pour one pip of clean water from a vessel into an empty cauldron or into an idle water cauldron below level three when the player right-clicks that cauldron with the vessel, and SHALL leave the empty vessel behind when the last pip leaves the vessel.

#### Scenario: A water vessel refills a cauldron
- **WHEN** a player right-clicks an empty cauldron with a vessel that holds clean water
- **THEN** the cauldron holds one water level and the vessel holds one pip less

#### Scenario: The last pip leaves the empty vessel
- **WHEN** a player right-clicks a cauldron with a vessel that holds one pip of clean water
- **THEN** the cauldron holds one water level and the empty vessel is left in the hand

### Requirement: Drinking water puts the fire out
The system SHALL replace a consumed vessel of clean water with the same vessel carrying one pip less, SHALL grant no effect at all, and SHALL extinguish a burning player, and SHALL leave the empty vessel behind when the last pip is drunk.

#### Scenario: A sip of water is drunk
- **WHEN** a player drinks a vessel that holds clean water
- **THEN** the vessel holds one pip less and the player has no new effect

#### Scenario: The fire goes out
- **WHEN** a burning player drinks a vessel that holds clean water
- **THEN** the player is no longer on fire

#### Scenario: The last pip leaves the empty vessel
- **WHEN** a player drinks the last pip of clean water
- **THEN** the empty vessel is left in the hand

### Requirement: Clean water is decanted into a plain bottle
The system SHALL decant a vessel of clean water into a plain glass bottle as a vanilla water bottle and SHALL keep the pips that were not moved in the vessel.

#### Scenario: Water is decanted
- **WHEN** a player right-clicks a plain glass bottle with a vessel that holds clean water
- **THEN** the bottle is a vanilla water bottle and the vessel holds one pip less

### Requirement: Water and brew never share a vessel
The system SHALL refuse a pour of a brewed bottle into a vessel that holds clean water, and SHALL refuse to scoop water into a vessel that holds a brew, so that a vessel never mixes clean water with a brew.

#### Scenario: A brew is refused at a water vessel
- **WHEN** a player pours a brewed bottle into a vessel that holds clean water
- **THEN** both items keep their contents and the refusal is shown in the Action Bar

#### Scenario: Water is refused at a brew vessel
- **WHEN** a player scoops water with a vessel that holds a brew
- **THEN** the vessel keeps its brew and the refusal is shown in the Action Bar

### Requirement: A vessel is refused at the brewing station
The system SHALL refuse a vessel at a brewing station and SHALL tell the player in the Action Bar to bottle the brew first before pouring it into a vessel.

#### Scenario: A vessel at a cauldron is refused
- **WHEN** a player right-clicks a brewing station with a vessel
- **THEN** the station refuses the vessel and the Action Bar tells the player to bottle the brew first

### Requirement: The brewing station ratio is unchanged
The system SHALL keep the ratio of the brewing station at one bottle per cauldron water level, so that a vessel never changes how many bottles a cauldron yields.

#### Scenario: A full cauldron still yields three bottles
- **WHEN** a player harvests a brewing session on a cauldron at water level three three times in a row
- **THEN** the system produces three bottles and the cauldron ends as `Material.CAULDRON`

### Requirement: Liquid never moves through a crafting grid
The system SHALL NOT move liquid between a bottle and a vessel through a crafting grid, so that every transfer of sips happens through the hand interaction of the player.

#### Scenario: A crafting grid transfers no sips
- **WHEN** a player places a filled vessel and a bottle in a crafting grid
- **THEN** no crafted result carries sips from the vessel
