# brew-extraction-loop Specification

## Purpose
Establishing the behavior of the brewing cycle based on a cauldron that players can predict: when a cauldron becomes a brewing station, how ingredients match to recipes, how extraction time is calculated against the heat source, how brew quality is assessed, and when a session is cancelled or harvested.

## Requirements

### Requirement: Valid brewing station
The system SHALL only consider a block as a brewing station if that block is `WATER_CAULDRON` with a water level ≥ 1 and standing exactly one block above a lit heat source (`CAMPFIRE` with `lit=true`, `SOUL_CAMPFIRE` with `lit=true`, or `MAGMA_BLOCK`). Water level SHALL be read from block data, not from block state class.

#### Scenario: A cauldron above a lit campfire
- **WHEN** a player interacts with `WATER_CAULDRON` standing exactly one block above `CAMPFIRE` with `lit=true`
- **THEN** the system treats the cauldron as a brewing station and cancels the vanilla interaction on that cauldron

#### Scenario: A cauldron without a valid heat source
- **WHEN** a player interacts with `WATER_CAULDRON` not standing directly above a lit heat source
- **THEN** the system does not open a brewing session and allows vanilla behavior to proceed

#### Scenario: A partially filled cauldron stays valid
- **WHEN** the cauldron contains water at a level below full and standing above a lit heat source
- **THEN** the system still treats it as a brewing station

### Requirement: A brewing session starts from a valid ingredient
The system SHALL open a brewing session on the first valid ingredient and mark it `INFUSING`, and SHALL only start the extraction timer after the collected ingredient list matches exactly one recipe. The valid ingredient SHALL be consumed one from the player's hand.

#### Scenario: The first ingredient opens the session
- **WHEN** a player adds a valid ingredient to a cauldron that has no brewing session
- **THEN** the system creates a brewing session with state `INFUSING`, consumes one ingredient, and plays bubble sound

#### Scenario: The timer has not started when the first ingredient enters
- **WHEN** the brewing session is in state `INFUSING`
- **THEN** the system has not yet counted extraction time and has not yet displayed the ripe phase indicator

#### Scenario: The recipe locks when the ingredient list matches exactly
- **WHEN** the collected ingredient list on an `INFUSING` session matches exactly one active recipe
- **THEN** the system locks that recipe, moves the session state to `BREWING`, and starts counting extraction time since that moment

### Requirement: Unambiguous recipes during matching
The system SHALL reject `recipes.yml` that contains two recipes with sequential ingredient lists, where one list is a prefix (starting sequence) of the other. Rejected presets SHALL cause `RecipeRegistry` to load recipes that have no issues and record an error message mentioning both recipe IDs.

#### Scenario: A preset with a prefix is rejected
- **WHEN** `recipes.yml` loads recipe `tea` with ingredients `[HONEY, CHAMOMILE]` and recipe `herbal_tea` with ingredients `[HONEY, CHAMOMILE, MINT]`
- **THEN** the system loads neither of those recipes and records an error mentioning both recipe IDs

#### Scenario: A preset without ambiguity loads entirely
- **WHEN** `recipes.yml` loads several recipes that do not prefix each other
- **THEN** the system loads all those recipes without error

### Requirement: An unsuitable ingredient ruins the session
The system SHALL move the session state to `RUINED` and SHALL consume that ingredient if the ingredient added cannot continue the ingredient list being built. Session damage cannot be cancelled and the following harvest yields a `BURNT` tier.

#### Scenario: The wrong ingredient mid-order
- **WHEN** a player adds an ingredient that does not match the recipe order sequence on an `INFUSING` session
- **THEN** the system consumes that ingredient, moves the session state to `RUINED`, and produces ash smoke particles

#### Scenario: A third ingredient on a two-ingredient recipe
- **WHEN** the session already has a complete ingredient list and a player adds one more ingredient
- **THEN** the system consumes that ingredient, moves the session state to `RUINED`, and produces ash smoke particles

### Requirement: Thermal extraction curve
The system SHALL calculate effective extraction time by multiplying the elapsed time since recipe lock with the applicable heat source multiplier: `CAMPFIRE` 1.0, `SOUL_CAMPFIRE` 0.75, `MAGMA_BLOCK` 1.4. The multiplier SHALL be read from configuration and default values SHALL match those values.

#### Scenario: A campfire as the baseline
- **WHEN** the brewing session is above `CAMPFIRE`
- **THEN** effective extraction time equals real time since recipe locked

#### Scenario: A soul campfire slows it down
- **WHEN** the brewing session is above `SOUL_CAMPFIRE`
- **THEN** effective extraction time is 0.75 times real time since recipe locked

#### Scenario: A magma block speeds it up
- **WHEN** the brewing session is above `MAGMA_BLOCK`
- **THEN** effective extraction time is 1.4 times real time since recipe locked

### Requirement: Brew quality tiers and score
The system SHALL assess harvest results as `WEAK` if effective extraction time is less than ideal time, `ARTISAN` if inside the ripening window, and `BURNT` if past the ripening window or the session is in state `RUINED`. The system SHALL record a score 0–100 indicating how close the effective extraction time is to ideal time, with 100 at ideal time and decreasing as distance from ideal increases.

#### Scenario: Harvested before ripe
- **WHEN** a player harvests a session with effective extraction time still below ideal time
- **THEN** the system produces a `WEAK` tier item with effect duration 50% of recipe duration and paler liquid color

#### Scenario: Harvested inside the ripening window
- **WHEN** a player harvests a session with effective extraction time inside the ripening window
- **THEN** the system produces an `ARTISAN` tier item with full effect duration, full liquid color, and brewer name in lore

#### Scenario: Harvested after the ripening window
- **WHEN** a player harvests a session with effective extraction time past the ripening window
- **THEN** the system produces a `BURNT` tier item with murky brown liquid color and nausea effect for 3 seconds

#### Scenario: A ruined session yields BURNT
- **WHEN** a player harvests the session in state `RUINED`
- **THEN** the system produces a `BURNT` tier item and score recorded on payload

### Requirement: Harvesting with a glass bottle
The system SHALL give one beverage item to the player who harvests the brewing session using a `GLASS_BOTTLE` on the same cauldron, SHALL consume that bottle, and SHALL empty the cauldron to `Material.CAULDRON` after harvest. The beverage item SHALL contain tier, score, recipe ID, brewer identity, heat source, brewing time, and versioned payload.

#### Scenario: A successful harvest
- **WHEN** a player harvests the brewing session using `GLASS_BOTTLE`
- **THEN** the player receives one beverage item with matching tier, glass bottle is consumed, and cauldron becomes `Material.CAULDRON`

#### Scenario: The session is closed after harvesting
- **WHEN** the brewing session has been harvested
- **THEN** the cauldron no longer has a brewing session and can be used for the next session

### Requirement: Harvest rejected while the session is unlocked
The system SHALL reject harvesting on an `INFUSING` session without consuming `GLASS_BOTTLE` and without changing session state.

#### Scenario: A bottle on an infusing session
- **WHEN** a player uses `GLASS_BOTTLE` on a cauldron whose session is in state `INFUSING`
- **THEN** the system rejects harvesting, glass bottle remains in player's hand, and session state does not change

### Requirement: Session cancellation
The system SHALL cancel the brewing session and remove it from registry when the cauldron is broken, the heat source is broken, an empty `BUCKET` is used on a cauldron with a session, or when the heat source goes out. Ingredients already added SHALL still be consumed on cancellation.

#### Scenario: The cauldron is destroyed
- **WHEN** a player breaks the cauldron that has a brewing session
- **THEN** the session is removed from registry, ingredients are still consumed, and black smoke particles and fire extinguish sound play

#### Scenario: An empty bucket cancels the session
- **WHEN** a player uses an empty `BUCKET` on a cauldron with a brewing session
- **THEN** the session is cancelled, ingredients are still consumed, and black smoke particles and fire extinguish sound play

#### Scenario: The heat source goes out
- **WHEN** the heat source below the cauldron no longer glows while a session is active
- **THEN** the session is cancelled, ingredients are still consumed, and black smoke particles and fire extinguish sound play

### Requirement: The session survives a chunk reload
The system SHALL maintain brewing sessions that are still active when the chunk containing the cauldron is reloaded or unloaded, and SHALL only remove sessions due to cancellation, harvest, or plugin stoppage.

#### Scenario: A chunk is unloaded while the session is active
- **WHEN** the chunk containing the cauldron with a brewing session is unloaded from server memory
- **THEN** the brewing session remains registered and can be continued when the chunk is reloaded

#### Scenario: The session stays active after the chunk is reloaded
- **WHEN** the chunk is reloaded and the cauldron with a brewing session remains standing
- **THEN** session state and collected ingredients remain intact

### Requirement: Brewer attribution on a shared cauldron
The system SHALL allow any player to add ingredients to the active cauldron, and SHALL record the identity of the player who performs the harvest as the brewer on the resulting item.

#### Scenario: Another player continues the session
- **WHEN** another player adds ingredients to a cauldron with a brewing session
- **THEN** the ingredients are accepted and session state does not change

#### Scenario: The brewer is recorded from the harvesting player
- **WHEN** player B harvests a session started by player A
- **THEN** player B's name and UUID are recorded as the brewer on the payload of the resulting item

### Requirement: Vanilla interaction isolation
The system SHALL cancel vanilla interactions on a cauldron that is a brewing station, including the action of scooping water with a bottle, filling the cauldron with a bucket, and putting items into the cauldron, directing all interactions to the brewing machine.

#### Scenario: A bottle does not scoop water
- **WHEN** a player uses `GLASS_BOTTLE` on a brewing station cauldron in state `BREWING`
- **THEN** the cauldron's water level does not decrease and the player receives the brewed beverage item

#### Scenario: A bucket does not scoop water
- **WHEN** a player uses an empty `BUCKET` on a brewing station cauldron in state `BREWING`
- **THEN** the cauldron's water level does not decrease and the brewing session is cancelled

### Requirement: Visual and audio feedback
The system SHALL display phasing indicators periodically: white smoke when not yet ripe, green or gold particles with bell sound when inside the ripening window, and black smoke when too long or session is `RUINED`. The bell sound SHALL play when the session first enters the ripening window, not repeated throughout the window. Particles and sounds SHALL only be sent to players within the configured radius.

#### Scenario: The not-yet-ripe indicator
- **WHEN** the brewing session has effective extraction time below ideal time
- **THEN** the system displays white smoke particles on the cauldron

#### Scenario: The ripening window indicator
- **WHEN** the brewing session has effective extraction time inside the ripening window
- **THEN** the system displays green or gold particles and plays bell sound when that window is first reached

#### Scenario: The too-long indicator
- **WHEN** the brewing session has effective extraction time outside the ripening window or is in state `RUINED`
- **THEN** the system displays black smoke particles on the cauldron

#### Scenario: Feedback is limited by radius
- **WHEN** there are no players within the configured radius of the active cauldron
- **THEN** the system sends no particles or sounds for that cauldron

### Requirement: Active cauldron cap per chunk
The system SHALL limit the number of active brewing sessions per chunk according to the configuration value, and SHALL reject new sessions that exceed that limit without consuming ingredients.

#### Scenario: A new session is rejected once the cap is reached
- **WHEN** a chunk already has the number of active brewing sessions equal to the configuration limit and a player adds ingredients to another cauldron in that chunk
- **THEN** the system rejects the new session, does not consume ingredients, and informs the player with a configurable message
