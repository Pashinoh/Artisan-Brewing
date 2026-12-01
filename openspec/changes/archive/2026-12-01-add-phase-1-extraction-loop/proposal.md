# Proposal

## Why

GDD v1.3 locked Phase 1 (*Timed Thermal Extraction & Harvest*) with the right scope, but it was not deterministic and not verified against Paper 26.x yet. Three problems that block implementation and testing:

1. **Ambiguous recipe matching model.** The *strict prefix match* rule does not determine which recipe is used when one ingredient list becomes a prefix of another, so `recipes.yml` that is syntactically valid can produce brew that cannot be predicted.
2. **Unverified API assumptions.** Some things mentioned in GDD are not in `paper-api` 26.1 (e.g. `org.bukkit.block.Cauldron`, the class `EnchantmentGlintOverride`), and there is no `api-version`/baseline API policy making the plugin run on 26.1, 26.2, and 26.3.
3. **Core edge cases not defined.** Chunk unload, harvest while state `INFUSING`, dead heat source in middle of brew, water level requirement, per-chunk cauldron cap, and `score` definition have no rules — so Acceptance Criteria §5.2 cannot be tested.

## What Changes

- Setting **deterministic recipe matching model**: session stays `INFUSING` until the ingredient list matches exactly one recipe, recipe locks when that happens, and extraction timer starts measured from when the recipe locks. `RecipeRegistry` rejects `recipes.yml` that loads ingredient lists that are prefixes of each other.
- Completing **state machine and edge cases**: harvest while `INFUSING` is rejected without consuming bottle, dead/missing heat source in middle of brew advances the session, **chunk unload does not delete the brewing session** (player ingredients are not lost), water level requirement and per-chunk cauldron cap behavior are defined.
- Defining **`score`** (0–100, closeness to ideal) as a consistent numerical basis aligned with quality tier and Update 1.5 roadmap.
- Setting **26+ support policy**: compilation baseline `paper-api` 26.1 (lowest supported version), `api-version: '26.1'`, ban on using APIs newer than baseline or deprecated APIs, Adventure from the server bundle, and multi-version smoke test 26.1 / 26.2 / 26.3.
- Updating **GDD §2–§5** (§1–§3 roadmap stay) to be narrative documents aligned with the spec in this change, including API name corrections and adding scenario-based acceptance criteria and test strategies.
- Adding **scenario-based acceptance criteria** (invalid config/recipe, prefix policy, chunk unload, harvest `INFUSING`, concurrency, multi-version smoke test).

## Capabilities

### New Capabilities

- `brew-extraction-loop`: cauldron-based brewing cycle — state machine, ingredient matching, thermal extraction curve, quality tier, harvest, cancellation, and isolation rules for vanilla interactions.
- `brew-recipe-data-model`: `recipes.yml` schema, recipe validation rules, versioned PDC payload on beverage items, and data evolution without breaking old items.
- `brew-platform-compat`: runtime and build policy for Paper 26.x — `api-version`, baseline API, API usage constraints, and cross-version test matrix.

### Modified Capabilities

_(empty — no capability established yet in `openspec/specs/`.)_

## Impact

- **Documentation**: `docs/GDD-Artisan Brewing-Plugin.md` v1.3 → v1.4 (§2–§5 rewritten following spec in this change; §1 and §3 roadmap stay).
- **New project**: no code, build file, or resources. This change sets ground rules; Phase 1 implementation is the next step.
- **Target runtime**: Paper 26.1+ (API baseline 26.1), Java 25, Gradle Kotlin DSL, `xyz.jpenilla.run-paper` 3.1.0.
- **Data**: `recipes.yml`, `config.yml`, `messages.yml`, and PDC payload `brewing:payload` v1.