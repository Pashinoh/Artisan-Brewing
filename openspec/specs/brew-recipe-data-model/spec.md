# brew-recipe-data-model Specification

## Purpose
Establishing the configuration data form and item data used by the brewing machine: the recipe file schema and validation rules, how faulty files are handled when loaded, and the versioned payload format on beverage items so brew results remain readable and extensible in future updates.

## Requirements

### Requirement: Recipe file schema
The system SHALL load recipes from `recipes.yml` where each recipe contains a unique ID, display name, sequential list of ingredients as Minecraft materials, ideal time in seconds, ripening window width in seconds, liquid color RGB, lore, list of potion effects, and optional visual fields `item_model` and `custom_model_data`.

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
The system SHALL reject recipes whose IDs are duplicates, whose ingredients are not known Minecraft materials, whose ingredient count is outside the range two to three, whose ideal time is not positive, whose ripening window is negative, or whose ingredient list is a prefix of another recipe's ingredient list. Rejected recipes SHALL not be loaded.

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

### Requirement: Loading a faulty recipe does not stop the server
The system SHALL load all valid recipes when `recipes.yml` contains invalid recipes, SHALL record each error with the name of the faulty preset, and SHALL still allow the configuration reload command. The server SHALL not stop due to invalid recipe files.

#### Scenario: The server keeps running with a faulty recipe
- **WHEN** `recipes.yml` loads one invalid recipe and several valid recipes
- **THEN** the server continues running, valid recipes can be brewed, and errors are logged to console

#### Scenario: Reloading the configuration takes effect
- **WHEN** an administrator runs the configuration reload command after fixing `recipes.yml`
- **THEN** the system reloads recipes without requiring a server restart

### Requirement: Versioned payload on the beverage item
The system SHALL store payload data on beverage items as a single versioned value containing the schema version number, recipe ID, quality tier, score, brewer UUID and name, brew time, heat source, and extension object which by default contains an empty object. Payload reading SHALL reject payloads whose version number is unknown.

#### Scenario: The payload is written on harvest
- **WHEN** a player harvests a successful brewing session
- **THEN** the resulting item contains a versioned payload that records recipe ID, tier, score, brewer, brew time, and heat source

#### Scenario: A payload with an unknown version is rejected
- **WHEN** a beverage item has a payload with a schema version number newer than supported
- **THEN** the system rejects processing that payload and records an error message

#### Scenario: The extension object is empty by default
- **WHEN** a payload is created in Phase 1
- **THEN** the extension object on the payload contains an empty object ready to hold new properties in future updates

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
