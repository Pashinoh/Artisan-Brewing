# brew-recipe-data-model Specification

## Purpose
Establishing the configuration data form and item data used by the brewing machine: the recipe file schema and validation rules, how faulty files are handled when loaded, and the versioned payload format on beverage items so brew results remain readable and extensible in future updates.

## Requirements

### Requirement: Recipe file schema
The system SHALL load recipes from `recipes.yml` where each recipe contains a unique ID, display name, sequential list of ingredient keys, ideal time in seconds, ripening window width in seconds, liquid color RGB, lore, list of potion effects, and optional visual fields `item_model` and `custom_model_data`. An ingredient key SHALL be a Minecraft material and MAY name a preparation kind after a colon, as in `WHEAT:crushed`.

#### Scenario: A complete recipe loads
- **WHEN** `recipes.yml` loads one recipe with all required fields filled and optional visual fields empty
- **THEN** the system loads that recipe with ideal time, ripening window, color, lore, and effects as specified and with no visual model ID

#### Scenario: Optional visual fields are used when filled
- **WHEN** a recipe fills `item_model` or `custom_model_data`
- **THEN** the system loads those values and the resulting item uses them as additions

#### Scenario: Empty visual fields mean vanilla appearance
- **WHEN** `item_model` is empty and `custom_model_data` is zero
- **THEN** the resulting item uses pure vanilla appearance

### Requirement: Recipe validation rules
The system SHALL reject recipes whose IDs are duplicates, whose ingredient keys are not known, whose ingredient count is outside the range two to three, whose ideal time is not positive, whose ripening window is negative, or whose ingredient key list is a prefix of another recipe's ingredient key list. Rejected recipes SHALL not be loaded.

#### Scenario: A duplicate id is rejected
- **WHEN** two recipes in `recipes.yml` use the same ID
- **THEN** the system rejects that preset and records an error mentioning the conflicting ID

#### Scenario: An unknown material is rejected
- **WHEN** a recipe lists an ingredient that is not a known Minecraft material
- **THEN** the system rejects that recipe and records an error mentioning the ingredient field name

#### Scenario: An ingredient count outside the range is rejected
- **WHEN** a recipe has one ingredient or more than three ingredients
- **THEN** the system rejects that recipe and records an error mentioning the ingredient count found

#### Scenario: An invalid duration is rejected
- **WHEN** a recipe has ideal time zero or negative or negative ripening window
- **THEN** the system rejects that recipe and records an error mentioning the problematic duration value

### Requirement: The global ingredient pool
The system SHALL derive the global ingredient pool from the recipes that were actually loaded, so that a material of a rejected preset is not part of the pool. The pool SHALL contain every ingredient key of every accepted recipe and nothing else.

#### Scenario: The pool holds the ingredients of the loaded recipes
- **WHEN** several recipes load successfully
- **THEN** the global ingredient pool contains every ingredient key of those recipes

#### Scenario: A rejected preset contributes nothing
- **WHEN** a preset is rejected because its ingredient key list is a prefix of another preset's list
- **THEN** the keys of that rejected preset are not part of the global ingredient pool

#### Scenario: A foreign material is outside the pool
- **WHEN** a material is used in no loaded recipe
- **THEN** the global ingredient pool does not contain it and the system treats it as foreign to the brewing machine

### Requirement: Recipe color is compiled once
The system SHALL compile the particle dust of a recipe color when the recipe is loaded, so that the visual task never builds a color or dust option per tick.

#### Scenario: The dust is available on the loaded recipe
- **WHEN** a recipe with a color is loaded
- **THEN** the recipe exposes the compiled dust of that color

### Requirement: Loading a faulty recipe does not stop the server
The system SHALL load all valid recipes when `recipes.yml` contains invalid recipes, SHALL record each error with the name of the faulty preset, and SHALL still allow the configuration reload command. The server SHALL not stop due to invalid recipe files.

#### Scenario: The server keeps running with a faulty recipe
- **WHEN** `recipes.yml` loads one invalid recipe and several valid recipes
- **THEN** the server continues running, valid recipes can be brewed, and errors are logged to console

#### Scenario: Reloading the configuration takes effect
- **WHEN** an administrator runs the configuration reload command after fixing `recipes.yml`
- **THEN** the system reloads recipes without requiring a server restart

### Requirement: Missing configuration keys fall back to the built-in defaults
The system SHALL read every setting of `config.yml` with its built-in default, so a file that misses a key keeps the default value. The system SHALL fill every message key that the server file of `messages.yml` misses with the message packaged with the plugin, so a file written for an older release keeps working. The number of filled keys SHALL be reported to the console.

#### Scenario: A configuration file misses a setting
- **WHEN** `config.yml` does not define a setting
- **THEN** the system uses the built-in default of that setting

#### Scenario: A message file misses a key
- **WHEN** the server file of `messages.yml` does not define a key that the packaged messages define
- **THEN** the system uses the packaged message for that key and reports the number of filled keys to the console

### Requirement: Versioned payload on the beverage item
The system SHALL store payload data on beverage items as a single versioned value containing the schema version, recipe ID, quality tier, score, brewer UUID and name, brew time, heat source, and extension object. The extension object SHALL record the batch index as `batch_index`, the potency bonus as `potency_bonus`, and the portion state of the drink, and SHALL be empty when none of them applies. Payload reading SHALL reject payloads whose version number is unknown.

#### Scenario: The payload is written on harvest
- **WHEN** a player harvests a successful brewing session
- **THEN** the resulting item contains a versioned payload that records recipe ID, tier, score, brewer, brew time, and heat source

#### Scenario: A payload with an unknown version is rejected
- **WHEN** a beverage item has a payload with a schema version number newer than supported
- **THEN** the system rejects processing that payload and records an error message

#### Scenario: The extension object is empty by default
- **WHEN** a payload is created without a batch index, without a potency bonus, and without a portion state
- **THEN** the extension object on the payload contains an empty object ready to hold new properties in future updates

#### Scenario: The batch index is stored in the extension object
- **WHEN** a bottle is harvested from a batch
- **THEN** the extension object on the payload records `batch_index` with the 1-based index of that bottle

#### Scenario: The potency bonus is stored in the extension object
- **WHEN** an `ARTISAN` bottle is created with a score at or above the high precision threshold
- **THEN** the extension object on the payload records `potency_bonus` with the high precision duration multiplier

#### Scenario: The schema version stays at one
- **WHEN** a payload is written for a brewed drink
- **THEN** the payload records the schema version number `1`

### Requirement: A corrupt payload does not break the item
The system SHALL treat payloads that cannot be read as having no payload and SHALL still handle those items without fatal failure.

#### Scenario: An invalid payload is read
- **WHEN** a beverage item contains a payload whose contents are not valid data
- **THEN** the system treats that item as having no brewing metadata and continues to process normal interactions with that item

### Requirement: Payload storage key
The system SHALL store payloads on a single persistent data storage key that is fixed and resides in the plugin's special namespace, so the payload does not mix with data from other plugins.

#### Scenario: The payload key does not collide
- **WHEN** a beverage item is checked
- **THEN** the brewing payload is found on that plugin's key and not on any other plugin's key

### Requirement: Shipped preset effect coverage
The system SHALL ship recipe presets that each declare at least two distinct potion effects, so that the difference between the `WEAK` tier, which carries only the first effect, and the `ARTISAN` tier, which carries all of them, is observable in game.

#### Scenario: A shipped preset declares several effects
- **WHEN** the shipped `recipes.yml` presets are inspected
- **THEN** every preset declares at least two potion effects of distinct types

### Requirement: Shipped preset coverage
The system SHALL ship five to six recipe presets, SHALL spread their ideal steeping times over a range of at least forty-five seconds, and SHALL include both two-ingredient and three-ingredient sequences. The set SHALL cover the fast, the middle, and the slow heat of the three supported heat sources, so every heat source has a preset with a comfortable window.

#### Scenario: The shipped presets cover the heat ladder
- **WHEN** the shipped `recipes.yml` presets are inspected
- **THEN** the set holds five or six presets with ideal times spread over at least forty-five seconds, and it contains both two-ingredient and three-ingredient sequences

### Requirement: The extension object carries the portion state of a drink
The system SHALL record the portion state of a drink in the extension object of its payload, using the entry `vessel_id` for the vessel that holds the drink, the entry `sips_left` for the sips still present, the entry `sips_total` for the sips the drink was divided into, and the entry `base_duration_ticks` for the undivided duration of the effects of the drink in ticks, and SHALL leave out an entry that does not apply to the drink.

#### Scenario: The sips of a drink are stored
- **WHEN** a drink is divided into sips
- **THEN** the extension object on the payload records `sips_left` with the sips still present and `sips_total` with the sips the drink was divided into

#### Scenario: The vessel of a drink is stored
- **WHEN** a drink is held in a vessel
- **THEN** the extension object on the payload records `vessel_id` with the id of that vessel

#### Scenario: The base duration of a drink is stored
- **WHEN** a drink is divided into sips
- **THEN** the extension object on the payload records `base_duration_ticks` with the undivided duration of the effects of that drink in ticks, as a map from effect type to duration when the effects of the drink differ in duration

#### Scenario: A drink without a portion state stores no portion entries
- **WHEN** a payload is written for a brewed drink that was never divided
- **THEN** the extension object on the payload records no `vessel_id`, no `sips_left`, no `sips_total`, and no `base_duration_ticks`

### Requirement: A payload without portion state reads as one sip
The system SHALL read a payload that carries no `sips_left` and no `sips_total` as a drink of one sip out of one in a standard glass bottle, so that a bottle written by an earlier release keeps working.

#### Scenario: A bottle of an earlier release reads as one sip
- **WHEN** a bottle carries a payload without `sips_left` and without `sips_total`
- **THEN** the system reads that drink as one sip out of one in a standard glass bottle

### Requirement: An unknown vessel falls back to the standard bottle
The system SHALL read a payload whose `vessel_id` names a vessel that is not loaded as a drink of one sip out of one in a standard glass bottle, and SHALL NOT fail on such a payload.

#### Scenario: A vessel that no longer exists falls back
- **WHEN** a bottle carries a payload whose `vessel_id` names a vessel that is not loaded
- **THEN** the system reads that drink as one sip out of one in a standard glass bottle and does not fail

#### Scenario: A removed vessel keeps the item usable
- **WHEN** a player uses a bottle whose vessel was removed from the configuration
- **THEN** the bottle is still handled as a drink and no error stops the server

### Requirement: The environment snapshot is stored in the extension object
The system SHALL store the sampled environment of a brew in the `env` entry of the extension object of the payload, with the names of its traits and the multipliers and bonuses they produced, and SHALL leave that entry out for a brew that was sampled without any trait.

#### Scenario: The snapshot is written on harvest
- **WHEN** a player harvests a bottle from a session that carries sampled traits
- **THEN** the extension object on the payload records the `env` entry with those traits and their modifiers

#### Scenario: A brew without traits has no snapshot
- **WHEN** a player harvests a bottle from a session that carries no trait
- **THEN** the extension object on the payload records no `env` entry

### Requirement: The water origin is stored in the extension object
The system SHALL store the origin of the water of a drink in the `water_origin` entry of the extension object of the payload, with the value `rainwater` for rain water, and SHALL leave that entry out for every other origin.

#### Scenario: The origin is written into the vessel
- **WHEN** a vessel is filled with rain water
- **THEN** the extension object on the payload records `water_origin` with the value `rainwater`

#### Scenario: Plain water carries no origin
- **WHEN** a vessel is filled with plain water
- **THEN** the extension object on the payload records no `water_origin` entry
