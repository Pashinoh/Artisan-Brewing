# Spec Delta

## Purpose

Establishing the configuration data form and item data used by the brewing machine: the recipe file schema and validation rules, how faulty files are handled when loaded, and the versioned payload format on beverage items so brew results remain readable and extensible in future updates.

## MODIFIED Requirements

### Requirement: Versioned payload on the beverage item
The system SHALL store payload data on beverage items as a single versioned value containing the schema version, recipe ID, quality tier, score, brewer UUID and name, brew time, heat source, and extension object. The extension object SHALL record the bottle's 1-based batch index as `batch_index` and a high-precision brew's duration multiplier as `potency_bonus`, and SHALL be an empty object when neither applies. Payload reading SHALL reject payloads whose version number is unknown.

#### Scenario: The payload is written on harvest
- **WHEN** a player harvests a successful brewing session
- **THEN** the resulting item contains a versioned payload that records recipe ID, tier, score, brewer, brew time, and heat source

#### Scenario: A payload with an unknown version is rejected
- **WHEN** a beverage item has a payload with a schema version number newer than supported
- **THEN** the system rejects processing that payload and records an error message

#### Scenario: The extension object is empty by default
- **WHEN** a payload is created without a batch index and without a potency bonus
- **THEN** the extension object on the payload contains an empty object ready to hold new properties in future updates

#### Scenario: The batch index is stored in the extension object
- **WHEN** a bottle is harvested from a batch
- **THEN** the extension object on the payload records `batch_index` with the 1-based index of that bottle

#### Scenario: The potency bonus is stored in the extension object
- **WHEN** an `ARTISAN` bottle is created with a score at or above the high precision threshold
- **THEN** the extension object on the payload records `potency_bonus` with the applied duration multiplier

## ADDED Requirements

### Requirement: Shipped preset effect coverage
The system SHALL ship recipe presets that each declare at least two distinct potion effects, so that the difference between the `WEAK` tier, which carries only the first effect, and the `ARTISAN` tier, which carries all of them, is observable in game.

#### Scenario: A shipped preset declares several effects
- **WHEN** the shipped `recipes.yml` presets are inspected
- **THEN** every preset declares at least two potion effects of distinct types
