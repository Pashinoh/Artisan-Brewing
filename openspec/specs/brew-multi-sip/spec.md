# brew-multi-sip Specification

## Purpose
Establishing how a brewed drink is portioned: how the effect time of a drink is stored as an undivided dose, how a sip carries the full dose of the bottle it came from, how the remaining sips are shown in the lore, and what happens to the item when a player drinks one sip.

## Requirements

### Requirement: A sip carries the full undivided dose of its bottle
The system SHALL store the duration of the effects of a drink as `base_duration_ticks` in the payload, and each sip of that drink SHALL carry the full dose of that drink. A pour into an empty vessel and a decant never cut the power of a brew. A sip is one full dose, and its duration is the duration stored in its payload.

#### Scenario: A sip keeps the whole duration from a pour
- **WHEN** a brewed bottle is poured into an empty vessel
- **THEN** the added sips carry the full undivided duration of the bottle

#### Scenario: A pour into a filled vessel blends the dose
- **WHEN** a brewed bottle is poured into a vessel that already holds a brew of the same recipe
- **THEN** the dose of the vessel is the weighted average of the two doses, cut down

#### Scenario: A sip keeps the whole duration from a decant
- **WHEN** sips are decanted from a vessel into a glass bottle
- **THEN** the resulting sips carry the full undivided duration of the drink

#### Scenario: A sip is never weaker than the undivided drink
- **WHEN** any sip exists
- **THEN** that sip carries the full undivided dose stored in `base_duration_ticks`

### Requirement: The undivided duration is stored in the payload
The system SHALL store the undivided duration of every effect as `base_duration_ticks` in the extension object of the payload. The value SHALL be a single number when all effects have the same duration, or a map from effect type to duration when they differ. The system SHALL NOT modify this value while the drink is divided, and SHALL replace it with the blended duration when another bottle is poured into the drink.

#### Scenario: The base duration is written when a sip is created
- **WHEN** a drink is portioned into sips
- **THEN** the payload records `base_duration_ticks` with the undivided duration

#### Scenario: The base duration is visible on the item
- **WHEN** a drink item is rendered
- **THEN** its potion metadata carries the full undivided duration of each effect

### Requirement: The lore shows the pip line on every brewed item
The system SHALL render the pip line (`◉` for a dose still present, `○` for a slot that is free) on every brewed item from the start. A plain bottle shows one filled pip. A vessel with multiple sips shows one pip per slot, with filled pips for remaining sips and empty pips for taken sips. The lore SHALL NOT show a remaining duration in seconds.

#### Scenario: A plain bottle shows one pip
- **WHEN** a brewed bottle is rendered
- **THEN** its lore shows one filled pip (`◉`)

#### Scenario: A vessel shows its capacity in pips
- **WHEN** a vessel holds some sips
- **THEN** its lore shows one pip per slot of its capacity, with `◉` for remaining sips and `○` for free slots

#### Scenario: The pip line never shows seconds
- **WHEN** the lore of a drink is rendered
- **THEN** no line of that lore shows a remaining duration in seconds

### Requirement: The pip count never exceeds the vessel capacity
The system SHALL ensure that the number of pip slots shown for a vessel is `preset.max_sips` and that `sips_total` never exceeds the vessel's capacity. A freshly harvested bottle and a `/brew give` bottle always carry `sips_left = 1` and `sips_total = 1`.

#### Scenario: A vessel never shows more pips than its capacity
- **WHEN** a vessel is rendered
- **THEN** the number of pip slots equals `preset.max_sips`

#### Scenario: A harvested bottle carries one sip
- **WHEN** a bottle is harvested from a brewing session or handed out by `/brew give`
- **THEN** its payload records `sips_left = 1` and `sips_total = 1`

### Requirement: Drinking one sip updates the vessel
The system SHALL replace the consumed drink item when a player drinks one sip, so that the item becomes the same drink carrying one less sip and an updated pip lore. The last sip of a vessel SHALL leave a brand-new empty vessel behind.

#### Scenario: A sip in the main hand
- **WHEN** a player drinks a drink with more than one sip from the main hand
- **THEN** the item in that hand becomes the same drink with one sip fewer and updated pips

#### Scenario: A sip in the off hand
- **WHEN** a player drinks a drink with more than one sip from the off hand
- **THEN** the item in that hand becomes the same drink with one sip fewer and updated pips

#### Scenario: The last sip leaves an empty vessel
- **WHEN** a player drinks the last sip of a vessel
- **THEN** the item becomes a brand-new empty vessel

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
