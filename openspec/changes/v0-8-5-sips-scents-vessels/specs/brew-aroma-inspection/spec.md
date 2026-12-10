# Spec Delta

## Purpose

Establishing the diegetic smell of a brewed drink: what a right click on an item frame that holds a brew answers, what the aroma hint says, and when the frame keeps its vanilla behavior.

## ADDED Requirements

### Requirement: A framed brew can be smelled
The system SHALL answer a right click on an `ITEM_FRAME` or a `GLOW_ITEM_FRAME` that holds an item with a valid brewing payload by cancelling the interaction, releasing four subtle wisps in the tint of the recipe of that brew, and playing a quiet inhale cue.

#### Scenario: A framed brew is smelled
- **WHEN** a player right-clicks an `ITEM_FRAME` that holds a brewed bottle
- **THEN** the interaction is cancelled, four wisps in the tint of the recipe appear at the frame, and a quiet inhale cue plays

#### Scenario: A glowing frame is smelled
- **WHEN** a player right-clicks a `GLOW_ITEM_FRAME` that holds a brewed bottle
- **THEN** the interaction is cancelled and the same wisps and inhale cue answer the click

#### Scenario: A frame without a brew is untouched
- **WHEN** a player right-clicks an item frame that holds an item without a valid brewing payload
- **THEN** the interaction is not cancelled and no wisp and no cue play

#### Scenario: The wisp carries the color of the recipe
- **WHEN** a framed brew is smelled
- **THEN** the released wisps carry the color of the recipe as their particle data

### Requirement: One click answers once
The system SHALL cancel the interaction of a right click on a frame that holds a brew for the main hand and for the off hand, and SHALL answer that click with the wisps, the cue, and the Action Bar hint exactly once, so that a click that the server reports both as an entity interaction and as an at-entity interaction does not release the wisps twice.

#### Scenario: One click smells once
- **WHEN** a player right-clicks a frame that holds a brewed bottle
- **THEN** the wisps and the inhale cue play once and not twice

#### Scenario: The off hand is cancelled but silent
- **WHEN** a player right-clicks a frame with the off hand
- **THEN** the interaction is cancelled and no wisp and no cue play

### Requirement: A rapid click is not answered twice
The system SHALL answer a player at most once every five hundred milliseconds, so that a rapid right click keeps the frame locked without repeating the wisps and the inhale.

#### Scenario: A rapid click is silent
- **WHEN** a player right-clicks a frame that holds a brew twice within five hundred milliseconds
- **THEN** the second click is cancelled and no wisp and no cue play

### Requirement: A framed brew never rotates
The system SHALL cancel a rotation of an item frame that holds a brew, so that the aroma of the brew cannot be turned to the wall, and SHALL leave the rotation to a sneaking player.

#### Scenario: A framed brew is not rotated
- **WHEN** a player rotates a frame that holds a brewed bottle
- **THEN** the rotation is cancelled and the frame keeps its item

#### Scenario: A sneaking player rotates the frame
- **WHEN** a sneaking player rotates a frame that holds a brewed bottle
- **THEN** the rotation is not cancelled

### Requirement: The aroma hint is qualitative
The system SHALL show an aroma hint in the Action Bar for 1.5 seconds when a framed brew is smelled, naming the display name of the recipe, the qualitative tier cue of that brew, and the heat source it was brewed with, and the hint SHALL carry no score, no duration, and no number of seconds.

#### Scenario: The hint names the brew
- **WHEN** a framed brew is smelled
- **THEN** the Action Bar shows the display name of the recipe, its qualitative tier cue, and its heat source

#### Scenario: The hint holds the Action Bar
- **WHEN** the aroma hint is shown
- **THEN** the Action Bar keeps that hint for 1.5 seconds

#### Scenario: The hint carries no numbers
- **WHEN** the aroma hint is shown
- **THEN** no line of the hint shows a score, a duration, or a number of seconds

#### Scenario: The hint survives the station status
- **WHEN** a player smells a framed brew while a brewing station is in sight
- **THEN** the hint stays on the Action Bar for one and a half seconds

### Requirement: A sneaking player keeps the vanilla frame
The system SHALL NOT cancel the interaction when a sneaking player right-clicks an item frame, so that placing and rotating a frame keeps working as in vanilla.

#### Scenario: A sneaking player rotates the frame
- **WHEN** a sneaking player right-clicks an item frame that holds a brewed bottle
- **THEN** the interaction is not cancelled, no wisp and no cue play, and the frame rotates as in vanilla

### Requirement: The aroma inspection is event driven
The system SHALL answer the aroma inspection only from the interaction event of the player, and SHALL NOT scan the world for frames or for brewed items.

#### Scenario: No scan runs
- **WHEN** the plugin is enabled and no player interacts with a frame
- **THEN** no frame and no brewed item is inspected

### Requirement: A frame with an empty vessel is untouched
The system SHALL leave a frame that holds a vessel without a brew alone, so that an empty vessel has no aroma to name.

#### Scenario: A frame with an empty vessel is untouched
- **WHEN** a player right-clicks an item frame that holds an empty vessel
- **THEN** the interaction is not cancelled and no wisp and no cue play

### Requirement: The aroma hint is always available
The system SHALL provide the aroma hint as a built-in fallback of the message configuration, so that the hint is shown even when the messages file of the server predates it or empties it.

#### Scenario: The hint survives an older messages file
- **WHEN** the messages file of the server carries no aroma hint
- **THEN** the aroma hint is still shown in the Action Bar

#### Scenario: The hint survives an empty messages file
- **WHEN** the messages file of the server carries an empty aroma hint
- **THEN** the aroma hint is still shown in the Action Bar
