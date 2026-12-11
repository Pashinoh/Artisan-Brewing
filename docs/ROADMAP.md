# Artisan Brewing — Roadmap

**Contract:** `openspec/specs/` is the **sole normative source**. `docs/DESIGN.md` and this
roadmap are narrative: they explain the shape of the work, they never override a spec. When the
two disagree, the spec wins and this document is the one that is wrong.
**Baseline:** PaperMC 26+ (`api-version: '26.1'`), Java 25, Kotlin 2.4.21, Gradle 9.9.3, zero NMS,
zero deprecated APIs.

**Legend**

| Tag | Meaning |
| :--- | :--- |
| `[Verified]` | Shipped, covered by the specs, and passing every gate |
| `[Next]` | Specified closely enough to build next |
| `[Planned]` | Shape is agreed, details still open |
| `[Exploratory]` | An idea worth keeping in view, not a commitment |

---

## v0.8.0 — *The First Steep* `[Verified]`

The whole machine in one release: a water cauldron over a heat source becomes a timed
thermal-extraction station.

- **Loop.** `IDLE → INFUSING → BREWING → HARVESTED`, with `RUINED` (a wrong pool ingredient) and
  `BURNT` (over-extraction) as the two spoiled exits.
- **Curves.** `System.nanoTime()` only — never wall-clock — with per-heat-source speed and window
  multipliers and a symmetric score around the ideal instant.
- **Harvest.** Three bottles from one full cauldron, one water level each, effects built with
  `ambient = false`, `particles = true`, `icon = true`.
- **Status.** `Ruined • Spoiled` for a ruined batch, `Ruined • Burnt` for a burnt one, each with its
  own refusal text.
- **Heat.** Standing in or on the rim of a hot cauldron scalds; only fire resistance, frost walker,
  and creative or spectator are spared.
- **Persistence.** `active-sessions.json` with consume-on-load, so a crash can never restore a batch
  twice.
- **Admin.** `/brew reload`, `/brew give <recipe> <tier> [player]`, and `/brew info`.
- **Support.** Full Paper 26+ support: releases 26.1 through 26.3 are covered by the automatic
  smoke test, and any newer 26.x release still loads with a warning.

## v0.8.5 — *Sips, Scents & Vessels* `[Verified]`

A bottle becomes a portion, a portion can be smelled, and the vessel decides the portion.

- **Multi-Sip.** `sips_left` and `sips_total` in the payload `ext`. A sip is one full dose, so the effect time of a drink is never divided and never cut down. The lore shows pips (`◉` for remaining, `○` for consumed), never seconds, and the number of pips of a vessel is the capacity of its preset.
- **The calibration of the score and the duration.** The score follows its tier band: a burnt or ruined brew has no score, a weak brew scores 40 to 69, and an artisan brew 70 to 100. The duration of an artisan brew follows its score, from 0.90 to 1.25 times the length of the recipe, without a gap, and the high precision mark is only a mark.
- **Aroma Inspection.** Right-clicking an `ITEM_FRAME` or `GLOW_ITEM_FRAME` that holds a brewed drink
  shows six motes of daylight and three wisps in the tint of the recipe and shows a hint on the Action
  Bar. The inspection is visual only and makes no sound. The frame never rotates unless the player sneaks. A rapid
  click is answered once, a 500 millisecond cooldown holds the feedback back while the frame stays
  locked, an unknown recipe answers with a readable name and a warm amber color, and the built-in
  fallback ensures the hint is shown even when the server's messages file predates the key or empties
  it. The answer comes from the frame change event alone, so the motes, the wisps, and the
  hint can never be answered twice for one click.
- **Vessels.** The shipped `vessels.yml` defines two presets: `carafe` (at most 3 sips, 1 sip per
  poured bottle) and `travelers_flask` (at most 6 sips, 1 sip per poured bottle). Each has a crafting
  recipe under `artisanbrewing:vessel_<id>`, and an ingredient may be `vessel:<id>`, so the traveler's
  flask is crafted from the empty carafe. Pouring and decanting are two-handed and work with either
  hand holding the vessel. A different recipe is refused, a different quality dilutes to the weak tier,
  the score and the duration of every effect are the weighted average cut down, a partly drunk bottle
  is refused, a refused transfer cancels the click, and one click moves liquid once. A vessel stores
  clean water instead of refusing water entirely: it takes a pip from a source or an idle cauldron and
  gives it back to a cauldron.
  Water and brew never share a vessel. An empty vessel grants no effect and cannot be drunk.
  The brewing station refuses a vessel with a hint to bottle the brew first.
- **CI pipeline.** GitHub Actions runs the build, the jar audit, the spec validation, and the smoke
  test on Paper 26.1.2, 26.2, and 26.3 for every push and pull request, on Linux and on Windows. A
  release is published by hand from the verified artifact.

## v0.9.0 — *Terroir & Mortar* `[Verified]`

Where the water came from changes the brew, and preparation changes the ingredient.

- **Modifier pipeline.** Ordered and capped inside `ExtractionEngine`. The pipeline is sampled
  **once**, at recipe lock, and frozen into `ext.env` so a batch cannot change its own rules.
  `active-sessions.json` moves to schema v2 to carry it.
- **Origins.** Sky-exposed rainwater origin tracked in a per-world `LongOpenHashSet` in memory;
  no file is written. A vessel carries `water_origin: rainwater` when it scoops from such a cauldron.
  The altitude threshold `terroir.high-altitude-y` (default 200) and a Nether speed-versus-window trade-off.
- **Weather.** Lunar phase and thunderstorm category bonuses, capped at +5 score total.
- **Preparation.** Grinding through a Crafting Table or Stonecutter, and drying through a Campfire or
  Smoker, both behind one `IngredientMatcher` abstraction so the session rules stay untouched.
  Discovery happens once per player on the first station interaction, resolving keys
  `artisanbrewing:prep_*` and `artisanbrewing:vessel_*` from the recipe book.

## v0.9.5 — *Almanac & Cellar* `[Planned]`

Memory for the brewer and age for the barrel.

- **Ownership.** The session `owner_uuid` is separate from whoever harvests it.
- **Almanac.** A Brewing Almanac in player PDC, rendered with `Player#openBook`. It hints at a
  recipe without ever printing the ideal second count. An external unlock service and the admin
  command `/brew unlock <player> <recipe>` open recipes for quest and dungeon integrations.
- **Discoveries.** A RAM-cached `discoveries.json` powers a First Discovery notice.
- **Naming.** `/brew name <name>` names an `ARTISAN` brew.
- **Cellar.** Lazy wall-clock aging in opt-in `BARREL`s. `ext.casked_at_epoch` is stamped when the
  bottle goes into a player inventory or a hopper and evaluated on `InventoryOpenEvent`. A bottle
  that over-aged warns instead of being destroyed in silence.
- **Mastery.** A per-player counter that widens the ideal window.

## v0.9.8 — *Feast & Glaze* `[Planned]`

Looks and taste.

- **Models.** Per-tier (`WEAK`, `ARTISAN`, `BURNT`) and per-vessel custom models through `item_model`
  and `custom_model_data`, falling back to the vanilla `PotionMeta` RGB colour.
- **Pairing.** Optional and lightweight: Culinary Pairing hints and a bottle-counted Palate Fatigue
  on `PlayerItemConsumeEvent`.

## v1.0.0 — *The Open Guild* `[Planned]`

- **Frozen schema.** The payload `ext` schema stops moving.
- **API.** `ArtisanBrewingAPI` is exposed through Paper's `ServicesManager`, built incrementally
  behind `api/` interfaces that start at v0.8.5. The API reads brew PDC attributes (`quality`,
  `score`, `owner_uuid`, `potency_bonus`) and lets other plugins subscribe to the lifecycle events
  `BrewHarvestedEvent`, `BrewSippedEvent`, and `FirstDiscoveryEvent`.

---

## Cross-Cutting Decisions

| # | Decision | Why |
| :--- | :--- | :--- |
| D1 | `owner_uuid` is separate from the harvester | Starting a batch and taking a bottle are different acts; naming and aging belong to the owner |
| D2 | The modifier pipeline is ordered, capped, and sampled once at recipe lock | A batch must not change its own rules halfway through, and no modifier may run away |
| D3 | A sip carries the full undivided dose of its bottle | A vessel holds several doses of one brew, and no pour or decant ever cuts the power of a brew |
| D4 | Every new payload field is registered in `ext` | The schema version stays `v: 1` and old items keep parsing |
| D5 | Extraction uses `System.nanoTime()`, aging uses wall-clock | A brew must survive a restart; a cask must age while the server is down |
| D6 | Prepared ingredients match through one `IngredientMatcher` | Grinding and drying must not touch the session rules, and other plugins need the same door |
| D7 | An unknown vessel falls back to the plain `GLASS_BOTTLE` | A missing config never produces a broken item |
| D8 | A vessel stores clean water | A vessel is a container for liquids, and the plugin takes water over itself rather than leaving the vessel to vanilla |
| D9 | A cask ages only inside an opt-in `BARREL` | Nothing changes a bottle without the player asking for it |

## Architectural Guardrails

- **Diegetic-First UX.** The machine answers in sound, particles, and liquid colour. Text never
  names the next ingredient, the matched recipe, or the ideal second.
- **Bounded Tick Cost.** The visual task does a constant amount of work per player and per cauldron,
  reads the world list once, and caches every particle tint and message component.
- **Zero-Bloat Persistence.** Files hold only what a restart genuinely needs, in plain JSON with a
  version, and a corrupt file is ignored instead of fatal.
- **Pure Domain Core.** The extraction curve, the tiers, the score, and the payload are plain Kotlin
  with no server dependency, so they are testable without a running server.
- **Safe-by-Default Persistence.** A session is written on disable and consumed on load, a missing
  file is normal, and nothing is destroyed without a warning.
