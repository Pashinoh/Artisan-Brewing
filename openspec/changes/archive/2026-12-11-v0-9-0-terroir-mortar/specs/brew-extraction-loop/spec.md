# Spec Delta

## MODIFIED Requirements

### Requirement: The score follows the tier band
The system SHALL score a weak brew as `40 + 29 * (effective - minSteep) / (ideal - minSteep)` and an artisan brew as `100 - 30 * (effective - ideal) / effectiveWindow`, each rounded to a whole number, SHALL add the score bonus of the sampled environment inside the band of the tier, and SHALL score a brew that is not steep enough to harvest as 0.

#### Scenario: The bottom of the weak band
- **WHEN** a weak brew is harvested at the minimum steep threshold
- **THEN** its score is 40

#### Scenario: The top of the weak band
- **WHEN** a weak brew is harvested just before the ideal time
- **THEN** its score is 69

#### Scenario: The bottom of the artisan band
- **WHEN** an artisan brew is harvested at the end of the ripening window
- **THEN** its score is 70

#### Scenario: A perfect brew
- **WHEN** an artisan brew is harvested at the ideal time
- **THEN** its score is 100

### Requirement: The duration of an artisan brew follows its score
The system SHALL multiply the duration of every effect of an `ARTISAN` brew by `0.90 + (high-precision-duration-multiplier - 0.90) * (score - 70) / 30`, SHALL add the potency bonus of the sampled environment when its trait grants one, and SHALL record the scaled duration of every effect as `base_duration_ticks`.

#### Scenario: The bottom of the artisan band
- **WHEN** an `ARTISAN` brew is created with a score of 70
- **THEN** every effect lasts 0.90 times the duration of the recipe

#### Scenario: A perfect brew lasts the longest
- **WHEN** an `ARTISAN` brew is created with a score of 100
- **THEN** every effect lasts `high-precision-duration-multiplier` times the duration of the recipe

#### Scenario: The scale has no gap
- **WHEN** an `ARTISAN` brew is created with a score between 70 and 100
- **THEN** its multiplier lies between 0.90 and `high-precision-duration-multiplier`

### Requirement: Session persistence across restarts
The system SHALL write the active `INFUSING` and `BREWING` sessions to `active-sessions.json` in the plugin data folder when the plugin is disabled and SHALL restore them when the plugin is enabled. The file SHALL carry the schema version `2` and SHALL store for each session the world UUID, the block coordinates, the session state, the recipe ID, the heat source, the collected ingredients, the number of bottles already harvested, and the elapsed extraction time in nanoseconds.

#### Scenario: Active sessions survive a restart
- **WHEN** the server is stopped with an `INFUSING` or `BREWING` session and started again
- **THEN** the session is registered again with the same state, ingredients, and recipe

## ADDED Requirements

### Requirement: A session carries its sampled environment
The system SHALL store the sampled environment of a session in the session file and SHALL read a session file with schema version `1` with an empty environment, so that a file of the previous version never loses a session.

#### Scenario: A restored session keeps its sample
- **WHEN** a session that locked with active traits is restored after a restart
- **THEN** the restored session keeps the traits it sampled at the lock

#### Scenario: A file of the previous version is read
- **WHEN** the plugin loads an `active-sessions.json` with schema version `1`
- **THEN** the sessions of that file are restored with an empty environment and the file is consumed
