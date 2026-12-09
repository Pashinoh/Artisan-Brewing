# Spec Delta

## MODIFIED Requirements

### Requirement: Versioned payload on the beverage item
The system SHALL store payload data on beverage items as a single versioned value containing the schema version, recipe ID, quality tier, score, brewer UUID and name, brew time, heat source, and extension object. The extension object SHALL record the bottle's 1-based batch index as `batch_index`, a high-precision brew's duration multiplier as `potency_bonus`, and the portion state of the drink, and SHALL be an empty object when none of them applies. Payload reading SHALL reject payloads whose version number is unknown.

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
- **THEN** the extension object on the payload records `potency_bonus` with the applied duration multiplier

#### Scenario: The schema version stays at one
- **WHEN** a payload is written for a brewed drink
- **THEN** the payload records the schema version number `1`

## ADDED Requirements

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
