# Spec Delta

## Purpose

Establishing the configurable vessels that carry a brew: the presets in `vessels.yml`, their crafting recipes, the hand-driven pour and decant transfers between a bottle and a vessel, and the rules that keep two brews apart.

## ADDED Requirements

### Requirement: Vessel presets are configurable
The system SHALL load vessel presets from `vessels.yml`, where each preset declares its id, the maximum number of sips it holds, the number of sips one poured bottle contributes, the materials that craft it, and the optional visual fields `item_model` and `custom_model_data`.

#### Scenario: A valid preset loads
- **WHEN** `vessels.yml` declares a preset with a positive sip limit and a positive sips per bottle within that limit
- **THEN** the system loads that preset with its sip limit, its sips per bottle, and its crafting materials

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
The system SHALL ship a `carafe` preset that holds at most four sips and takes two sips from one poured bottle, and a `travelers_flask` preset that holds at most six sips and takes two sips from one poured bottle, so that both a small and a large vessel are available out of the box.

#### Scenario: The carafe is shipped
- **WHEN** the shipped `vessels.yml` presets are inspected
- **THEN** the `carafe` preset holds at most four sips and takes two sips from one poured bottle

#### Scenario: The traveler's flask is shipped
- **WHEN** the shipped `vessels.yml` presets are inspected
- **THEN** the `travelers_flask` preset holds at most six sips and takes two sips from one poured bottle

### Requirement: A vessel is crafted from its materials
The system SHALL register one crafting recipe per loaded vessel preset, so that a player crafts an empty vessel from the materials the preset declares, and SHALL remove those recipes again when the plugin is disabled. A recipe for a preset that is no longer loaded SHALL be removed when the configuration is reloaded.

#### Scenario: A vessel is crafted
- **WHEN** a player crafts the materials of a loaded vessel preset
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

### Requirement: Vessels never stack
The system SHALL set the maximum stack size of every filled and every empty custom vessel to one, so that vessels of different sip states never stack with each other.

#### Scenario: A filled vessel does not stack
- **WHEN** a player holds two filled vessels of the same preset
- **THEN** the two vessels occupy separate slots

#### Scenario: An empty vessel does not stack
- **WHEN** a player holds two empty vessels of the same preset
- **THEN** the two vessels occupy separate slots

### Requirement: A bottle is poured into a vessel
The system SHALL pour a brewed bottle into a custom vessel when the player holds the vessel in the main hand and the brewed bottle in the off hand, adding the number of sips the vessel takes from one bottle to the vessel without exceeding its sip limit, and the bottle in the off hand SHALL be replaced by an empty glass bottle.

#### Scenario: A bottle is poured into an empty vessel
- **WHEN** a player right-clicks with an empty carafe in the main hand and a brewed bottle in the off hand
- **THEN** the carafe holds two sips of that brew and the off hand holds an empty glass bottle

#### Scenario: A vessel is filled to its limit
- **WHEN** a player pours a second bottle into the carafe that already holds two sips
- **THEN** the carafe holds four sips and the second bottle is still poured

#### Scenario: A pour that would overflow the vessel is refused
- **WHEN** a player pours a bottle into a vessel that cannot take the whole contribution
- **THEN** the vessel keeps its sips, the bottle stays in the off hand, and the refusal is shown in the Action Bar

### Requirement: Two brews never share a vessel
The system SHALL refuse a pour when the brewed bottle and the vessel hold a different recipe or a different quality, so that the contents of a vessel always belong to a single brew.

#### Scenario: A different recipe is refused
- **WHEN** a player pours a bottle of another recipe into a filled vessel
- **THEN** the vessel keeps its sips, the bottle stays in the off hand, and the refusal is shown in the Action Bar

#### Scenario: A different quality is refused
- **WHEN** a player pours a bottle of another quality into a filled vessel
- **THEN** the vessel keeps its sips, the bottle stays in the off hand, and the refusal is shown in the Action Bar

### Requirement: A vessel is decanted into a bottle
The system SHALL decant sips from a filled custom vessel into a plain glass bottle when the player holds the filled vessel in the main hand and an empty glass bottle in the off hand, moving up to the number of sips the vessel takes from one bottle into that bottle, and the vessel SHALL keep the sips that were not moved.

#### Scenario: A vessel is decanted
- **WHEN** a player right-clicks with a carafe of four sips in the main hand and an empty glass bottle in the off hand
- **THEN** the glass bottle holds two sips of that brew and the carafe keeps two sips

#### Scenario: The last sips are decanted
- **WHEN** a player decants a vessel that holds fewer sips than the vessel takes from one bottle
- **THEN** the glass bottle holds exactly the sips that were left and the vessel is empty afterwards

#### Scenario: An empty vessel is not decanted
- **WHEN** a player uses a vessel without sips and an empty glass bottle together
- **THEN** the glass bottle stays empty and the vessel is unchanged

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
