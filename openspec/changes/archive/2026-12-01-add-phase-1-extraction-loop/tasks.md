# Tasks

## 1. Toolchain and build scaffold

- [x] 1.1 Create `settings.gradle.kts`, `build.gradle.kts`, and `gradle.properties` with Java toolchain 25, `compileOnly("io.papermc.paper:paper-api:26.1.+")`, plugin `xyz.jpenilla.run-paper` version 3.1.0, no shading Adventure — verify: `./gradlew build` completes without errors and `./gradlew dependencies` shows no adventure-api as a separate dependency
- [x] 1.2 Install Gradle wrapper (Gradle distribution 9.x) since Gradle not installed on this machine — verify: `./gradlew --version` outputs and runs same build as 1.1
- [x] 1.3 Write `src/main/resources/plugin.yml` with `api-version: '26.1'`, `main: com.server.brewing.BrewingPlugin`, command `/brew` with permission `brewing.admin` — verify: plugin registered under `/plugins` after server start
- [x] 1.4 Write entry point `BrewingPlugin` that registers listeners, visual task, and command — verify: log "Artisan Brewing active" appears on server start without errors

## 2. Cauldron placement spike (implementation gate)

- [x] 2.1 Run local server and test placing `CAULDRON` above `CAMPFIRE`, above `SOUL_CAMPFIRE`, and above `MAGMA_BLOCK` — verify: test results (success or rejection) written to `docs/spike-cauldron-placement.md`
- [x] 2.2 If vanilla rejects cauldron placement above campfire, revise requirement "Valid brewing station" in spec `brew-extraction-loop` and GDD §2.1 to adjacent-cauldron-with-stove-marker model, then drop revision into task list — verify: `openspec validate add-phase-1-extraction-loop` passes without errors

## 3. Contract document (GDD v1.4)

- [x] 3.1 Rewrite `docs/GDD-Artisan Brewing-Plugin.md` §2–§5 following spec: state machine and edge cases (recipe locks on exact match, chunk unload preserves session, harvest while `INFUSING` rejected, water level requirement, per-chunk cauldron cap), extraction curve and score formula, PDC payload v1, and 26+ policy (`api-version: '26.1'`, compile baseline 26.1, deprecated API ban, Adventure from server bundle) — verify: GDD contains mapping table of each spec requirement to GDD section
- [x] 3.2 Correct API claims disproved in GDD: `org.bukkit.block.Cauldron` replaced with block data reading `Levelled`, `EnchantmentGlintOverride` replaced `ItemMeta#setEnchantmentGlintOverride(Boolean)`, target written as baseline 26.1 with support range 26.x, and Adventure written from server bundle — verify: `Select-String` on GDD finds no `org.bukkit.block.Cauldron` or `EnchantmentGlintOverride` as class names
- [x] 3.3 Add Acceptance Criteria §5 as scenario table (invalid preset, prefix rejection, chunk unload, harvest `INFUSING`, cancellation, radius cap, multi-version smoke test) with layered test strategy — verify: each table row has command or verification step
- [x] 3.4 Update GDD header to version 1.4 with date and note that OpenSpec is behavior contract while GDD is narrative document — verify: header contains version, date, and note

## 4. Data and configuration layer

- [x] 4.1 Implement `RecipeRegistry` that loads `recipes.yml` and validates unique IDs, known materials, ingredient count 2–3, ideal and window duration, and rejects presets with prefix relationships — verify: unit test `RecipeRegistryTest` passes, including prefix rejection cases with error mentioning both recipe IDs
- [x] 4.2 Implement `PluginConfig` (`visual-task-interval-ticks`, `max-active-cauldrons-per-chunk`, `heat-multipliers`, `visual-radius-blocks`) and `MessageConfig` using MiniMessage — verify: unit test loads defaults and overrides, and no message strings hardcoded in plugin classes
- [x] 4.3 Implement PDC payload `brewing:payload` version 1 (JSON with `recipe_id`, `quality`, `score`, `brewer_uuid`, `brewer_name`, `brewed_at_epoch`, `heat_source`, empty `ext`) with reader rejecting foreign versions and corrupted payloads — verify: unit test round-trip passes and corrupted payload cases do not throw
- [x] 4.4 Provide example `recipes.yml`, `config.yml`, and `messages.yml`: three recipes without prefix, `INFUSING` status messages, radius limit messages, and rejection messages — verify: plugin starts loading all three files without errors and `/brew reload` reloads without restart

## 5. Extraction engine

- [x] 5.1 Implement `ExtractionEngine` for effective extraction time, quality tier (WEAK, ARTISAN, BURNT), and closeness-to-ideal score — verify: unit tests cover before-ideal bound, ripening window bound, 0.75 and 1.4 multipliers, and score 100 at ideal second
- [x] 5.2 Ensure all time calculations use monotonic clock `System.nanoTime()` — verify: code search finds no `currentTimeMillis` in brewing time logic

## 6. Session state and registry

- [x] 6.1 Implement `BrewState` and `BrewContext` (position, collected ingredients, heat source, monotonic time marker, ripening window entered flag) — verify: unit test state transitions `INFUSING` to `BREWING`, then `HARVESTED` or `RUINED`
- [x] 6.2 Implement `ActiveCauldronRegistry` storing sessions by coordinate, counting sessions per chunk, and not removing session on chunk unload — verify: unit test proves unload chunk does not remove entry and per-chunk cap rejects new sessions
- [x] 6.3 Implement ingredient matching rules: collected ingredient list must match exactly one recipe to lock recipe, otherwise session becomes `RUINED` — verify: unit tests for correct ingredients, wrong ingredients, and third ingredient on two-ingredient recipe — result: `RecipeMatchingTest` 6 tests pass

## 7. Interaction and listeners

- [x] 7.1 `CauldronInteractListener` cancels all vanilla interactions on brewing station, including bottle, bucket, items, empty hand — verify: manual on server, water level does not change when using bottle or bucket
- [x] 7.2 Apply ingredient rules on interaction: consume valid ingredient, open `INFUSING` session, lock recipe on exact match, and move to `RUINED` on mismatch — verify: manual on server for valid and invalid ingredients, aligned with unit tests 6.3
- [x] 7.3 Implement harvest with `GLASS_BOTTLE` giving beverage item, changing cauldron to `Material.CAULDRON`, and deleting session; harvest while `INFUSING` rejected without consuming bottle — verify: manual on server for both cases
- [x] 7.4 Implement session cancellation on cauldron break, heat source break, empty `BUCKET` use, or heat source going out, with ingredients still consumed and sound and particle effects — verify: manual on server for all four triggers
- [x] 7.5 Handle `CauldronLevelChangeEvent` to provide feedback that brewing station is active when player fills cauldron — verify: manual on server, message appears after bottle fills cauldron
- [x] 7.6 Implement `CauldronVisualTask` with phase particles, bell sound once when ripening window first reached, radius-limited particles and sound, and sweep cancels session if cauldron gone or heat source dead — verify: manual on server, bell does not repeat each tick and sweep covers cauldron removed without break event

## 8. Result item and commands

- [x] 8.1 Implement `BeverageFactory` with RGB color `PotionMeta` (WEAK pale, ARTISAN rich, BURNT murky brown), MiniMessage lore with brewer name, PDC payload v1, potion effect per tier, and optional visual fields `item_model` / `custom_model_data` — verify: unit test metadata passes and manual, effect matches tier — result: `BeverageFactoryTest` 3 tests pass; optional visual uses `setItemModel` + `setCustomModelDataComponent` (not deprecated API)
- [x] 8.2 Implement `/brew reload` with permission `brewing.admin` to reload `config.yml`, `messages.yml`, `recipes.yml` — verify: manual on server, changed presets load without restart
- [x] 8.3 Display session status on Action Bar from `messages.yml` for `INFUSING` (needed ingredients) and `BREWING` (tier and remaining time) — verify: manual on server, status messages match session state — result: `showInfusing` displays next ingredient at index `ingredients().size()` (sublist of same two indices always empty)

## 9. Compatibility and cross-version integration

- [x] 9.1 Set up automated smoke test running Paper 26.1, 26.2, and 26.3 then ensuring plugin loads and plugin classes execute without errors — verify: smoke test command exits with status 0 and logs for each version saved — result: exit 0, all three versions PASS (run 1 Dec 2026 00:18–00:27); monitor reads `logs/latest.log` Paper, not stdout pipe, so `stop` command does not deadlock
- [x] 9.2 Add runtime warning if server version newer than highest tested version — verify: warning log contains server version number when run on 26.3
- [x] 9.3 Audit plugin jar: no Adventure library bundled into plugin and no references to server internal implementation packages — verify: jar listing and bytecode search clean
- [x] 9.4 Document list of forbidden APIs with sources in `docs/compat-26x.md` — verify: file contains three `PotionMeta` methods marked deprecated-for-removal with source links — result: 5 methods `PotionMeta` identified `forRemoval=true` from bytecode paper-api 26.1.2 (`setBasePotionData`, `getBasePotionData`, `hasCustomName`, `getCustomName`, `setCustomName`), plus `setMainEffect` as deprecated without `forRemoval`
- [x] 9.5 Align GDD v1.4 with final implementation (class names, config keys, messages) and ensure no stale API claims remain — verify: cross-review GDD against code and spec, with `Select-String` clean of class names not in paper-api 26.1.2

## Workflow follow-up

- Run `openspec validate add-phase-1-extraction-loop` and `openspec status --change add-phase-1-extraction-loop --json` after all tasks complete to ensure planning complete.
- Plugin code executed via workflow apply (`openspec apply`), not within explore.
- Archive change only after implementation verified, then `openspec list --specs` shows three new capabilities.