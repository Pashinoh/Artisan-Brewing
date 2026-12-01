# Tasks

## 1. Build and plugin metadata

- [ ] 1.1 Replace the `java` plugin with `kotlin("jvm") version "2.4.21"` in `build.gradle.kts`, add `kotlin { jvmToolchain(25) }` with `compilerOptions { allWarningsAsErrors.set(true) }`, remove the now-redundant `java { toolchain { … } }` block, and drop the `tasks.withType<JavaCompile>` `-Xlint:all -Werror` block — verify: `.\gradlew.bat build --no-daemon` resolves the Kotlin plugin and reports `compileKotlin` using JDK 25 (`java.toolchain` is 25)
- [ ] 1.2 Set `version = "0.1.0"` in `build.gradle.kts` — verify: `.\gradlew.bat properties --no-daemon` reports `version: 0.1.0`, and the built artifact file name contains `0.1.0`
- [ ] 1.3 Add `libraries:\n  - org.jetbrains.kotlin:kotlin-stdlib:2.4.21` to `src/main/resources/plugin.yml`, leaving the existing `${version}` token and all other keys untouched — verify: `.\gradlew.bat processResources --no-daemon` produces `build/resources/main/plugin.yml` containing the `libraries` list, and `PluginDescriptionFile` parses it as a list of size 1
- [ ] 1.4 Confirm `kotlin-stdlib` resolves at runtime rather than being bundled — verify: `.\gradlew.bat dependencies --configuration runtimeClasspath --no-daemon` shows `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` → `org.jetbrains:annotations:13.0`, and the built jar contains no `org/jetbrains/**` entries
- [ ] 1.5 Rewrite the `checkUnusedImports` Gradle task for Kotlin: scan `src/main/kotlin` and `src/test/kotlin` for `**/*.kt`, match `import` lines with an optional `as` alias (use the alias as the referenced name), skip star imports, exclude `import` and `package` lines from the body scan, and keep the task wired into `check` — verify: the task passes on the current sources, and a scratch Kotlin file with a dead import makes the build fail while a file using an aliased import passes

## 2. Port the pure logic layer

- [ ] 2.1 Port `engine/QualityTier.java` to `src/main/kotlin/com/server/brewing/engine/QualityTier.kt` as an `enum class` with `WEAK`, `ARTISAN`, `BURNT` — verify: it compiles and the constant names are unchanged
- [ ] 2.2 Port `engine/HeatSource.java` to `HeatSource.kt` as an `enum class` with a constructor taking `Material` and `defaultMultiplier`, a `byMaterial` companion function returning `HeatSource?`, and the same multipliers (1.0 / 0.75 / 1.4) — verify: it compiles and `byMaterial` returns null for an unrelated material
- [ ] 2.3 Port `state/BrewState.java` to `state/BrewState.kt` as an `enum class` with `INFUSING`, `BREWING`, `RUINED`, `HARVESTED` — verify: it compiles with the same constant names
- [ ] 2.4 Port `engine/ExtractionEngine.java` to `engine/ExtractionEngine.kt` preserving `effectiveElapsedSeconds`, `tier`, and `score` exactly, including the `1_000_000_000.0` divisor, the `<` vs `<=` boundary between `WEAK` and `ARTISAN`, and the `Math.round` score formula — verify: `ExtractionEngineTest` passes with its original assertions unchanged
- [ ] 2.5 Port `state/BlockKey.java` to `state/BlockKey.kt` as a `data class BlockKey(world: UUID, x: Int, y: Int, z: Int)` keeping the `chunkX()` / `chunkZ()` helpers — verify: it compiles and the accessors return the same values as the Java record

## 3. Port the configuration and payload layer

- [ ] 3.1 Port `config/Recipe.java` to `config/Recipe.kt` as a `data class` with `itemModel: String?` and `customModelData: Int?`, keeping `MIN_INGREDIENTS` / `MAX_INGREDIENTS` and the `matchesExactly` / `startsWith` prefix logic — verify: `RecipeMatchingTest` and `RecipeRegistryTest` pass with their original assertions
- [ ] 3.2 Port `config/PotionEffectSpec.java` to `config/PotionEffectSpec.kt` as a `data class` with `resolveType` and `keyOf` returning nullable types, keeping the `Registry.EFFECT` lookup and the `NamespacedKey` parsing — verify: it compiles and resolves an effect type by name the same way the Java version did
- [ ] 3.3 Port `config/PluginConfig.java` to `config/PluginConfig.kt` as a `data class` keeping the three default constants, the `EnumMap` heat-multiplier load with the same clamping, and `multiplier()` falling back to the enum default — verify: `PluginConfigTest` passes with its original assertions
- [ ] 3.4 Port `config/MessageConfig.java` to `config/MessageConfig.kt`, keeping MiniMessage rendering, the missing-key fallback to `Component.text(key)`, and the `TagResolver` varargs — verify: it compiles and the `get` / `render` / `send` / `actionBar` signatures still accept a placeholder resolver
- [ ] 3.5 Port `config/RecipeRegistry.java` to `config/RecipeRegistry.kt`, preserving the `Match` enum, `MatchResult` and `LoadResult` as data classes, the `InvalidRecipeException` with `serialVersionUID = 1L` in a `private companion object`, the exact error strings, the duplicate-id check, the pairwise prefix-ambiguity rejection that removes both recipes, the ingredient-count bounds, the color hex parsing, and the optional `item_model` / `custom_model_data` handling — verify: `RecipeRegistryTest` passes with its original assertions, and the error strings for a duplicate id, a bad ingredient count, an unknown material, an invalid color hex, and a prefix conflict are byte-identical to the Java output
- [ ] 3.6 Port `config/BrewPayload.java` to `config/BrewPayload.kt` as a `data class` with `recipeId`, `quality`, `brewerUuid`, `brewerName`, `heatSource`, and `ext` all nullable and **no default values**, keeping the `@SerializedName` keys, `CURRENT_VERSION = 1`, the `serializeNulls` Gson instance, `toJson`, the `parse` rejection of blank / corrupt / unknown-version input, and `qualityTier()` returning `QualityTier?` — verify: `BrewPayloadTest` passes with its original assertions, and the serialized JSON for a populated payload, an all-null payload, and a payload parsed from `{"v":1}` is byte-identical to the Java record's output
- [ ] 3.7 Confirm the payload format is unchanged — verify: the JSON keys are exactly `v`, `recipe_id`, `quality`, `score`, `brewer_uuid`, `brewer_name`, `brewed_at_epoch`, `heat_source`, `ext`, and `ext` values round-trip as `Double` / `String` exactly as before

## 4. Port the state and engine layer

- [ ] 4.1 Port `state/BrewContext.java` to `state/BrewContext.kt`, keeping `recipe: Recipe?` and `heatSource: HeatSource?` nullable, the `System.nanoTime()` monotonic clock for `createdAtNanos` and `lockedAtNanos`, the frozen elapsed value on ruin, and `elapsedNanos()` as a `when` over `BrewState` with an `else -> 0L` branch — verify: `BrewContextTest` passes with its original assertions
- [ ] 4.2 Port `state/ActiveCauldronRegistry.java` to `state/ActiveCauldronRegistry.kt`, keeping the per-chunk cap and the `at(Block)` / `at(BlockKey)` lookups returning `BrewContext?` — verify: `ActiveCauldronRegistryTest` passes with its original assertions
- [ ] 4.3 Port `engine/BrewStation.java` to `engine/BrewStation.kt`, keeping the `WATER_CAULDRON` + `Levelled` water-level check, the `heatSourceAt` lookup returning `HeatSource?`, and the block-data-based level read — verify: it compiles and the station detection logic is unchanged line for line in behavior
- [ ] 4.4 Port `engine/BeverageFactory.java` to `engine/BeverageFactory.kt`, keeping `PAYLOAD_KEY = "brewing:payload"`, the `PotionType.WATER` base, the per-tier color as an exhaustive `when` over `QualityTier`, the lore assembly, the glint override, the non-deprecated `setItemModel` / `setCustomModelDataComponent` visual overrides, the nausea effect for `BURNT`, and the PDC write, and translating the Indonesian comment `/** Kunci PDC payload brewing. */` on the `PAYLOAD_KEY` constant into English — verify: `BeverageFactoryTest` passes with its original assertions, no deprecated-for-removal Bukkit API appears in the file (the build's `-Werror` enforces this), and no non-English comment remains in the ported source

## 5. Port the listeners, task, command, and plugin entry point

- [ ] 5.1 Port `listener/CauldronInteractListener.java` to `CauldronInteractListener.kt`, keeping the event priorities, the vanilla-interaction cancellation, the ingredient matching flow through `RecipeRegistry.evaluate`, the session creation and ingredient handling, the harvest path, and the `when` over `Material` with the same `else` branch — verify: it compiles and the listener registers through `Listener` without changing any event-handling behavior
- [ ] 5.2 Port `listener/CauldronProtectionListener.java` to `CauldronProtectionListener.kt`, keeping the cauldron and heat-source break / fill feedback and the protection messages — verify: it compiles and the protected-block checks are unchanged
- [ ] 5.3 Port `task/CauldronVisualTask.java` to `task/CauldronVisualTask.kt`, keeping the repeating-task cadence, the particle and sound feedback, the action bar, the ripening-window entry sound, and the consistency sweep over sessions — verify: it compiles and the `when` over `BrewState` keeps the same branches as the Java `switch`
- [ ] 5.4 Port `command/BrewCommand.java` to `command/BrewCommand.kt`, keeping the `/brew reload` command, the permission check, and the reload result messages — verify: it compiles and the command still implements the same executor contract
- [ ] 5.5 Port `BrewingPlugin.java` to `src/main/kotlin/com/server/brewing/BrewingPlugin.kt` as `class BrewingPlugin : JavaPlugin()` with `override fun onEnable()` / `override fun onDisable()`, keeping `HIGHEST_TESTED_VERSION = "26.2"`, the `detectUntestedVersion` version comparison returning `String?`, the `blockOf` lookup returning `Block?`, the reload flow, and the `Artisan Brewing active (N recipes loaded)` log line — verify: `BrewingPluginVersionTest` passes with its original assertions, and the class file is named `com.server.brewing.BrewingPlugin` so `plugin.yml`'s `main:` key needs no edit

## 6. Port the test suite

- [ ] 6.1 Port `BrewingPluginVersionTest.java` to `src/test/kotlin/com/server/brewing/BrewingPluginVersionTest.kt`, keeping the same assertions — verify: the test passes and `BrewingPlugin.detectUntestedVersion` is reachable from the test source set (Kotlin `internal` is visible to the test compilation)
- [ ] 6.2 Port `BrewPayloadTest.java` to `config/BrewPayloadTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.3 Port `PluginConfigTest.java` to `config/PluginConfigTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.4 Port `RecipeMatchingTest.java` to `config/RecipeMatchingTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.5 Port `RecipeRegistryTest.java` to `config/RecipeRegistryTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.6 Port `BeverageFactoryTest.java` to `engine/BeverageFactoryTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.7 Port `ExtractionEngineTest.java` to `engine/ExtractionEngineTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.8 Port `ActiveCauldronRegistryTest.java` to `state/ActiveCauldronRegistryTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.9 Port `BrewContextTest.java` to `state/BrewContextTest.kt`, keeping the same assertions — verify: the test passes
- [ ] 6.10 Delete `src/main/java` and `src/test/java` and confirm no Java source remains — verify: `Get-ChildItem src -Recurse -Filter *.java` returns nothing, and `.\gradlew.bat compileJava --no-daemon` reports `NO-SOURCE`
- [ ] 6.11 Confirm every ported comment, identifier, and user-facing string is English — verify: `Select-String -Path src -Recurse -Pattern 'Kunci|Bahasa|dengan|yang tidak|dapat digunakan'` returns no matches across `src/main/kotlin` and `src/test/kotlin`

## 7. Build and jar verification

- [ ] 7.1 Run the full build and confirm it is warning-free — verify: `.\gradlew.bat build --no-daemon` reports `BUILD SUCCESSFUL` with no compiler warnings and no unused-import failures
- [ ] 7.2 Confirm all 38 tests pass — verify: the `test` task reports 38 tests, 0 failures, 0 skipped
- [ ] 7.3 Confirm the produced bytecode targets Java 25 — verify: `javap -v` on a class in `build/classes/kotlin/main` shows `major version: 69`
- [ ] 7.4 Run the jar audit — verify: `scripts\audit-jar.ps1` exits 0 with `OVERALL: PASS`, `Forbidden libraries: 0`, `Internal references: 0`, `Resources found: 4/4`, and record the measured entry count for task 8.3
- [ ] 7.5 Run the cross-version smoke test — verify: `scripts\smoke-test.ps1` exits 0 with 26.1.2, 26.2, and 26.3 all `PASS`, and each log contains `Artisan Brewing active`

## 8. Documentation updates (in place)

- [ ] 8.1 Update `docs/GDD-Artisan Brewing-Plugin.md` in place: replace the `*.java` source-tree listing with the `*.kt` tree under `src/main/kotlin`, replace the `compileJava` / `-Xlint:all -Werror` reference in §4 with the Kotlin `-Werror` mechanism, update the toolchain row in §2.5 to the Kotlin JVM toolchain at target 25, add rows to the §5.4 requirement-mapping table for the modified `Lowest API baseline` and `Build toolchain` requirements and the new `Runtime library provisioning`, `Plugin release identity`, and `Source repository hygiene` requirements, and repoint the OpenSpec reference to `openspec/specs/` — verify: the document contains no `*.java` path and no reference to the archived change path
- [ ] 8.2 Update `docs/compat-26x.md` in place: update the toolchain row to the Kotlin JVM toolchain, add the `kotlin-stdlib` runtime-dependency row and the `libraries:` declaration to the baseline table, update the §1 build-evidence line to the Kotlin build command, note that Kotlin's `-Werror` enforces the deprecated-API ban, and repoint the spec path reference to `openspec/specs/brew-platform-compat/spec.md` — verify: the document contains no stale `openspec/changes/…` path and states the Kotlin toolchain and runtime-library facts
- [ ] 8.3 Update `docs/smoke-test-26x.md` in place: replace the jar-audit `Entry count: 33` with the count measured in task 7.4, replace the run timestamps and log excerpts with the output of the smoke test in task 7.5, and update the build command to `.\gradlew.bat build --no-daemon` — verify: the recorded entry count matches the audit output exactly and the recorded log excerpts appear in the smoke-test logs
- [ ] 8.4 Confirm `docs/spike-cauldron-placement.md` was not modified — verify: `git status --porcelain docs/spike-cauldron-placement.md` reports nothing once version control exists in task 9.1

## 9. Version control

- [ ] 9.1 Initialize the Git repository at the project root — verify: `git rev-parse --is-inside-work-tree` returns `true`
- [ ] 9.2 Create `.gitignore` covering the Gradle build output directory, the Gradle cache directory, the local Gradle user home, IDE metadata (`.idea/`, `.vscode/`, `*.iml`), OS files (`.DS_Store`, `Thumbs.db`), and local server state (`world*/`, `logs/`, `plugins/`) — verify: `git status --porcelain` lists no generated build output, no Gradle cache, and no IDE state directory as untracked
- [ ] 9.3 Make the initial commit containing the project sources — verify: `git log --oneline` shows one commit and `git status --porcelain` is empty apart from intentionally ignored paths

## 10. Final validation

- [ ] 10.1 Validate the OpenSpec change and the main specs — verify: `openspec validate migrate-to-kotlin --strict` and `openspec validate --all --strict` both report valid with no errors
- [ ] 10.2 Confirm the working tree is clean and the build still passes from a clean state — verify: `git status --porcelain` is empty and `.\gradlew.bat clean build --no-daemon` reports `BUILD SUCCESSFUL` with zero warnings

## Workflow follow-up

- Archive the change after the review requirements are satisfied, which merges the `brew-platform-compat` deltas into `openspec/specs/brew-platform-compat/spec.md`.
- Verify the archived result with `openspec validate --all --strict` and `openspec list --specs`.
