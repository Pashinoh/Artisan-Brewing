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
The system SHALL calculate effective extraction time by multiplying the elapsed time since recipe lock with the configured heat source multiplier, defaulting to `CAMPFIRE` 1.0, `SOUL_CAMPFIRE` 0.75, `MAGMA_BLOCK` 1.4. The system SHALL also scale the recipe ripening window with the configured heat window multiplier, defaulting to `CAMPFIRE` 1.0, `SOUL_CAMPFIRE` 1.25, `MAGMA_BLOCK` 0.75, so the effective window is `window_seconds` times that value.

#### Scenario: A campfire as the baseline
- **WHEN** the brewing session is above `CAMPFIRE`
- **THEN** effective extraction time equals real time since recipe locked and the effective ripening window equals the recipe window

#### Scenario: A soul campfire slows it down
- **WHEN** the brewing session is above `SOUL_CAMPFIRE`
- **THEN** effective extraction time is 0.75 times real time since recipe locked

#### Scenario: A magma block speeds it up
- **WHEN** the brewing session is above `MAGMA_BLOCK`
- **THEN** effective extraction time is 1.4 times real time since recipe locked

#### Scenario: A soul campfire widens the ripening window
- **WHEN** the brewing session is above `SOUL_CAMPFIRE`
- **THEN** the effective ripening window is 1.25 times the recipe window

#### Scenario: A magma block narrows the ripening window
- **WHEN** the brewing session is above `MAGMA_BLOCK`
- **THEN** the effective ripening window is 0.75 times the recipe window

### Requirement: Brew quality tiers and score
The system SHALL assess harvest results as `RAW` below the minimum steep threshold, `WEAK` from that threshold up to but not including the ideal time, `ARTISAN` inside the ripening window, and `BURNT` past the ripening window or when the session is `RUINED`. The threshold SHALL be `min-steep-ratio` multiplied by the recipe ideal time. The system SHALL record a score 0–100, 100 at ideal time and lower as the distance from ideal time grows.

#### Scenario: Harvested below the minimum steep threshold
- **WHEN** the effective extraction time is below `min-steep-ratio` multiplied by the ideal time
- **THEN** the system assesses the result as `RAW` tier

#### Scenario: Harvested between the threshold and the ideal time
- **WHEN** the effective extraction time is at least `min-steep-ratio` multiplied by the ideal time and still below the ideal time
- **THEN** the system assesses the result as `WEAK` tier

#### Scenario: Harvested before ripe
- **WHEN** a player harvests a session with effective extraction time still below the ideal time
- **THEN** the system produces a `WEAK` tier item with the first recipe effect at half its duration and a paler liquid color

#### Scenario: Harvested inside the ripening window
- **WHEN** a player harvests a session with effective extraction time inside the ripening window
- **THEN** the system produces an `ARTISAN` tier item with every recipe effect at full duration, full liquid color, and brewer name in lore

#### Scenario: Harvested after the ripening window
- **WHEN** a player harvests a session with effective extraction time past the ripening window
- **THEN** the system produces a `BURNT` tier item with murky brown liquid color and nausea effect for 3 seconds

#### Scenario: A ruined session yields BURNT
- **WHEN** a player harvests the session in state `RUINED`
- **THEN** the system produces a `BURNT` tier item and score recorded on payload

### Requirement: Harvesting with a glass bottle
The system SHALL give one beverage item to the player who harvests the session with a `GLASS_BOTTLE` on the same cauldron and SHALL consume that bottle. Each harvest SHALL remove exactly one water level, so a cauldron at level 3 yields up to three bottles in sequence while the extraction clock keeps running, and a level 1 or 2 cauldron yields exactly the number of bottles its remaining levels allow. The system SHALL remove the session from the registry when the water level reaches 0.

#### Scenario: A successful harvest
- **WHEN** a player harvests the brewing session using `GLASS_BOTTLE`
- **THEN** the player receives one beverage item with the matching tier, the glass bottle is consumed, and the cauldron water level is reduced by one

#### Scenario: A full cauldron yields three bottles
- **WHEN** a player harvests a brewing session on a cauldron at water level 3 three times in a row
- **THEN** the system produces three beverage items and the cauldron ends as `Material.CAULDRON`

#### Scenario: The extraction clock keeps running between bottles
- **WHEN** a player harvests one bottle from a cauldron at water level 3 and harvests the next bottle later
- **THEN** the second bottle is assessed against the extraction time measured from the original recipe lock

#### Scenario: A partial cauldron yields only the remaining bottles
- **WHEN** a player harvests a brewing session on a cauldron at water level 2
- **THEN** the system produces two beverage items and the cauldron ends as `Material.CAULDRON`

#### Scenario: The session is closed after harvesting
- **WHEN** the last water level of the cauldron is used for a harvest
- **THEN** the brewing session is removed from the registry and the cauldron can be used for the next session

### Requirement: The batch index is recorded on each bottle
The payload of each harvested bottle SHALL record the 1-based index of that bottle within its batch in the `batch_index` entry of the extension object.

#### Scenario: The batch index is recorded
- **WHEN** the first bottle of a batch is harvested
- **THEN** its payload records `batch_index` 1 in the extension object, and the following bottles record 2 and 3

### Requirement: Harvest rejected while the session is unlocked
The system SHALL reject harvesting on an `INFUSING` session without consuming `GLASS_BOTTLE` and without changing session state.

#### Scenario: A bottle on an infusing session
- **WHEN** a player uses `GLASS_BOTTLE` on a cauldron whose session is in state `INFUSING`
- **THEN** the system rejects harvesting, glass bottle remains in player's hand, and session state does not change

### Requirement: Session cancellation
The system SHALL cancel the brewing session and remove it from registry when the cauldron is broken, the heat source is broken, an empty `BUCKET` is used on a cauldron with a session, or when the heat source goes out. An empty `BUCKET` SHALL cancel the session, remove it from the registry, and empty the cauldron to `Material.CAULDRON` in a single action. Ingredients already added SHALL still be consumed on cancellation.

#### Scenario: The cauldron is destroyed
- **WHEN** a player breaks the cauldron that has a brewing session
- **THEN** the session is removed from registry, ingredients are still consumed, and black smoke particles and fire extinguish sound play

#### Scenario: An empty bucket cancels the session
- **WHEN** a player uses an empty `BUCKET` on a cauldron with a brewing session
- **THEN** the session is cancelled and removed from the registry in one action, the cauldron becomes `Material.CAULDRON`, ingredients are still consumed, and black smoke particles and fire extinguish sound play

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
The system SHALL cancel vanilla interactions on a cauldron that is a brewing station, including the action of scooping water with a bottle, filling the cauldron with a water bucket, and putting items into the cauldron, directing all interactions to the brewing machine. While a brewing session is active the cauldron SHALL NOT be refilled with a water bucket.

#### Scenario: A bottle does not scoop water
- **WHEN** a player uses `GLASS_BOTTLE` on a brewing station cauldron in state `BREWING`
- **THEN** the player receives the brewed beverage item instead of scooping water

#### Scenario: A bucket does not scoop water
- **WHEN** a player uses an empty `BUCKET` on a brewing station cauldron in state `BREWING`
- **THEN** the brewing session is cancelled and the cauldron is emptied instead of the water being scooped

#### Scenario: A water bucket does not refill the cauldron
- **WHEN** a player uses a `WATER_BUCKET` on a brewing station cauldron that has an active session
- **THEN** the cauldron water level does not increase and the brewing session is left intact

### Requirement: Visual and audio feedback
The system SHALL display phasing indicators periodically: white smoke when not yet ripe, green or gold particles with bell sound inside the ripening window, and black smoke when too long or the session is `RUINED`. The bell sound SHALL play only when the session first enters the ripening window. Particles and sounds SHALL only reach players within the configured radius. The status line SHALL be shown in the Action Bar and only to players whose crosshair targets that cauldron within five blocks.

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

#### Scenario: The status line follows the crosshair
- **WHEN** two cauldrons are active and a player looks at only one of them
- **THEN** the Action Bar shows the status of the cauldron the player is looking at and no status for the other cauldron

### Requirement: Active cauldron cap per chunk
The system SHALL limit the number of active brewing sessions per chunk according to the configuration value, and SHALL reject new sessions that exceed that limit without consuming ingredients.

#### Scenario: A new session is rejected once the cap is reached
- **WHEN** a chunk already has the number of active brewing sessions equal to the configuration limit and a player adds ingredients to another cauldron in that chunk
- **THEN** the system rejects the new session, does not consume ingredients, and informs the player with a configurable message

### Requirement: Minimum steep threshold
The system SHALL refuse to harvest a `BREWING` session whose effective extraction time is below `min-steep-ratio` multiplied by the recipe ideal time. A refused harvest SHALL NOT consume the `GLASS_BOTTLE`, SHALL NOT change the session state, SHALL NOT change the cauldron, and SHALL show a status hint in the Action Bar. The default `min-steep-ratio` SHALL be `0.5`.

#### Scenario: A harvest before the threshold is refused
- **WHEN** a player uses a `GLASS_BOTTLE` on a `BREWING` cauldron whose effective extraction time is below `min-steep-ratio` multiplied by the ideal time
- **THEN** the system refuses the harvest and shows the too-early hint in the Action Bar

#### Scenario: A refused harvest does not consume the bottle
- **WHEN** a harvest is refused by the minimum steep threshold
- **THEN** the `GLASS_BOTTLE` remains in the player's hand

#### Scenario: A refused harvest keeps the session alive
- **WHEN** a harvest is refused by the minimum steep threshold
- **THEN** the session stays in state `BREWING`, the extraction clock keeps running, and the cauldron water level does not change

### Requirement: Effect synergy
The system SHALL apply only the first effect in the recipe's `effects` list for a `WEAK` tier, at 50% of the listed duration. The system SHALL apply every effect in that list for an `ARTISAN` tier, at 100% of the listed duration. A `BURNT` tier SHALL carry the nausea effect only.

#### Scenario: A weak brew carries only the first effect
- **WHEN** a `WEAK` beverage is created from a recipe that declares more than one effect
- **THEN** the item carries only the first effect at half its duration

#### Scenario: An artisan brew carries every effect
- **WHEN** an `ARTISAN` beverage is created from a recipe that declares more than one effect
- **THEN** the item carries every declared effect at its full duration

#### Scenario: A burnt brew carries only nausea
- **WHEN** a `BURNT` beverage is created
- **THEN** the item carries only the nausea effect and no recipe effect

### Requirement: High precision brews
An `ARTISAN` result whose score reaches `high-precision-threshold` SHALL extend every effect duration by `high-precision-duration-multiplier`, SHALL mark the item name and lore with `★`, and SHALL record `potency_bonus` in the extension object of the payload. The default `high-precision-threshold` SHALL be `95` and the default `high-precision-duration-multiplier` SHALL be `1.25`.

#### Scenario: A high-precision brew extends the duration
- **WHEN** an `ARTISAN` beverage is created with a score at or above `high-precision-threshold`
- **THEN** every effect duration is multiplied by `high-precision-duration-multiplier`

#### Scenario: A high-precision brew is marked
- **WHEN** an `ARTISAN` beverage is created with a score at or above `high-precision-threshold`
- **THEN** the item name and the item lore carry the `★` marker and the payload records `potency_bonus`

#### Scenario: A brew below the threshold is not marked
- **WHEN** an `ARTISAN` beverage is created with a score below `high-precision-threshold`
- **THEN** the item carries no `★` marker and the payload records no `potency_bonus`

### Requirement: Aroma check
The system SHALL answer a right-click with an empty main hand on a cauldron whose session is in state `INFUSING` without changing the session state, without consuming any item, and without changing the cauldron. The answer SHALL report how many recipe candidates still match the collected ingredients and SHALL state whether the item in the player's off hand is a valid next ingredient for one of those candidates.

#### Scenario: An empty hand reports the candidate count
- **WHEN** a player right-clicks an `INFUSING` cauldron with an empty main hand
- **THEN** the system shows the number of matching recipe candidates in the Action Bar

#### Scenario: A usable off-hand item is reported as ready
- **WHEN** the item in the player's off hand is a valid next ingredient for one of the matching candidates
- **THEN** the system reports the off-hand item as usable in the Action Bar

#### Scenario: An unusable off-hand item is reported as a mismatch
- **WHEN** the item in the player's off hand cannot continue the ingredient list of any matching candidate
- **THEN** the system reports the off-hand item as a mismatch in the Action Bar

#### Scenario: The aroma check does not change the session
- **WHEN** the aroma check runs
- **THEN** the collected ingredients, the session state, and the cauldron are unchanged

### Requirement: Session persistence across restarts
The system SHALL write the active `INFUSING` and `BREWING` sessions to `active-sessions.json` in the plugin data folder when the plugin is disabled and SHALL restore them when the plugin is enabled. The file SHALL carry the schema version `1` and SHALL store for each session the world UUID, the block coordinates, the session state, the recipe ID, the heat source, the collected ingredients, the number of bottles already harvested, and the elapsed extraction time in nanoseconds.

#### Scenario: Active sessions survive a restart
- **WHEN** the server is stopped with an `INFUSING` or `BREWING` session and started again
- **THEN** the session is registered again with the same state, ingredients, and recipe

### Requirement: The extraction timer pauses across a restart
On load the system SHALL rebuild the lock timestamp as `System.nanoTime()` minus the stored elapsed nanoseconds, so that the extraction timer continues from where it stopped instead of restarting at zero.

#### Scenario: The timer pauses while the server is down
- **WHEN** a `BREWING` session is restored after a restart
- **THEN** its effective extraction time continues from the stored elapsed nanoseconds instead of restarting at zero

### Requirement: Consuming the session file on load
The system SHALL delete `active-sessions.json` immediately after reading it, SHALL discard a restored session whose world or recipe no longer exists, and SHALL validate a restored session against the block state right away when its chunk is loaded and lazily when the chunk loads later.

#### Scenario: The file is consumed on load
- **WHEN** the plugin loads `active-sessions.json`
- **THEN** the file is deleted immediately after it is read so a crash cannot restore the same session twice

#### Scenario: A session with an unknown recipe is discarded
- **WHEN** the stored recipe ID no longer exists in the loaded recipes
- **THEN** the session is not restored

#### Scenario: A session in an unloaded chunk is validated later
- **WHEN** a restored session belongs to a chunk that is not loaded at startup
- **THEN** the session is kept and is validated when that chunk loads

### Requirement: Internal lifecycle events
The system SHALL publish a `BrewLockedEvent` when a recipe locks, a `BrewRuinedEvent` when a session is ruined, and a `BrewHarvestedEvent` when a bottle is harvested. Each event SHALL carry the world UUID, the block coordinates of the cauldron, and the data of that lifecycle step.

#### Scenario: Locking a recipe publishes the event
- **WHEN** the collected ingredient list completes a recipe
- **THEN** the system publishes a `BrewLockedEvent` carrying the world, the position, and the recipe ID

#### Scenario: Ruining a session publishes the event
- **WHEN** an ingredient cannot continue the ingredient list
- **THEN** the system publishes a `BrewRuinedEvent` carrying the world, the position, and the recipe ID if one was locked

#### Scenario: Harvesting a bottle publishes the event
- **WHEN** a bottle is harvested from a brewing session
- **THEN** the system publishes a `BrewHarvestedEvent` carrying the world, the position, the tier, the score, the brewer, and the batch index
