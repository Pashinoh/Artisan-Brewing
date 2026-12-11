# Tasks

## Fase 1 — The provenance of the water

- [x] 1.1 Track the rain water cauldrons in memory: add a `LongOpenHashSet` of packed positions per world to `ActiveCauldronRegistry`, with a mark, a clear, and a lookup, and write no file — verify: the registry test asserts the mark, the clear, and the lookup
- [x] 1.2 Mark a cauldron only on a natural fill during a storm under the open sky: listen to `CauldronLevelChangeEvent`, require the reason `NATURAL_FILL`, `world.hasStorm()`, and `getHighestBlockYAt(location) <= cauldron.y` — verify: the listener test asserts the mark for a storm fill and no mark for a dripstone fill, a fill without a storm, and a bucket fill
- [x] 1.3 End the mark when the cauldron empties, is broken, or receives water that is not rain water — verify: the listener test asserts the clear for an empty cauldron, a broken cauldron, and a bucket fill
- [x] 1.4 Carry the origin in the vessel: record `water_origin` with the value `rainwater` in the extension object of the payload of a vessel that scoops from a rain water cauldron, and leave it out for plain water — verify: the payload test and the transfer test assert the entry and its absence
- [x] 1.5 Keep the origin through a pour and a decant, drop it in a mix with plain water, and give it back to an empty cauldron — verify: the transfer test asserts all four cases

## Fase 2 — The core of the terroir

- [x] 2.1 Write the pure sampler: a trait set of `NETHER`, `RAINWATER`, `HIGH_ALTITUDE`, `FULL_MOON`, and `THUNDERSTORM`, sampled from the world, the cauldron, and the rain water mark — verify: the unit test asserts every trait and its absence
- [x] 2.2 Clamp the modifiers in the pure domain: window ×1.25 per timing trait with a total of ×1.35, score +3 per quality trait with a total of +5, speed ×1.25 and window ×0.75 for the nether, potency +0.15 for the nether — verify: the unit test asserts every single trait and every combination
- [x] 2.3 Sample once at the lock and freeze the sample with the session, and apply it to the whole session — verify: the session test asserts that a trait sampled at the lock survives the session and that a later weather change does not change it

## Fase 3 — The payload and the session file

- [x] 3.1 Write the `env` entry into the extension object of the payload of every bottle of a session, with the traits and their modifiers, and keep the schema version at `1` — verify: the factory test asserts the entry and the version
- [x] 3.2 Read the `env` entry back, and add the score bonus and the potency bonus of the sample inside the band of the tier — verify: the extraction test asserts the weak band stays at or below `69` and the artisan band stays between `70` and `100`
- [x] 3.3 Cap the potency of the nether at `1.40` — verify: the factory test asserts the multiplier of a perfect artisan brew of the nether
- [x] 3.4 Move `active-sessions.json` to the schema version `2`, store the sample with every session, and read a file of the previous version with an empty environment — verify: the persistence test asserts the round trip, the restore, and the read of a version `1` file

## Fase 4 — The feedback of the traits

- [x] 4.1 Answer the lock with the particles of the traits: two particles per trait, three for a single trait, never more than nine, with a spread of `0.18` — verify: the listener test asserts the particle types, the counts, the spread, and the silence without a trait
- [x] 4.2 Name the traits in one qualitative lore line of the finished brew, without a number — verify: the factory test asserts the line and its absence
- [x] 4.3 Print every field of the `env` entry in the output of `/brew info`, one field per line — verify: the command test asserts the fields of the sample

## Fase 5 — The prepared ingredients

- [x] 5.1 Load `preparations.yml` with the material, the kind, the stations, the tag, and the model of every preparation, and skip a faulty entry with a log — verify: the registry test asserts a loaded entry and a skipped entry
- [x] 5.2 Write the matcher: the key of a raw item is its material, the key of a prepared item is its material and its kind separated by a colon — verify: the matcher test asserts both keys and an item with an unknown tag
- [x] 5.3 Compare the full keys in the validation of the recipes and hold the full keys in the global ingredient pool — verify: the registry test asserts that a raw and a prepared variant of one material load together and that a true prefix is still rejected
- [x] 5.4 Produce a `crushed` preparation at the crafting table and at the stonecutter, and a `dried` preparation at the campfire and at the smoker after `100` ticks, with the tag and the model of the preparation — verify: the recipe test asserts the recipes and their result
- [x] 5.5 Brew with a prepared ingredient: match the collected item against the full key of the recipe — verify: the matching test asserts the lock with the prepared item and the refusal of the raw item

## Fase 6 — The recipe book

- [x] 6.1 Discover the recipes `artisanbrewing:prep_*` and `artisanbrewing:vessel_*` in the vanilla recipe book with `player.discoverRecipes` on the first station interaction of a player — verify: the listener test asserts the discovered keys
- [x] 6.2 Remember the discovery once per player in the persistent data container of the player, and open no interface — verify: the listener test asserts that a second interaction discovers nothing again

## Fase 7 — The documents and the gates

- [x] 7.1 Add the resource `preparations.yml`, the message key of the terroir line, and the configuration key `terroir.high-altitude-y` with its default — verify: the plugin test asserts that the resource ships and that the default is read
- [x] 7.2 Sync `docs/DESIGN.md`, `docs/ROADMAP.md`, `CHANGELOG.md`, and `README.md` with the provenance, the traits, and the preparations — verify: the documents name the five traits, the caps, and the stations, and carry no stale statement
- [x] 7.3 Run the four gates: `.\gradlew.bat clean build --no-daemon`, `scripts\audit-jar.ps1`, `scripts\smoke-test.ps1`, and `openspec validate --all --strict` — verify: the build is successful with zero warnings, the audit passes, the smoke test passes on Paper 26.1.2, 26.2, and 26.3, and the spec validation reports zero failures
- [x] 7.4 Move the delta specs into `openspec/specs/` and archive the change — verify: the live specs carry the requirements of the change and `openspec validate --all --strict` still reports zero failures
