# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
