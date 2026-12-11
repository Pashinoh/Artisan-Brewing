# Proposal

## Why

The brewing machine currently rewards one thing only: hitting the ideal second. A brew carries no
memory of where its water came from, the world around the cauldron changes nothing, and an
ingredient can only be used exactly as it was picked up. v0.8.5 stabilised the machine; v0.9.0 gives
the place and the preparation their meaning, so a brew can differ because of its terroir and because
of how its ingredients were worked — without a single client-side change and without a second
persistence file.

## What Changes

- **Rain water is remembered.** A cauldron that a storm fills while it stands under the open sky is
  tracked as rain water in memory, and a vessel that scoops it carries that origin. The origin
  survives a pour and a decant, dies in a mix with plain water, and returns to an empty cauldron.
  No new file is written for it.
- **The world around the cauldron is sampled once.** The environmental traits of a cauldron are
  sampled when the recipe locks and are frozen for the whole session, so a storm that starts in the
  middle of a brew cannot change the brew.
- **Five traits, five roles.** `NETHER` is the risk: faster extraction, a narrower ripe window, and
  a reward only for a brew that reaches `ARTISAN`. `RAINWATER` and `HIGH_ALTITUDE` forgive timing by
  widening the window. `FULL_MOON` and `THUNDERSTORM` sharpen the score inside the tier band. No
  modifier ever promotes a lower tier, and every modifier is capped.
- **The brew tells its own story.** The lock answers with one particle kind per trait, the finished
  bottle names its terroir in one qualitative lore line, and `/brew info` shows the whole sample.
- **Ingredients can be prepared.** A material can be crushed at a crafting table or a stonecutter, or
  dried in a campfire or a smoker for five seconds, and the prepared item carries its own tag and
  model. One matcher resolves raw and prepared items into one ingredient key, so a raw and a
  prepared variant of the same material can live in different recipes.
- **The recipes of the plugin are found.** The preparation and vessel recipes are discovered in the
  vanilla recipe book of a player on the first station interaction, once per player, with no custom
  interface.
- **The session file moves to schema version `2`.** A session now carries its sampled environment, and
  a file of the previous version is still read, with an empty environment.

### Non-goals — strict boundaries

- No environmental factor beyond the five traits above, and no factor that changes the tier of a
  brew.
- No preparation station beyond the vanilla crafting table, stonecutter, campfire, and smoker, and no
  preparation kind beyond `crushed` and `dried`.
- No mechanic of v0.9.5 or later: no second brew station, no new heat source, no new vessel, no
  recipe rewrite of the shipped recipes.
- 100% server-side: no client mod, no resource pack, no NMS, no deprecated Paper API, and no shaded
  library in the jar.
- The per-tick cost of the plugin stays bounded: no world scan, one lookup per tracked cauldron, and
  the pure rules stay in `engine/` and `state/`.
- No new persistence file: the rain water origin lives in memory and the sampled environment lives
  in the item payload and in the session file that already exists.

## Capabilities

### New Capabilities

- `brew-water-provenance`: where the water of a brew comes from — the rain water cauldrons tracked
  in memory, the vessel that carries the origin, and the rules that keep or drop it.
- `brew-terroir`: the environmental traits of a brew — the single sample at the lock, the five traits
  and their roles, the caps, and the particles, the lore, and the command output that show them.
- `brew-preparation`: the prepared ingredients — the preparations of `preparations.yml`, the vanilla
  stations that produce them, the matcher that resolves them, and the recipe book discovery.

### Modified Capabilities

- `brew-recipe-data-model`: the ingredient list of a recipe becomes a list of full ingredient keys,
  the validation compares those keys, the global pool holds those keys, and the extension object
  gains the `env` snapshot and the `water_origin` entry.
- `brew-extraction-loop`: the score and the duration of a brew add the bonuses of the sampled
  environment inside their band, and the session file carries the schema version `2` and the sample.

## Impact

- New domain code: a rain water tracker inside `ActiveCauldronRegistry`, a terroir sampler and the
  clamps of the traits in `engine/`, a preparation registry, and an ingredient matcher.
- New listeners: a cauldron level listener for the rain water, a lock listener for the trait
  particles, and a station listener for the recipe book discovery.
- New files: `preparations.yml` in the resources, a new message key for the terroir line, and the
  configuration key `terroir.high-altitude-y`.
- Data: the item payload keeps the schema version `1` and gains two extension entries; the session
  file moves to the schema version `2` and reads the previous version.
- No dependency is added, no public API changes, and no shipped recipe changes.
