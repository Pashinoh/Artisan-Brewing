# Artisan Brewing

A 100% server-side PaperMC plugin that turns a water cauldron over a heat source into a timed
thermal-extraction brewing station. No client mod, no resource pack required, no NMS.

## Overview & Requirements

| Item | Value |
| :--- | :--- |
| Release | `0.8.5-beta.1` — *Sips, Scents & Vessels* |
| Server | PaperMC `26.1+` (declared `api-version: '26.1'`) |
| Java | 25 (Temurin 25+); produced bytecode is class file major version 69 |
| Gradle | Wrapper `9.9.3`, Kotlin DSL (`build.gradle.kts`) |
| Language | Kotlin `2.4.21` (`kotlin("jvm")`), JVM target 25 |
| Runtime library | `org.jetbrains.kotlin:kotlin-stdlib:2.4.21`, declared under `libraries:` in `plugin.yml` and resolved by Paper at plugin load — never shaded into the jar |
| Server-provided library | `it.unimi.dsi:fastutil:8.5.18` (primitive collection maps for the session registry), shipped by Paper in its own runtime library folder — never shaded into the jar |

> **Offline / air-gapped servers.** Paper downloads the declared runtime library from Maven Central on
> first load and caches it under the server's `libraries/` directory. A server with no outbound network
> access must pre-seed `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` and its transitive
> `org.jetbrains:annotations:13.0` into that cache, otherwise the plugin fails to load. The primitive
> collection library is already part of the Paper runtime and needs no extra seeding.

## Downloads

The stable build is `0.8.0` — *The First Steep*. The beta of the next release, `0.8.5-beta.1` —
*Sips, Scents & Vessels*, is published as a GitHub pre-release. Every build is a plain jar: download it
from the [releases page](https://github.com/Pashinoh/Artisan-Brewing/releases) and drop it into the
`plugins` folder of the server.

## Gameplay Summary

- A water cauldron on a lit `CAMPFIRE`, `SOUL_CAMPFIRE`, or `MAGMA_BLOCK` is a brewing station.
- Ingredients are matched in strict sequence; the recipe locks when the list matches exactly one recipe.
- A brew cannot be pulled before `min-steep-ratio` (default `0.5`) of the ideal time has passed.
- A harvest removes **one** water level, so a full cauldron yields up to three bottles from one batch.
- `WEAK` carries only the first recipe effect, `ARTISAN` carries all of them, and a score of 95 or more
  makes the brew `★ High Precision` with 25% longer effects.
- A heated cauldron without a session bubbles quietly, and its clean water can still be taken with a
  bucket or a bottle — or poured back in with a water bucket or a water potion.
- The status word follows the player's crosshair, and active sessions survive a server restart.
- The brew counts down while it simmers — but only for the player who is looking at the cauldron — then
  every ripe-looking tier shows the same `Ready to bottle` word, so the perfect moment has to be read
  from the color, the pitch, and the particles. A brew that burned through its window says `Ruined •
  Burnt`, and a batch spoiled by a wrong ingredient says `Ruined • Spoiled`.
- A hot cauldron scalds the player who stands in it or on its rim: one point of damage, a hiss, and a
  bubble pop. Fire resistance, frost walker boots, and creative or spectator mode spare the player —
  sneaking does not.
- Every effect on a drink shows its HUD icon, its swirl particles, and the dark-gray potion border in
  the inventory, so several drinks can be active at once.
- The machine answers in sound and light: an accepted ingredient splashes, a locked recipe simmers, and
  no text ever names the next ingredient or the matched recipe.
- A drink can be divided into multiple sips; the lore shows pips (`◉` for remaining, `○` for consumed).
- A player can pour a brewed bottle from the off hand into a vessel in the main hand, or decant from
  a vessel into a glass bottle in the off hand. Two-handed interaction: vessel in main hand, bottle
  in off hand. Different brews cannot mix in one vessel.
- Right-clicking an item frame holding a brewed drink shows its aroma: two colored wisps, a quiet
  inhale, and a hint on the Action Bar showing the recipe name, tier, and heat source. Sneak-clicking
  an item frame preserves its vanilla behavior.

The full rules live in [`docs/DESIGN.md`](docs/DESIGN.md) and the normative contract in
[`openspec/specs/`](openspec/specs/).

## Runtime Files

All files live in the plugin data folder `plugins/ArtisanBrewing/`:

| File | Purpose |
| :--- | :--- |
| `config.yml` | Heat speed and window multipliers, steep ratio, high-precision threshold, visual radius, session cap |
| `messages.yml` | Every player-facing MiniMessage string |
| `recipes.yml` | Recipe presets (ingredients, ideal time, window, color, lore, effects) |
| `vessels.yml` | Vessel presets (`carafe`, `travelers_flask`) with sip limits and crafting recipes |
| `active-sessions.json` | Active `INFUSING` / `BREWING` sessions, written on shutdown and consumed (read then deleted) on startup |

## Administrator Commands

All subcommands need the `brewing.admin` permission, which operators hold by default.

| Command | Effect |
| :--- | :--- |
| `/brew reload` | Reloads `config.yml`, `messages.yml`, `recipes.yml`, and `vessels.yml` without a restart. Invalid recipes are skipped and logged. |
| `/brew give <recipe> <tier> [player]` | Hands out a bottle of a loaded recipe. The recipe id is matched case-insensitively, the tier is `WEAK`, `ARTISAN`, or `BURNT` (`RAW` cannot be harvested and is refused), and the target defaults to the sender; the console must name an online player. The bottle is built exactly like a harvested one — same payload, lore, and potion flags — and drops at the target's feet when their inventory is full. |
| `/brew info` | Prints the payload of the item in your main hand — `recipe_id`, `quality`, `score`, `heat_source`, `brewer_name`, and the `ext` entries — so an administrator can debug a bottle. |

Tab completion offers the subcommands, the loaded recipe ids, the tiers, and the online player names.

## Build, Audit & Verification Commands

| Gate | Command | Expectation |
| :--- | :--- | :--- |
| Unit tests | `.\gradlew.bat test --no-daemon` | 104 JUnit 5 tests, 0 failures |
| Build gate | `.\gradlew.bat build --no-daemon` | warnings as errors, unused-import check, jar packaging |
| Jar audit | `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` | `OVERALL: PASS` — no shaded libraries, no `net/minecraft` references |
| Cross-version load | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` | Paper 26.1.2, 26.2, and 26.3 all `PASS` |
| Spec validation | `openspec validate --all --strict` | 3 specs passed, 0 failed |

```powershell
# Compile with allWarningsAsErrors, run checkUnusedImports, execute the JUnit 5 test suite
.\gradlew.bat build --no-daemon

# Verify the jar carries 0 shaded libraries and 0 net/minecraft references
powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1

# Automated cross-version load test on Paper 26.1.2, 26.2, and 26.3
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

`.\gradlew.bat build --no-daemon` fails the build on any compiler warning (Kotlin
`allWarningsAsErrors = true`), on any unused import (the `checkUnusedImports` Gradle task, since
Kotlin ships no built-in lint for them), and on any failing test.

The test suite holds only fast, pure-domain JUnit 5 tests with no server mocking: the extraction
curve and quality tiers, recipe matching and the ingredient pool, the spoiled state, the station
geometry and scald rules, the payload schema, session persistence, and the packed coordinates.

## Smoke Test Criteria & Server Baseline

`scripts\smoke-test.ps1` downloads each Paper build, starts it with the plugin installed, polls the
server log, then stops the server. Servers start with `-Doshi.util.wmi.timeout=2000` so a stalled
host WMI service cannot hang Paper 26.1.2 during its crash-report preload.

**PASS** requires both of:

1. The server log contains `Artisan Brewing active`.
2. The server log contains no `Error occurred while enabling` and no `Could not load`.

**FAIL** when the plugin does not report active within 180 seconds per version, when the plugin log
contains an error, or when the Paper download fails. A failing run also names the server exit code
when it is unexpected (anything other than `0`, `1`, or `-1` — Paper returns `1` on a clean
shutdown).

Each version runs in its own server directory with a minimal baseline:

```properties
online-mode=false
level-type=flat
view-distance=4
simulation-distance=4
spawn-protection=0
max-players=1
server-port=25566          # 25565 + version index + 1
```

Per-version server logs are written to `build\smoke-logs\<version>.log`.

## Navigation

- [`docs/DESIGN.md`](docs/DESIGN.md) — design and technical specification: gameplay mechanics, state
  machine, extraction math, payload schema, package layout, and the Paper 26.x compatibility appendix.
- [`docs/ROADMAP.md`](docs/ROADMAP.md) — the release plan from v0.8.0 *The First Steep* to v1.0.0
  *The Open Guild*, with the cross-cutting decisions and the architectural guardrails.
- [`CHANGELOG.md`](CHANGELOG.md) — the released versions and what changed in them.
- [`openspec/specs/`](openspec/specs/) — the normative behavioral contract. Every requirement has
  scenarios, and the specs win over the design document on any conflict.

## License

Artisan Brewing is released under the GNU General Public License v3.0 — see [`LICENSE`](LICENSE).
