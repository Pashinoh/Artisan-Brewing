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
The system SHALL move the session state to `RUINED` and SHALL consume that ingredient if the ingredient added is a known ingredient that cannot continue the ingredient list being built. Materials outside the global ingredient pool are excluded from this rule and never ruin a session. Session damage cannot be cancelled and the following harvest yields a `BURNT` tier.

#### Scenario: The wrong ingredient mid-order
- **WHEN** a player adds an ingredient that does not match the recipe order sequence on an `INFUSING` session
- **THEN** the system consumes that ingredient, moves the session state to `RUINED`, and produces ash smoke particles

#### Scenario: A third ingredient on a two-ingredient recipe
- **WHEN** the session already has a complete ingredient list and a player adds one more ingredient
- **THEN** the system consumes that ingredient, moves the session state to `RUINED`, and produces ash smoke particles

#### Scenario: A foreign item never ruins the session
- **WHEN** a player adds a material that is in no loaded recipe to an `INFUSING` or `BREWING` session
- **THEN** the system rejects the item without consuming it, leaves the session state unchanged, and shows no text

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
The system SHALL assess harvest results as `RAW` below the minimum steep threshold, `WEAK` from that threshold up to but not including the ideal time, `ARTISAN` inside the ripening window, and `BURNT` past the ripening window or when the session is `RUINED`. The threshold SHALL be `min-steep-ratio` multiplied by the recipe ideal time. The system SHALL record a score of 0 for a burnt or ruined brew, 40 to 69 for a weak brew, and 70 to 100 for an artisan brew.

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
- **THEN** the system produces an `ARTISAN` tier item with every recipe effect at full duration and full liquid color

#### Scenario: Harvested after the ripening window
- **WHEN** a player harvests a session with effective extraction time past the ripening window
- **THEN** the system produces a `BURNT` tier item with murky brown liquid color and nausea effect for 15 seconds

#### Scenario: A ruined session yields BURNT
- **WHEN** a player harvests the session in state `RUINED`
- **THEN** the system produces a `BURNT` tier item and score recorded on payload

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

### Requirement: The item lore tells the story of the brew
The lore of a harvested bottle SHALL show the recipe flavor text in italic gray, then a blank line, then one merged line with the tier name, the score out of 100, and the precision bonus, then the heat source in title case, then the brewer name. The statistic lines SHALL carry no italic decoration. The lore SHALL NOT show a second count, and the score SHALL be resolved as a number instead of a raw tag.

#### Scenario: The lore has five lines
- **WHEN** a bottle is harvested from a session with a locked recipe
- **THEN** its lore shows the flavor text, a blank line, the tier with the score, the heat source, and the brewer

#### Scenario: The score is a number
- **WHEN** the lore carries the merged quality line
- **THEN** the score shows as a number out of 100 and no raw tag remains

#### Scenario: The lore carries no countdown
- **WHEN** a bottle is harvested
- **THEN** no line of its lore shows a remaining time in seconds

#### Scenario: The statistic lines are not italic
- **WHEN** a bottle is harvested
- **THEN** the quality, heat, and brewer lines carry no italic decoration, while the flavor text stays italic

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
The payload of each harvested bottle SHALL record the 1-based index of that bottle within its batch in the `batch_index` entry of the extension object. The index SHALL count up from one for every session, whatever water level the cauldron started with.

#### Scenario: The batch index is recorded
- **WHEN** the first bottle of a batch is harvested
- **THEN** its payload records `batch_index` 1 in the extension object, and the following bottles record 2 and 3, also on a cauldron that started at water level 2 or 1

### Requirement: Harvest rejected while the session is unlocked
The system SHALL reject harvesting on an `INFUSING` session without consuming `GLASS_BOTTLE` and without changing session state. The refusal SHALL be answered with the sound of glass on glass and without any text.

#### Scenario: A bottle on an infusing session
- **WHEN** a player uses `GLASS_BOTTLE` on a cauldron whose session is in state `INFUSING`
- **THEN** the system refuses harvesting, the glass bottle remains in the player's hand, the session state does not change, and no text is shown

### Requirement: Session cancellation
The system SHALL cancel the brewing session and remove it from registry when the cauldron is broken, the heat source is broken, an empty `BUCKET` is used on a cauldron with a session, or when the heat source goes out. Ingredients already added SHALL still be consumed on cancellation.

#### Scenario: The cauldron is destroyed
- **WHEN** a player breaks the cauldron that has a brewing session
- **THEN** the session is removed from registry, ingredients are still consumed, and black smoke particles and fire extinguish sound play

#### Scenario: An empty bucket cancels the session
- **WHEN** a player uses an empty `BUCKET` on a cauldron with a brewing session
- **THEN** the session is cancelled and removed from the registry in one action, the cauldron becomes `Material.CAULDRON`, the bucket stays empty, and the dump notice is shown in the Action Bar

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
The system SHALL cancel vanilla interactions on a cauldron that carries a brewing session, including the action of scooping water with a bottle, filling the cauldron with a water bucket, and putting items into the cauldron, directing all interactions to the brewing machine. While a session is active the cauldron SHALL NOT be refilled with a water bucket or a plain water potion.

#### Scenario: A bottle does not scoop water
- **WHEN** a player uses `GLASS_BOTTLE` on a brewing station cauldron in state `BREWING`
- **THEN** the player receives the brewed beverage item instead of scooping water

#### Scenario: A bucket does not scoop water
- **WHEN** a player uses an empty `BUCKET` on a brewing station cauldron in state `BREWING`
- **THEN** the brewing session is cancelled and the cauldron is emptied instead of the water being scooped

#### Scenario: A water bucket does not refill the cauldron
- **WHEN** a player uses a `WATER_BUCKET` on a brewing station cauldron that has an active session
- **THEN** the cauldron water level does not increase and the brewing session is left intact

### Requirement: An idle station stays vanilla
A heated cauldron that carries no brewing session SHALL NOT cancel an empty `BUCKET`, a `GLASS_BOTTLE`, a `WATER_BUCKET`, or a plain water potion. The clean water can be taken from it and poured back into it, and the cauldron stays registered as an idle station.

#### Scenario: An idle station gives its clean water back
- **WHEN** a player uses an empty `BUCKET` or a `GLASS_BOTTLE` on a heated cauldron that carries no brewing session
- **THEN** the system does not cancel the interaction, so vanilla fills the bucket or the bottle with clean water

#### Scenario: An idle station takes clean water back
- **WHEN** a player uses a `WATER_BUCKET` or a plain water potion on a heated cauldron that carries no brewing session
- **THEN** the system does not cancel the interaction, so vanilla fills the cauldron one water level higher and the cauldron stays registered as an idle station

#### Scenario: An idle station stays idle after a refill
- **WHEN** a player pours clean water into an idle heated cauldron
- **THEN** the cauldron keeps its idle registration and keeps bubbling

### Requirement: Off-hand interactions never feed the station
The system SHALL cancel an `OFF_HAND` interaction on a brewing-station block before any other handling, and SHALL never consume the item in the off hand. The off hand never becomes an ingredient and never changes the session.

#### Scenario: Off-hand interaction is cancelled
- **WHEN** a player interacts with a brewing station block using the off hand
- **THEN** the system cancels the event immediately and leaves the off-hand item untouched

#### Scenario: The off hand never becomes an ingredient
- **WHEN** a player holds an ingredient in the off hand and right-clicks the station with the main hand
- **THEN** the system uses only the main-hand item as the ingredient

### Requirement: Sneaking bypasses the station
The system SHALL cancel a sneaking main-hand interaction with an item that cannot be used at the station, and SHALL send no message, so that building around a station never disturbs the brew.

#### Scenario: Sneaking with a foreign item
- **WHEN** a player sneaks and right-clicks a brewing station with an item that cannot be used at the station
- **THEN** the system cancels the interaction silently and changes no session state

### Requirement: The empty hand touches the station
The system SHALL answer an empty main-hand interaction without any text: an idle heated station answers with a splash particle and a splash sound, an `INFUSING` or `BREWING` session is stirred with a swim sound and a swirl of the liquid color, and a `RUINED` session shows dark smoke. An empty hand on a cauldron without a heat source SHALL change nothing.

#### Scenario: An idle station answers with water
- **WHEN** a player right-clicks a heated cauldron without a session with an empty main hand
- **THEN** the system shows splash particles and a splash sound, and shows no text

#### Scenario: A brewing brew is stirred
- **WHEN** a player right-clicks an `INFUSING` or `BREWING` session with an empty main hand
- **THEN** the system swirls the liquid color at the water surface, plays a swim sound, and shows no text

#### Scenario: A ruined brew shows dark smoke
- **WHEN** a player right-clicks a `RUINED` session with an empty main hand
- **THEN** the system shows dark smoke and shows no text

#### Scenario: A cauldron without heat changes nothing
- **WHEN** a player right-clicks a water cauldron that stands above no lit heat source
- **THEN** the system changes nothing and shows no text

### Requirement: A plain water potion cannot refill an active station
The system SHALL report `refill-blocked` for a potion whose base potion type is `WATER`, `MUNDANE`, `THICK`, or `AWKWARD` before any recipe evaluation, when the cauldron carries a brewing session, unless that material is itself an ingredient in the global pool. A cauldron without a session SHALL NOT cancel that potion, so vanilla pours the clean water into the cauldron.

#### Scenario: A water potion is refused on an active station
- **WHEN** a player right-clicks a brewing station that carries a session with a plain water potion
- **THEN** the system refuses the refill, leaves the water level unchanged, and reports the refusal in the Action Bar

#### Scenario: A water potion fills an idle station
- **WHEN** a player right-clicks a heated cauldron that carries no session with a plain water potion
- **THEN** the system does not cancel the interaction, so vanilla fills the cauldron one water level higher

#### Scenario: An ingredient potion is never a refill
- **WHEN** `POTION` is declared as an ingredient in the global pool
- **THEN** a plain water potion of that material is treated as an ingredient and not as a refill

### Requirement: Ingredient containers return their remainder
The system SHALL return the crafting remainder of a consumed ingredient to the player, adding it to the inventory when there is room and dropping it at the player when the inventory is full. A remainder of `AIR` means the ingredient leaves no container.

#### Scenario: A honey bottle leaves its glass bottle
- **WHEN** a player adds a honey bottle to the cauldron
- **THEN** the system consumes the honey bottle and returns one glass bottle to the player

#### Scenario: A full inventory drops the remainder
- **WHEN** the player's inventory cannot hold the remainder of a consumed ingredient
- **THEN** the system drops the remainder at the player's feet instead of losing it

### Requirement: Repeated clicks are ignored
The system SHALL ignore an ingredient input on the same cauldron that arrives within 250 milliseconds after the previously accepted ingredient input, so a mouse bounce cannot ruin a freshly locked batch.

#### Scenario: A double click is ignored
- **WHEN** a player clicks the same cauldron twice with an ingredient within 250 milliseconds
- **THEN** the system consumes only the first ingredient and keeps the session state

### Requirement: The status line never spoils the recipe
The system SHALL keep the status line free of the next ingredient name, of any unknown-value marker, and of any progress bar. While the brew simmers it SHALL show `Simmering` with the whole seconds left before the minimum steep threshold, only to a player who looks at that cauldron. From that threshold up to the ripe tier it SHALL show `Brewing • Ready to bottle` without a second count.

#### Scenario: The infusion status carries no ingredient name
- **WHEN** the infusion status line is shown
- **THEN** it names no next ingredient and shows no unknown-value marker

#### Scenario: The simmering brew counts down
- **WHEN** the brew is still below the minimum steep threshold and a player looks at the cauldron
- **THEN** the Action Bar of that player shows `Simmering` with the whole seconds left until that threshold

#### Scenario: The mature brew shows one neutral word
- **WHEN** the brew reaches the minimum steep threshold, whether it is weak or ripe
- **THEN** the status line shows the same `Ready to bottle` word and no second count

### Requirement: A spoiled status names the cause
A session in state `RUINED` SHALL show `Ruined • Spoiled` in the status line, and a session that burned through its ripening window SHALL show `Ruined • Burnt`. Neither word SHALL carry a second count.

#### Scenario: A ruined brew says so
- **WHEN** the session is ruined by a wrong ingredient
- **THEN** the status line shows `Ruined • Spoiled` and no second count

#### Scenario: A burnt brew says so
- **WHEN** the brew burned through its ripening window
- **THEN** the status line shows `Ruined • Burnt` and no second count

### Requirement: The liquid surface carries the brew color
The system SHALL color the liquid surface of the cauldron from the session: while infusing, a blend of the colors of the recipes that still match; while brewing and not yet ripe, the recipe color blended halfway to white; at the ripe tier, the full recipe color; and while ruined or burnt, the murky brown `#4A3B2C`. The color SHALL be cached per session instead of being built every tick, and SHALL be shown with an entity effect particle.

#### Scenario: An infusing brew blends the candidates
- **WHEN** a session is infusing and several recipes still match
- **THEN** the liquid surface shows the average color of those recipe colors

#### Scenario: A ripe brew shows the full recipe color
- **WHEN** a session reaches the ripe tier
- **THEN** the liquid surface shows the full recipe color with happy villager particles

#### Scenario: A burnt brew shows murky brown
- **WHEN** a session is burnt or ruined
- **THEN** the liquid surface shows the murky brown `#4A3B2C` and a thinned smoke wisp

### Requirement: The effect wisp carries its particle data
The system SHALL spawn the effect wisp with the `Particle.Spell` data of the surface color. That particle data SHALL be built once with the color, on the recipe for the ripe tint and on the cached surface tint of the session, so the visual task allocates no particle data per tick.

#### Scenario: The wisp carries the surface color
- **WHEN** a weak brew shows its effect wisp
- **THEN** the wisp is spawned with the particle data of the pale surface color

#### Scenario: The particle data is not rebuilt per tick
- **WHEN** the visual task shows the same surface tint again
- **THEN** it reuses the particle data that was built with that tint

### Requirement: The bubbling follows the ripeness
The system SHALL play the bubble column sound with a pitch of 0.6 while the brew is raw, a pitch rising linearly from 0.9 to 1.4 while the brew is weak, and a pitch of 1.6 at the ripe tier, and SHALL add a lava pop sound during the last 15% of the ripe window.

#### Scenario: The bubble pitch follows the tier
- **WHEN** the brew is raw, weak, or ripe
- **THEN** the bubbling sound uses the pitch of that tier

#### Scenario: The ripe brew warns before it burns
- **WHEN** the brew is in the last 15% of its ripe window
- **THEN** the system adds a lava pop sound to the bubbling

### Requirement: Transient messages own the Action Bar
The system SHALL hold the Action Bar of a player for 1.5 seconds after a transient interaction message, so the station status does not overwrite it.

#### Scenario: A transient message survives the status tick
- **WHEN** a player receives an interaction message and the visual task runs within 1.5 seconds
- **THEN** the Action Bar still shows the interaction message

### Requirement: A heated idle cauldron bubbles
The system SHALL track every `WATER_CAULDRON` with a water level of at least one that stands above a lit heat source and carries no brewing session, without scanning the world for blocks. Such a cauldron SHALL release one bubble pop and a quiet bubbling sound every 20 ticks for the players in range. The tracking SHALL be self healing: an entry is dropped when the water empties, the heat dies, or the cauldron breaks.

#### Scenario: The idle cauldron bubbles
- **WHEN** a heated cauldron holds water and carries no brewing session
- **THEN** the system releases one bubble pop and a quiet bubbling sound every 20 ticks

#### Scenario: A stale idle entry is dropped
- **WHEN** an idle cauldron loses its water, its heat, or its cauldron
- **THEN** the system drops it from the idle tracking and stops bubbling on it

#### Scenario: A scooped idle cauldron stops bubbling
- **WHEN** a player takes the water out of an idle heated cauldron until it is empty
- **THEN** the system drops that cauldron from the idle tracking and stops bubbling on it

### Requirement: Hot cauldrons scald the players who stand in them
The system SHALL check, inside its visual task loop, whether a player stands inside the water or on the rim of a heated cauldron. Such a player SHALL take one point of damage, SHALL hear the fire extinguish sound at volume 0.2 and pitch 1.8, and SHALL see one bubble pop. A player with fire resistance, a player whose boots carry frost walker, and a player in creative or spectator mode SHALL be spared. A sneaking player SHALL NOT be spared.

#### Scenario: Standing in the brew scalds
- **WHEN** a player stands inside the water of a cauldron above an active heat source
- **THEN** the player takes damage, hears the fire extinguish sound, and sees one bubble pop

#### Scenario: The rim of the cauldron scalds
- **WHEN** a player stands on the rim of a cauldron above an active heat source
- **THEN** the player takes damage, hears the fire extinguish sound, and sees one bubble pop

#### Scenario: A protected player is spared
- **WHEN** a player who is fire resistant, wearing frost walker boots, or in creative or spectator mode stands in a heated cauldron
- **THEN** the player takes no damage

#### Scenario: A sneaking player is not spared
- **WHEN** a sneaking player stands in a heated cauldron
- **THEN** the player takes damage like any other player

#### Scenario: A cold cauldron is harmless
- **WHEN** a player stands in a water cauldron that stands above no heat source
- **THEN** the player takes no damage

### Requirement: Crowded chunks use fewer particles
The system SHALL reduce the surface particle count of a cauldron from four to one when more than six active cauldrons share its chunk. An idle heated cauldron in such a chunk SHALL release its bubble every 40 ticks instead of every 20 ticks, and without a sound.

#### Scenario: A crowded chunk is thinned out
- **WHEN** more than six active cauldrons are in one chunk
- **THEN** each of those cauldrons shows one surface particle instead of four

#### Scenario: A crowded chunk quiets the idle bubbles
- **WHEN** more than six cauldrons share the chunk of an idle heated cauldron
- **THEN** the idle cauldron bubbles every 40 ticks and plays no sound

### Requirement: Visual and audio feedback
The system SHALL send particles and sounds only to the players within the configured radius, SHALL play the bell sound only when the session first enters the ripening window, and SHALL show the status word in the Action Bar only to players whose crosshair targets that cauldron within five blocks. The particle set of each tier is defined by the tier particle requirement.

#### Scenario: The not-yet-ripe indicator
- **WHEN** the brewing session has effective extraction time below ideal time
- **THEN** the system shows the pale liquid surface with a bubble pop and no cloud smoke

#### Scenario: The ripening window indicator
- **WHEN** the brewing session has effective extraction time inside the ripening window
- **THEN** the system shows the saturated liquid surface, happy villager particles, and the bell sound when that window is first reached

#### Scenario: The too-long indicator
- **WHEN** the brewing session has effective extraction time outside the ripening window or is in state `RUINED`
- **THEN** the system shows the murky liquid surface and a thinned smoke wisp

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
- **THEN** the system rejects the new session, does not consume ingredients, and informs the player in the Action Bar

### Requirement: Minimum steep threshold
The system SHALL refuse to harvest a `BREWING` session whose effective extraction time is below `min-steep-ratio` multiplied by the recipe ideal time. A refused harvest SHALL NOT consume the `GLASS_BOTTLE`, SHALL NOT change the session state, SHALL NOT change the cauldron, and SHALL show a short Action Bar hint that the brew is still simmering, without any second count. The default `min-steep-ratio` SHALL be `0.5`.

#### Scenario: A harvest before the threshold is refused
- **WHEN** a player uses a `GLASS_BOTTLE` on a `BREWING` cauldron whose effective extraction time is below `min-steep-ratio` multiplied by the ideal time
- **THEN** the system refuses the harvest and shows the still simmering hint without any second count in the Action Bar

#### Scenario: A refused harvest does not consume the bottle
- **WHEN** a harvest is refused by the minimum steep threshold
- **THEN** the `GLASS_BOTTLE` remains in the player's hand

#### Scenario: A refused harvest keeps the session alive
- **WHEN** a harvest is refused by the minimum steep threshold
- **THEN** the session stays in state `BREWING`, the extraction clock keeps running, and the cauldron water level does not change

### Requirement: Effect synergy
The system SHALL apply only the first effect in the recipe's `effects` list for a `WEAK` tier, at 50% of the listed duration. The system SHALL apply every effect in that list for an `ARTISAN` tier, at the duration multiplier of its score. A `BURNT` tier SHALL carry the nausea effect only, for 15 seconds.

#### Scenario: A weak brew carries only the first effect
- **WHEN** a `WEAK` beverage is created from a recipe that declares more than one effect
- **THEN** the item carries only the first effect at half its duration

#### Scenario: An artisan brew carries every effect
- **WHEN** an `ARTISAN` beverage is created from a recipe that declares more than one effect
- **THEN** the item carries every declared effect at the duration of its score

#### Scenario: A burnt brew carries only nausea
- **WHEN** a `BURNT` beverage is created
- **THEN** the item carries only the nausea effect and no recipe effect

### Requirement: The effects of a drink are visible
Every potion effect on a brewed beverage SHALL be created with the visibility flags `ambient = false`, `particles = true`, and `icon = true`. The flags SHALL be set explicitly, because the three argument constructor of Paper 26.1 assumes an ambient effect and draws the beacon style border in the inventory. The icon SHALL show in the status area of the player, the inventory SHALL show the potion border, and the swirl particles SHALL render and blend with the effects of any other active potion.

#### Scenario: The status icon shows
- **WHEN** a player drinks a brewed beverage that carries an effect
- **THEN** the effect shows its icon in the status area and its swirl particles around the player

#### Scenario: A burnt brew shows its nausea
- **WHEN** a player drinks a burnt or ruined beverage
- **THEN** the nausea effect shows its icon and its particles for 15 seconds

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

### Requirement: High precision brews
An `ARTISAN` result whose score reaches `high-precision-threshold` SHALL mark the item name and lore with `★` and SHALL record `potency_bonus` in the extension object of the payload. The default `high-precision-threshold` SHALL be `95` and the default `high-precision-duration-multiplier` SHALL be `1.25`.

#### Scenario: A high-precision brew is marked
- **WHEN** an `ARTISAN` beverage is created with a score at or above `high-precision-threshold`
- **THEN** the item name and the item lore carry the `★` marker and the payload records `potency_bonus`

#### Scenario: A brew below the threshold is not marked
- **WHEN** an `ARTISAN` beverage is created with a score below `high-precision-threshold`
- **THEN** the item carries no `★` marker and the payload records no `potency_bonus`

### Requirement: Session persistence across restarts
The system SHALL write the active `INFUSING` and `BREWING` sessions to `active-sessions.json` in the plugin data folder when the plugin is disabled and SHALL restore them when the plugin is enabled. The file SHALL carry the schema version `2` and SHALL store for each session the world UUID, the block coordinates, the session state, the recipe ID, the heat source, the collected ingredients, the number of bottles already harvested, and the elapsed extraction time in nanoseconds.

#### Scenario: Active sessions survive a restart
- **WHEN** the server is stopped with an `INFUSING` or `BREWING` session and started again
- **THEN** the session is registered again with the same state, ingredients, and recipe

### Requirement: A session carries its sampled environment
The system SHALL store the sampled environment of a session in the session file and SHALL read a session file with schema version `1` with an empty environment, so that a file of the previous version never loses a session.

#### Scenario: A restored session keeps its sample
- **WHEN** a session that locked with active traits is restored after a restart
- **THEN** the restored session keeps the traits it sampled at the lock

#### Scenario: A file of the previous version is read
- **WHEN** the plugin loads an `active-sessions.json` with schema version `1`
- **THEN** the sessions of that file are restored with an empty environment and the file is consumed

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

### Requirement: A spoiled batch refuses every ingredient
Before evaluating an ingredient against the recipe registry, the system SHALL inspect the active session. A session in state `RUINED`, or a `BREWING` session past the ideal time plus the effective ripening window, is one spoiled state. A spoiled batch SHALL refuse the insertion: the item is not consumed, the session does not change, no further `BrewRuinedEvent` is published, and the Action Bar shows the refusal.

#### Scenario: A ruined batch keeps the item
- **WHEN** a player inserts an ingredient into a cauldron whose session is in state `RUINED`
- **THEN** the system refuses the insertion, the item stays in the player's hand, and no further ruin event is published

#### Scenario: A burnt batch keeps the item
- **WHEN** a player inserts an ingredient into a `BREWING` cauldron whose effective extraction time is past the ideal time plus the effective ripening window
- **THEN** the system refuses the insertion, the item stays in the player's hand, and the session keeps brewing

### Requirement: The refusal names the cause
A refusal of a spoiled batch SHALL name the cause: a ruined batch reports that the batch is spoiled, a burnt batch reports that the brew burned through its window.

#### Scenario: A ruined batch is told it is spoiled
- **WHEN** a player inserts an ingredient into a cauldron whose session is in state `RUINED`
- **THEN** the refusal in the Action Bar says that the batch is spoiled

#### Scenario: A burnt batch is told it burned through
- **WHEN** a player inserts an ingredient into a `BREWING` cauldron that burned through its ripening window
- **THEN** the refusal in the Action Bar says that the brew burned through its window

#### Scenario: A spoiled batch shows the ruined status
- **WHEN** a session is ruined
- **THEN** the surface shows the murky brown `#4A3B2C`, a smoke wisp is released every 30 ticks, the status word is `Ruined • Spoiled`, and the harvest yields the burnt potion with the nausea effect

#### Scenario: A burnt batch shows the burnt status
- **WHEN** a session has burned through its ripening window
- **THEN** the surface shows the murky brown `#4A3B2C`, a smoke wisp is released every 30 ticks, the status word is `Ruined • Burnt`, and the harvest yields the burnt potion with the nausea effect

### Requirement: Ingredient feedback stays diegetic
The system SHALL show no text when an ingredient is accepted and SHALL answer with the generic splash sound at a pitch of 1.1 plus 0.15 per collected ingredient, two bubble pop particles on the water surface, and an updated liquid surface color. The system SHALL show no text when a recipe locks and SHALL answer with a low bubble column simmer at volume 0.45 and pitch 0.85.

#### Scenario: An accepted ingredient splashes
- **WHEN** an ingredient is accepted by an infusing session
- **THEN** no message is shown, the splash sound plays with the pitch of the collected ingredient count, and two bubble pops rise from the surface

#### Scenario: A locked recipe simmers
- **WHEN** the collected ingredient list completes a recipe
- **THEN** no message is shown and the bubble column simmer plays instead

### Requirement: The empty bucket dumps the batch
Using an empty `BUCKET` on a cauldron with an active session SHALL cancel the session, empty the cauldron to `Material.CAULDRON`, keep the bucket empty because infused brew water cannot be reclaimed as clean water, play the bucket empty sound and the fire extinguish sound at volume 0.4, and show the dump notice in the Action Bar.

#### Scenario: The bucket stays empty
- **WHEN** a player uses an empty `BUCKET` on a cauldron with an active session
- **THEN** the bucket is not filled with water and the cauldron becomes `Material.CAULDRON`

#### Scenario: The dump is announced in the Action Bar
- **WHEN** a batch is dumped with an empty bucket
- **THEN** the Action Bar states that the batch was discarded and that clean water cannot be retrieved from it

### Requirement: Surface particles stay inside the cauldron
All surface particles SHALL use the offsets 0.16 on x, 0.02 on y, and 0.16 on z, and no surface particle SHALL use an extra value above 0.01, so no particle bursts past the cauldron rim. While a brew is infusing or raw the system SHALL spawn no cloud particles.

#### Scenario: A surface particle stays inside the rim
- **WHEN** the visual task spawns a particle on the liquid surface
- **THEN** the particle uses the tight surface offsets and an extra value of at most 0.01

#### Scenario: A raw brew makes no cloud
- **WHEN** a session is infusing or its brew is raw
- **THEN** no cloud particle is spawned on the cauldron

### Requirement: The particle set follows the tier
An infusing or raw brew SHALL show the colored surface with one bubble pop. A weak brew SHALL add one effect wisp in the surface color to the pale surface. A ripe brew SHALL celebrate once with four happy villagers and a chime, then repeat one happy villager with the saturated surface every 20 ticks. A burnt or ruined brew SHALL show the murky surface and release one smoke wisp every 30 ticks.

#### Scenario: A weak brew shows one wisp
- **WHEN** the brew is weak
- **THEN** the surface shows the pale color with a single effect wisp

#### Scenario: A ripe brew pulses every 20 ticks
- **WHEN** the brew stays inside the ripening window
- **THEN** the system celebrates once with four happy villagers and then adds one happy villager every 20 ticks

#### Scenario: A burnt brew smokes every 30 ticks
- **WHEN** the brew is burnt or the session is ruined
- **THEN** the system releases a single smoke wisp every 30 ticks

### Requirement: Static messages are compiled once
The system SHALL keep all player-facing text in `messages.yml` under the sections `hud`, `feedback`, `command`, and `item`. A message without placeholders SHALL be compiled into an immutable component when the file is loaded or reloaded and SHALL be reused without parsing, while a message with placeholders SHALL be rendered on demand with a tag resolver. A tag that MiniMessage knows but the plugin fills, such as `score`, SHALL count as a placeholder.

#### Scenario: A static message is reused
- **WHEN** the same placeholder-free message is shown twice
- **THEN** both showings use the component compiled at load time

#### Scenario: A message with a placeholder is rendered on demand
- **WHEN** a message that carries a placeholder is shown
- **THEN** the placeholder is filled by the tag resolver of that call

#### Scenario: A tag MiniMessage knows is still a placeholder
- **WHEN** a message carries the `score` tag
- **THEN** the tag is filled by the plugin instead of being compiled into the message

#### Scenario: The interaction listeners never write to chat
- **WHEN** a brewing station answers a player
- **THEN** the answer is a sound, a particle, or an Action Bar line, and no chat message is sent

### Requirement: The administrator can give a brewed bottle
The `/brew give <recipe> <tier> [player]` subcommand SHALL require the `brewing.admin` permission, SHALL match the recipe id case-insensitively against the loaded recipes, and SHALL accept only the harvestable tiers `WEAK`, `ARTISAN`, and `BURNT`. The tier `RAW` and every unknown tier SHALL be refused. The bottle SHALL be built by the beverage factory, so it carries the same payload version 1, lore, and potion visibility flags as a bottle harvested from a cauldron.

#### Scenario: A known recipe is given
- **WHEN** an administrator runs `/brew give <recipe_id> ARTISAN <player>` with a loaded recipe id
- **THEN** the player receives a bottle of that recipe that carries the payload, lore, and potion flags of a harvested bottle

#### Scenario: An unknown recipe is refused
- **WHEN** an administrator runs `/brew give` with a recipe id that is not loaded
- **THEN** no bottle is given and the answer names the unknown recipe

#### Scenario: A tier that cannot be harvested is refused
- **WHEN** an administrator runs `/brew give <recipe_id> RAW`
- **THEN** no bottle is given and the answer names `WEAK`, `ARTISAN`, and `BURNT` as the tiers that can be given

#### Scenario: The target player is optional for a player
- **WHEN** a player runs `/brew give <recipe_id> ARTISAN` without a name
- **THEN** the bottle goes to that player

#### Scenario: The console must name a player
- **WHEN** the console runs `/brew give <recipe_id> ARTISAN` without a name
- **THEN** no bottle is given and the answer asks for the name of an online player

#### Scenario: A full inventory drops the bottle
- **WHEN** the inventory of the target player is full
- **THEN** the bottle drops naturally at the location of the target player

### Requirement: The administrator can inspect a brewed bottle
The `/brew info` subcommand SHALL require the `brewing.admin` permission, SHALL read the `brewing:payload` data of the item in the sender's main hand, and SHALL print the parsed fields `recipe_id`, `quality`, `score`, `heat_source`, `brewer_name`, and every entry of `ext` in chat. An item without a brew payload SHALL be refused by name, and the console SHALL be refused because it has no hand.

#### Scenario: A brewed bottle is inspected
- **WHEN** an administrator runs `/brew info` while holding a brewed bottle
- **THEN** the chat shows the recipe id, the quality, the score, the heat source, the brewer name, and the extension entries

#### Scenario: An item without a payload is refused
- **WHEN** an administrator runs `/brew info` while holding an item that carries no brew payload
- **THEN** no field is printed and the answer names the missing payload

#### Scenario: The console cannot inspect an item
- **WHEN** the console runs `/brew info`
- **THEN** no field is printed and the answer says that only a player can inspect an item in their hand

### Requirement: The command offers tab completion
The `/brew` command SHALL offer the subcommands `reload`, `give`, and `info`, the ids of the loaded recipes, the tiers `WEAK`, `ARTISAN`, and `BURNT`, and the names of the online players as tab completions that match the typed prefix.

#### Scenario: The subcommands are completed
- **WHEN** an administrator types the first argument of `/brew`
- **THEN** `reload` and `give` are offered

#### Scenario: The recipes are completed
- **WHEN** an administrator types the recipe argument of `/brew give`
- **THEN** the ids of the loaded recipes are offered

#### Scenario: The tiers are completed
- **WHEN** an administrator types the tier argument of `/brew give`
- **THEN** `WEAK`, `ARTISAN`, and `BURNT` are offered

#### Scenario: The players are completed
- **WHEN** an administrator types the player argument of `/brew give`
- **THEN** the names of the online players are offered
