# Artisan Brewing

A 100% server-side PaperMC plugin that turns a water cauldron over a heat source into a timed
thermal-extraction brewing station. No client mod, no resource pack, no NMS.

## Quick Start

1. Requirements: PaperMC 26.1+, Java 25.
2. Download the release jar (`artisan-brewing-0.8.5.jar`) from the
   [releases page](https://github.com/Pashinoh/Artisan-Brewing/releases)
   and drop it into `plugins/`.
3. Restart the server. Paper resolves the Kotlin stdlib from Maven Central on first load; an
   air-gapped server must pre-seed `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` and `org.jetbrains:annotations:13.0`
   into the server's `libraries/` cache.
4. Start brewing.

## Player Guide

1. Place a water cauldron on a lit `CAMPFIRE`, `SOUL_CAMPFIRE`, or `MAGMA_BLOCK`.
2. Feed ingredients into the cauldron; the recipe locks when the list matches exactly one recipe.
3. Read the brew by watching the colour, the particles, and the Action Bar state (`Brewing •
   Simmering`, `Brewing • Ready to bottle`, `Ruined • Spoiled`, `Ruined • Burnt`).
4. Pull a bottle with a `GLASS_BOTTLE`. Every sip is a full dose; the lore shows pips (`◉` for
   remaining, `○` for consumed). Pour a bottle into the vessel in your other hand, or decant sips
   back into a glass bottle.

## Preparations and Terroir

- **Crushed preparations** (Crafting Table, Stonecutter): `WHEAT:crushed` can be used in recipes
  like `crushed_honey_tea`. **Dried preparations** (Campfire, Smoker): `APPLE:dried` can be used
  in recipes.
- **Five terroir traits** affect your brew (sampled once at lock, frozen for the session):
  - `NETHER`: speed ×1.25, window ×0.75, +3 score and +0.15 potency (ARTISAN only, cap ×1.40)
  - `RAINWATER`: window ×1.25 (cap ×1.35 with `HIGH_ALTITUDE`)
  - `HIGH_ALTITUDE`: window ×1.25 (if cauldron at or above `terroir.high-altitude-y`, default 200)
  - `FULL_MOON`: +3 score (cap +5 with `THUNDERSTORM`)
  - `THUNDERSTORM`: +3 score (cap +5 with `FULL_MOON`)
  The traits appear in the bottle lore and are printed by `/brew info`.
- **Rain water provenance**: water collected during a storm with open sky is tracked; vessels
  carry `water_origin: rainwater` and can return it to a cauldron.

## Vessels and Aroma

- The **carafe** (glass, brick, honeycomb) holds three sips, the **traveler's flask** (empty carafe,
  leather, copper ingot, amethyst shard) holds six. Craft them in the grid; the flask needs the
  *empty* carafe, a filled one does not work.
- A vessel holds a brew OR clean water, never both. Right-click a water source, a waterlogged block,
  or an idle cauldron with an empty vessel to scoop water; right-click a cauldron with a water
  vessel to pour it back. One click moves liquid once.
- Right-click an item frame that holds a brewed drink to smell it: six motes of daylight and three
  wisps in the tint of the recipe, and a hint on the Action Bar. The inspection is visual only and
  makes no sound. A sneaking player keeps
  the vanilla frame behavior and rotates the frame if it holds a brew. A rapid click is answered once,
  and the frame never rotates on its own.
- Pouring into or scooping into a vessel that holds the opposite liquid type is refused with a
  warning.

## Runtime Files

All files live in `plugins/ArtisanBrewing/`:

| File | Purpose |
| :--- | :--- |
| `config.yml` | Heat speed and window multipliers, steep ratio, high-precision threshold, visual radius, session cap, terroir settings (`terroir.high-altitude-y`) |
| `messages.yml` | Player-facing MiniMessage strings |
| `recipes.yml` | Recipe presets: ingredients, time, window, effects |
| `preparations.yml` | Prepared ingredients: material, kind, stations, tags, item models |
| `vessels.yml` | Vessel presets (`carafe`, `travelers_flask`) with sip limits and crafting recipes |
| `active-sessions.json` | Active `INFUSING` / `BREWING` sessions (schema v2), written on shutdown and consumed on startup |

## Administrator Commands

All commands require the `brewing.admin` permission (operators have it by default).

| Command | Effect |
| :--- | :--- |
| `/brew reload` | Reloads config, messages, recipes, preparations, and vessels |
| `/brew give <recipe> <tier> [player]` | Hands a bottle of the recipe to the player |
| `/brew info` | Prints the payload of the held item |

## Links

- [docs/DESIGN.md](docs/DESIGN.md) — Design and technical specification
- [docs/ROADMAP.md](docs/ROADMAP.md) — Release roadmap
- [CONTRIBUTING.md](CONTRIBUTING.md) — Contributing guide
- [LICENSE](LICENSE) — GNU General Public License v3.0
- [releases page](https://github.com/Pashinoh/Artisan-Brewing/releases)

## License

Artisan Brewing is released under the GNU General Public License v3.0 — see [LICENSE](LICENSE).

## Development

The build, the jar audit, the spec validation, and the smoke test on Paper 26.1.2, 26.2, and 26.3
run on every push and pull request, on Linux and on Windows. A release is published by hand from the
verified artifact.
