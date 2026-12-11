# brew-public-api Specification

## Purpose
Establishing the read-only public surface other plugins build on: the view of a brew that the API exposes and the event that reports a sip.

## Requirements

### Requirement: The public API exposes a read-only view of a brew
The system SHALL expose a read-only view of a brew in the package `com.server.brewing.api`, reporting the recipe id, the quality tier, the score, the heat source, the brewer UUID, the brewer name, the remaining sips, the total sips, and the potency bonus of that brew, and the view SHALL offer no way to change the brew it describes.

#### Scenario: The view reports the brew
- **WHEN** another plugin asks the API for the view of a brewed bottle
- **THEN** the view reports the recipe id, the quality tier, the score, the heat source, the brewer UUID, the brewer name, the remaining sips, the total sips, and the potency bonus of that brew

#### Scenario: The view of a bottle without a payload
- **WHEN** another plugin asks the API for the view of an item that carries no brewing payload
- **THEN** the API reports no brew for that item

#### Scenario: The view cannot change the brew
- **WHEN** another plugin holds the view of a brew
- **THEN** the view offers no operation that changes the brew, its item, or its payload

### Requirement: A consumed sip publishes an event
The system SHALL publish a sip event in the package `com.server.brewing.api` whenever a player consumes a sip, and the event SHALL carry the read-only view of the brew and the player who drank it.

#### Scenario: A sip publishes the event
- **WHEN** a player consumes a sip of a brewed drink
- **THEN** the API publishes a sip event that carries the view of that brew and the drinking player

#### Scenario: The last sip publishes the event
- **WHEN** a player consumes the last sip of a vessel
- **THEN** the API publishes a sip event that carries the view of that brew and the drinking player

#### Scenario: An item without a payload publishes nothing
- **WHEN** a player consumes an item that carries no brewing payload
- **THEN** the API publishes no sip event
