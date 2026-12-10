# brew-terroir Specification

## Purpose

Establishing the environmental traits of a brew: which traits are active around a cauldron, what
each of them does to the extraction, how the sampled traits are frozen into the brew, and how the
player sees them.

## Requirements

### Requirement: The traits are sampled once at recipe lock
The system SHALL sample the active environmental traits of the cauldron exactly once, when a recipe locks and the session enters `BREWING`, and SHALL apply that sample to the whole session.

#### Scenario: The sample happens at the lock
- **WHEN** the last ingredient completes a recipe and the session starts brewing
- **THEN** the system samples the active traits of the cauldron once and stores them with the session

#### Scenario: A later change of the weather does not change the brew
- **WHEN** a storm starts or the moon rises after the recipe locked
- **THEN** the brew keeps the traits that were sampled at the lock

### Requirement: The sampled traits are frozen in the payload
The system SHALL store the sampled traits in the `env` entry of the extension object of the payload of every bottle of the session, with the names of the traits and the multipliers and bonuses they produced, and SHALL keep the schema version of the item payload at `1`.

#### Scenario: A harvested bottle carries the sample
- **WHEN** a bottle is harvested from a session with active traits
- **THEN** the payload of the bottle records the `env` entry with the trait names and their modifiers

#### Scenario: The payload version does not change
- **WHEN** a bottle is written with an `env` entry
- **THEN** the payload still records the schema version `1`

### Requirement: The nether trait
The system SHALL treat a cauldron in a world whose environment is `NETHER` as the `NETHER` trait. The trait SHALL multiply the extraction speed by `1.25` and divide the ripening window by `0.75`, and SHALL grant a score bonus of `3` and a duration multiplier bonus of `0.15` only to a brew that reaches the `ARTISAN` tier.

#### Scenario: An artisan brew of the nether
- **WHEN** a recipe locks in the nether and the brew reaches the `ARTISAN` tier
- **THEN** the brew extracts faster, ripens in a narrower window, and carries the score bonus and the duration bonus of the trait

#### Scenario: A weak brew of the nether
- **WHEN** a recipe locks in the nether and the brew reaches the `WEAK` tier
- **THEN** the brew extracts faster and ripens in a narrower window but carries neither bonus

### Requirement: The rain water and the high altitude traits
The system SHALL treat a cauldron whose water is rain water as the `RAINWATER` trait and a cauldron at or above `terroir.high-altitude-y` (default `200`) as the `HIGH_ALTITUDE` trait. Each of the two traits SHALL multiply the ripening window by `1.25`, and the two together SHALL never multiply the ripening window by more than `1.35`.

#### Scenario: Rain water widens the window
- **WHEN** a recipe locks on a cauldron whose water is rain water
- **THEN** the ripening window of the session is `1.25` times the window of the recipe

#### Scenario: A high cauldron widens the window
- **WHEN** a recipe locks on a cauldron at or above `terroir.high-altitude-y`
- **THEN** the ripening window of the session is `1.25` times the window of the recipe

#### Scenario: Both timing traits together stay capped
- **WHEN** a recipe locks on a high cauldron whose water is rain water
- **THEN** the ripening window of the session is never more than `1.35` times the window of the recipe

### Requirement: The full moon and the thunderstorm traits
The system SHALL treat a world whose day count is a multiple of eight as the `FULL_MOON` trait and a world with an active thunderstorm as the `THUNDERSTORM` trait. Each of the two traits SHALL add `3` to the score of the brew inside its tier band, and the two together SHALL never add more than `5`.

#### Scenario: The full moon sharpens the score
- **WHEN** a recipe locks on a night whose day count is a multiple of eight
- **THEN** the score of the brew is `3` points higher inside its tier band

#### Scenario: A thunderstorm sharpens the score
- **WHEN** a recipe locks while the world has an active thunderstorm
- **THEN** the score of the brew is `3` points higher inside its tier band

#### Scenario: Both quality traits together stay capped
- **WHEN** a recipe locks on a full moon night during a thunderstorm
- **THEN** the score of the brew is never more than `5` points higher inside its tier band

### Requirement: No modifier changes the tier band
The system SHALL apply every modifier inside the band of the tier it assessed: a `WEAK` brew SHALL stay at or below `69`, an `ARTISAN` brew SHALL stay between `70` and `100`, and no modifier SHALL change the tier of a brew.

#### Scenario: A weak brew stays weak
- **WHEN** a weak brew carries a score bonus
- **THEN** its score never reaches `70` and its tier stays `WEAK`

#### Scenario: An artisan brew stays inside its band
- **WHEN** an artisan brew carries a score bonus
- **THEN** its score never exceeds `100` and its tier stays `ARTISAN`

### Requirement: The potency of the nether is capped
The system SHALL add the potency bonus of the `NETHER` trait to the duration multiplier of an `ARTISAN` brew and SHALL never let the resulting multiplier exceed `1.40`.

#### Scenario: The nether bonus stays inside its cap
- **WHEN** an artisan brew of the nether reaches the high precision mark
- **THEN** the duration multiplier of its effects never exceeds `1.40`

#### Scenario: A weak brew never carries the potency bonus
- **WHEN** a weak brew of the nether is created
- **THEN** its duration multiplier is the one of its tier

### Requirement: Every trait has its own particle
The system SHALL answer a trait with a particle of its own: `SOUL_FIRE_FLAME` for `NETHER`, `FALLING_WATER` for `RAINWATER`, `SNOWFLAKE` for `HIGH_ALTITUDE`, `END_ROD` for `FULL_MOON`, and `ELECTRIC_SPARK` for `THUNDERSTORM`.

#### Scenario: Two traits answer with two kinds of particle
- **WHEN** a session carries the traits `NETHER` and `FULL_MOON`
- **THEN** the answer shows a soul fire flame for the first trait and an end rod for the second

### Requirement: The traits answer with a bounded burst
The system SHALL spawn, on the `BrewLockedEvent` of a session with at least one active trait, two particles of the particle type of every active trait, three particles when exactly one trait is active, and never more than nine particles in total, with an offset spread of `0.18`.

#### Scenario: A single trait answers clearly
- **WHEN** a session locks with exactly one active trait
- **THEN** the answer shows three particles of the particle type of that trait

#### Scenario: Several traits answer together
- **WHEN** a session locks with three active traits
- **THEN** the answer shows two particles of the type of every trait and never more than nine particles in total

#### Scenario: A session without traits stays quiet
- **WHEN** a session locks without any active trait
- **THEN** the answer shows no trait particle

### Requirement: The lore names the terroir
The system SHALL add one line to the lore of a finished brew that names the active traits, SHALL add no such line when no trait is active, and SHALL show no number in that line.

#### Scenario: The lore names the traits
- **WHEN** a brew is created with active traits
- **THEN** its lore carries one line that names them in readable words

#### Scenario: A brew without traits has no terroir line
- **WHEN** a brew is created without any active trait
- **THEN** its lore carries no terroir line

### Requirement: The administrator sees the sample
The system SHALL print every field of the `env` entry of the extension object of the payload in the output of `/brew info`, one field per line.

#### Scenario: The command lists the sample
- **WHEN** an administrator runs `/brew info` on a bottle that carries an `env` entry
- **THEN** the output names the traits of the brew and lists their modifiers
