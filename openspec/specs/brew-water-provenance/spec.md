# brew-water-provenance Specification

## Purpose

Establishing where the water of a brew comes from: which cauldrons hold rain water, how that
provenance is remembered without a second file, and how a vessel carries it from the cauldron to
the brew and back.

## Requirements

### Requirement: Rainwater cauldrons are tracked in memory
The system SHALL keep the cauldrons that hold rain water in an in-memory set of packed block positions per world inside `ActiveCauldronRegistry`, SHALL NOT write the water origin to a separate file, and SHALL look the origin up in constant time without scanning the world.

#### Scenario: A rainwater cauldron is tracked without a new file
- **WHEN** a cauldron is marked as holding rain water
- **THEN** the system records its packed position in the in-memory set and writes no new file into the data folder

#### Scenario: The lookup stays constant time
- **WHEN** the system asks whether a cauldron holds rain water
- **THEN** the answer comes from one set lookup and no block scan

### Requirement: Only a storm fills a cauldron with rainwater
The system SHALL mark a cauldron as holding rain water only on a `CauldronLevelChangeEvent` with the reason `NATURAL_FILL`, only while the world has an active storm, and only when the cauldron is exposed to the sky, meaning the highest block of its column is at or below the height of the cauldron itself.

#### Scenario: A storm fills an exposed cauldron
- **WHEN** a cauldron is filled naturally while the world has an active storm and no block stands above it
- **THEN** the system marks the cauldron as holding rain water

#### Scenario: Pointed dripstone never fills a cauldron with rainwater
- **WHEN** a cauldron is filled naturally by a dripstone under a storm while a block stands above it
- **THEN** the system does not mark the cauldron as holding rain water

#### Scenario: Water without a storm is not rainwater
- **WHEN** a cauldron is filled naturally while the world has no storm
- **THEN** the system does not mark the cauldron as holding rain water

#### Scenario: A bucket never fills a cauldron with rainwater
- **WHEN** a bucket fills a cauldron
- **THEN** the system does not mark the cauldron as holding rain water

### Requirement: The rainwater mark ends
The system SHALL clear the rain water mark of a cauldron when the cauldron empties, when it is broken, or when it receives water that is not rain water.

#### Scenario: An emptied cauldron is no longer rainwater
- **WHEN** a cauldron that held rain water is emptied
- **THEN** the system clears its rain water mark

#### Scenario: A broken cauldron is no longer rainwater
- **WHEN** a cauldron that held rain water is broken
- **THEN** the system clears its rain water mark

#### Scenario: A cauldron filled with plain water is no longer rainwater
- **WHEN** a cauldron that held rain water receives water from a bucket or from a vessel of plain water
- **THEN** the system clears its rain water mark

### Requirement: A vessel carries the origin of its water
The system SHALL record `water_origin` with the value `rainwater` in the extension object of the payload of a vessel that scoops its water from a cauldron that holds rain water, and SHALL leave that entry out for plain water.

#### Scenario: Scooping from a rainwater cauldron
- **WHEN** a player scoops a pip from a cauldron that holds rain water into a vessel
- **THEN** the payload of the vessel records `water_origin` with the value `rainwater`

#### Scenario: Scooping from a plain cauldron
- **WHEN** a player scoops a pip from a cauldron that holds plain water into a vessel
- **THEN** the payload of the vessel records no `water_origin`

### Requirement: The origin survives a transfer and dies in a mix
The system SHALL keep the `water_origin` entry when rain water is poured into a vessel that already holds rain water or is decanted into a glass bottle, SHALL remove that entry when plain water is poured into a vessel that holds rain water, and SHALL mark an empty cauldron as holding rain water when a vessel of rain water is poured into it.

#### Scenario: Rain water poured into rain water
- **WHEN** a vessel of rain water is poured into a vessel that holds rain water
- **THEN** the vessel keeps the `water_origin` entry

#### Scenario: Plain water poured into rain water
- **WHEN** a vessel of plain water is poured into a vessel that holds rain water
- **THEN** the vessel carries no `water_origin` any more

#### Scenario: Decanting keeps the origin
- **WHEN** rain water is decanted from a vessel into a glass bottle
- **THEN** the bottle keeps the `water_origin` entry

#### Scenario: Rain water returns to a cauldron
- **WHEN** a vessel of rain water is poured into an empty cauldron
- **THEN** the system marks that cauldron as holding rain water
