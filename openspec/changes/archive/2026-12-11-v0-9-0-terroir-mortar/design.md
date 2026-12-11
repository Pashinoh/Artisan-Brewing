# Design

## Context

The machine of v0.8.5 is stable: a cauldron, a recipe, a curve, a bottle. Three things are missing
for v0.9.0 — *Terroir & Mortar*. The brew does not know where its water came from, the world around
the cauldron changes nothing, and an ingredient can only be used exactly as it was picked up. The
plugin stays 100% server-side, the per-tick cost stays bounded, the pure rules stay in `engine/` and
`state/`, and no new persistence file may appear.

The hard parts are not the features but their boundaries: the traits must never promote a tier, the
rain water must never be a dripstone, and the prepared ingredient must never break the recipe
matching that has worked since v0.8.0.

## Goals / Non-Goals

**Goals**

- A brew knows whether its water was rain water, and a vessel carries that origin.
- The environment of a cauldron is sampled once, frozen, and applied to the whole session.
- Five traits with five distinct roles, every one of them capped and none of them able to change a
  tier.
- Ingredients can be crushed or dried at vanilla stations and are matched by one key.
- The recipes of the plugin are discoverable in the vanilla recipe book, with no custom interface.

**Non-Goals**

- No environmental factor beyond the five traits, and no mechanic of v0.9.5 or later.
- No preparation station beyond the crafting table, the stonecutter, the campfire, and the smoker.
- No rewrite of the shipped recipes, no change to the public API, and no new dependency.
- No client mod, no resource pack, no NMS, no deprecated Paper API, and no shaded library.

## Decisions

### Decision 1: The rain water lives in memory, in the registry that already exists

`ActiveCauldronRegistry` already groups its data per world and already owns a primitive
`LongOpenHashSet` for the idle heated cauldrons. The rain water cauldrons go into the same shape:
one `LongOpenHashSet` of packed positions per world, next to the sessions and the idle stations.

```
worlds: HashMap<UUID, WorldSessions>
  sessions      Long2ObjectOpenHashMap<BrewContext>
  idle          LongOpenHashSet
  rainwater     LongOpenHashSet   <- new
```

A lookup is one set access, and no code ever walks the world to find a rain water cauldron. The
set is memory-only: the origin of a cauldron is a property of the weather right now, not a fact
worth a file, and a restart therefore forgets it — the same way the idle stations are forgotten.
No `water-origins.json` is created.

The alternative — a file of rain water cauldrons — was rejected because it would add a second
persistence file for a fact that is worthless a minute later, and because a file that survives a
restart would mark cauldrons as rain water long after the storm ended.

### Decision 2: A storm, a natural fill, and the open sky are all required

A cauldron is marked only on `CauldronLevelChangeEvent` with the reason `NATURAL_FILL`, only while
`world.hasStorm()` is true, and only when the cauldron stands under the open sky:

```
isRainwaterFill(event) =
    event.reason == NATURAL_FILL
    && world.hasStorm()
    && world.getHighestBlockYAt(cauldron.location) <= cauldron.y
```

Every one of the three conditions closes a hole of its own. The reason excludes the bucket and the
bottle. The storm excludes a bucket-like natural fill in fair weather. The height test excludes the
dripstone: a dripstone above the cauldron is the highest block of its column, so the cauldron is
not exposed and never becomes rain water — which is the exact false positive the plain fill reason
would produce.

The mark ends when the cauldron empties, when it is broken, or when it receives water from a bucket
or from a vessel of plain water. The origin lives in the payload of the vessel as
`water_origin = "rainwater"`, so the vessel knows its own cargo, and the entry disappears the moment
the vessel mixes with plain water.

### Decision 3: One sample at the lock, frozen into the payload

The traits are sampled when the recipe locks and the session enters `BREWING` — the one moment where
the cauldron, the world, and the weather are all known and the brew has not started yet. The sample
is stored with the session and copied into the `env` entry of the payload of every bottle of that
session:

```
ext.env = {
  "traits": ["NETHER", "FULL_MOON"],
  "speed_multiplier": 1.25,
  "window_multiplier": 0.75,
  "score_bonus": 3,
  "potency_bonus": 0.15
}
```

The item payload keeps the schema version `1`: `ext` is the extension point that exists exactly for
this. The session file moves to the schema version `2`, because a session that is restored after a
restart has to keep the traits it sampled; a file of the previous version is read with an empty
environment, so no session is lost by the upgrade.

Sampling again later was rejected because a brew whose rules change halfway is a brew the player
cannot reason about: the storm that starts in the middle of a brew must not shorten its window.

### Decision 4: Five traits, five roles, and no tier promotion

| Trait | Condition | Effect | Cap |
| --- | --- | --- | --- |
| `NETHER` | world environment is `NETHER` | speed ×1.25, window ×0.75 | score +3 and multiplier +0.15, only for `ARTISAN` |
| `RAINWATER` | the cauldron holds rain water | window ×1.25 | with `HIGH_ALTITUDE`, window ×1.35 |
| `HIGH_ALTITUDE` | cauldron at or above `terroir.high-altitude-y` (200) | window ×1.25 | with `RAINWATER`, window ×1.35 |
| `FULL_MOON` | the day count of the world is a multiple of eight | score +3 | with `THUNDERSTORM`, score +5 |
| `THUNDERSTORM` | the world has an active thunderstorm | score +3 | with `FULL_MOON`, score +5 |

The roles do not overlap on purpose. `NETHER` is the risk: the brew extracts faster, so the player
must react sooner, and the ripe window is narrower, so the margin for error is smaller. Its reward
is paid only to a brew that reached `ARTISAN` — a weak brew of the nether gets the difficulty and
nothing else. `RAINWATER` and `HIGH_ALTITUDE` are the opposite: they only widen the window, so
they ease the timing and never change the score. `FULL_MOON` and `THUNDERSTORM` only sharpen the
score inside the band, so they help a good brew reach the high precision mark without making a bad
brew good.

Every modifier lands inside the band of the tier that was assessed: a `WEAK` brew never reaches
`70`, an `ARTISAN` brew never passes `100`, and no modifier changes the tier itself. The potency
bonus of the nether is added to the duration multiplier and the result never passes `1.40`.

The clamps live in the pure domain, in `ExtractionEngine`, so they can be tested without a server:

```
score     = clamp(score + env.scoreBonus, bandOf(tier))
multiplier = clamp(scoreMultiplier + env.potencyBonus, 0.90, 1.40)
```

Only `terroir.high-altitude-y` is configurable, because it depends on the layout of the world. The
numbers of the traits are contract constants; a knob for each of them would spread the balance of
the game over the configuration file.

### Decision 5: Every trait answers with a particle of its own

The lock answers with the traits it found: `SOUL_FIRE_FLAME` for the nether, `FALLING_WATER` for
the rain water, `SNOWFLAKE` for the high altitude, `END_ROD` for the full moon, and
`ELECTRIC_SPARK` for the thunderstorm. Two particles per trait, three when a single trait is
active, never more than nine in total, with an offset spread of `0.18` — the same tight spread the
surface particles of the cauldron use.

The lore of the finished bottle names the traits in one qualitative line without a number, and
`/brew info` prints the whole `env` entry field by field for an administrator who wants the
numbers. The player reads a word, the administrator reads the sample.

### Decision 6: One matcher, one key

`IngredientMatcher` is the single place that turns an item into an ingredient key:

```
WHEAT            raw item
WHEAT:crushed    item with the preparation tag "crushed"
```

The recipe files name keys, the validation compares keys, and the global ingredient pool holds
keys. The prefix collision check compares the full keys, so a recipe with `WHEAT` and a recipe with
`WHEAT:crushed` are two different recipes and both load, while a real prefix collision is still
rejected.

The alternative — a separate list of prepared materials beside the material list — was rejected
because the matching of the session, the validation of the recipes, and the pool of the ingredients
would then have to know about two shapes of ingredient, and every one of them would have to be
changed twice.

### Decision 7: The preparations are made at vanilla stations

`preparations.yml` declares, for every preparation, the base material, the kind (`crushed` or
`dried`), the station that produces it, the persistent data tag the result carries, and its
optional `item_model`.

A `crushed` preparation is produced by a shapeless recipe at the crafting table and by a
stonecutting recipe at the stonecutter. A `dried` preparation is produced by a smoking recipe with
a cooking time of `100` ticks, so it takes five seconds in a campfire or in a smoker. The result
carries the tag and the model of its preparation, and the tag is what the matcher reads.

Every station is a vanilla one: the plugin adds recipes, never an interface. The alternative — a
command or a menu of the plugin — was rejected because it would put the preparation behind a wall
of the plugin instead of behind the crafting table of the game.

### Decision 8: The recipe book is unlocked once per player

On the first interaction of a player with the brewing machine, the plugin discovers every recipe
with the key `artisanbrewing:prep_*` and every recipe with the key `artisanbrewing:vessel_*` in the
vanilla recipe book of that player, with `player.discoverRecipes`. The flag that says it already
happened lives in the persistent data container of the player, so the discovery runs once per
player and never again.

The alternative — discovering the recipes on every join — was rejected because it would add a
listener to the login path for a result that never changes. The alternative of a custom book was
rejected for the same reason as Decision 7.

## Risks / Trade-offs

- **A cauldron that is filled by rain while a roof is built over it keeps the mark.** The mark is
  cleared when the cauldron empties or breaks, not when the sky closes over it; the player who
  roofs a rain water cauldron keeps the origin until the water is gone.
- **A restart forgets the rain water cauldrons.** That is the price of no second file: the cauldron
  is plain water again after the restart, and the vessels that already hold rain water keep it.
- **A trait is sampled once, so a storm that ends during a long brew still counts.** The sample is
  the contract: the brew carries the world it was made in.
- **The prepared item and the raw item look alike without a model.** Every shipped preparation
  declares an `item_model`; an entry without one is a preparation the player cannot tell apart at
  a glance, and the log says so.
- **The recipe book of a player who never touches the machine stays closed.** The discovery waits
  for the first interaction on purpose, so a server never writes into the book of a player who has
  no business in it.
