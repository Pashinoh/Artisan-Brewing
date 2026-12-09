# Spec Delta

## Purpose

Establishing how a brewed drink is portioned: how the effect time of a drink is divided among its sips, how the divided duration is stored on the item, how the remaining sips are shown in the lore, and what happens to the item when a player drinks one sip.

## ADDED Requirements

### Requirement: The effect time of a drink is divided among its sips
The system SHALL divide the effect time of a drink across the sips it holds, so that one sip carries the undivided duration divided by the number of sips. A share SHALL be at least 20 ticks whenever the undivided duration is at least 20 ticks, and at least one tick otherwise, and no sip SHALL carry more effect time than the undivided drink did.

#### Scenario: A drink divided into four sips
- **WHEN** a drink with 120 ticks of effect is divided into four sips
- **THEN** each sip carries 30 ticks of that effect

#### Scenario: A short effect keeps one second per sip
- **WHEN** a drink with 20 ticks of effect is divided into four sips
- **THEN** each sip carries 20 ticks of that effect instead of vanishing

#### Scenario: A single sip keeps the whole duration
- **WHEN** a drink holds exactly one sip
- **THEN** that sip carries the undivided duration of the effect

#### Scenario: A sip is never stronger than the drink
- **WHEN** a drink is divided into any number of sips
- **THEN** no sip carries more effect time than the undivided drink carried

### Requirement: The divided duration is stored on the drink item
The system SHALL store the per-sip duration of every effect on the potion metadata of the drink item, and SHALL create each effect with the visibility flags `ambient = false`, `particles = true`, and `icon = true` set explicitly.

#### Scenario: The item carries the divided duration
- **WHEN** a drink is divided into sips
- **THEN** its potion metadata carries the per-sip duration of every effect of that drink

#### Scenario: The effect stays visible
- **WHEN** the divided duration is stored on the item
- **THEN** the effect is created with `ambient = false`, `particles = true`, and `icon = true`

### Requirement: The lore shows pips instead of seconds
The system SHALL show the remaining sips of a drink that was divided into sips in its item lore as one pip per sip of that drink, with a filled pip for every sip still present and an empty pip for every sip already taken, SHALL leave the lore of a drink that was never divided unchanged, and SHALL NOT show a remaining effect time in seconds in that lore.

#### Scenario: The pips count the remaining sips
- **WHEN** a drink with four sips has two left
- **THEN** its lore shows two filled pips and two empty pips

#### Scenario: A drink that was never divided keeps its lore
- **WHEN** a drink was never divided into sips
- **THEN** its lore shows the same lines as the lore of the drink before the change

#### Scenario: The lore carries no second count
- **WHEN** the lore of a drink is rendered
- **THEN** no line of that lore shows a remaining duration in seconds

### Requirement: Drinking one sip returns the vessel
The system SHALL replace the consumed drink item when a player drinks one sip, so that the item becomes the same drink with one sip fewer and an updated pip lore, and the last sip of a custom vessel SHALL leave the empty custom vessel instead of a plain glass bottle.

#### Scenario: A sip in the main hand
- **WHEN** a player drinks a drink with more than one sip from the main hand
- **THEN** the item in that hand becomes the same drink with one sip fewer and updated pips

#### Scenario: A sip in the off hand
- **WHEN** a player drinks a drink with more than one sip from the off hand
- **THEN** the item in that hand becomes the same drink with one sip fewer and updated pips

#### Scenario: The last sip keeps the vessel
- **WHEN** a player drinks the last sip of a custom vessel
- **THEN** the item becomes the empty custom vessel and not a plain glass bottle

#### Scenario: A standard drink leaves a plain glass bottle
- **WHEN** a player drinks a standard drink that holds exactly one sip
- **THEN** the drink is consumed and a plain glass bottle is left behind

### Requirement: A vessel without a brew cannot be drunk
The system SHALL cancel the consumption of a vessel that holds no brew, whether it is empty or carries only a vessel id, so that such a vessel grants no effect and is never spent, SHALL play a dull tap, and SHALL tell the player in the Action Bar that the vessel is empty.

#### Scenario: An empty vessel is refused
- **WHEN** a player tries to drink an empty vessel
- **THEN** the consumption is cancelled, the vessel stays in the hand, and the Action Bar says that the vessel is empty

#### Scenario: The refusal is heard
- **WHEN** the consumption of an empty vessel is cancelled
- **THEN** a dull tap plays

#### Scenario: An empty vessel grants no effect
- **WHEN** a player drinks an empty vessel
- **THEN** no potion effect is applied to that player

