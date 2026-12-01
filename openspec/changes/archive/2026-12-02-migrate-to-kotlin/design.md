# Design

## Context

The plugin is 20 Java classes and 9 JUnit test classes (38 tests) under `com.server.brewing`, built by Gradle 9.9.3 with the `java` plugin, `-Xlint:all -Werror`, and a hand-written `checkUnusedImports` task that exists only because `javac` has no unused-import lint. The workspace is not under version control.

The target is Kotlin 2.4.21 producing JVM 25 bytecode (class file major version 69). The hard constraint is that the shipped jar must stay free of bundled libraries: `scripts/audit-jar.ps1` fails the build if `net/kyori/`, `com/google/gson/`, `org/bukkit/`, or `io/papermc/` prefixes appear inside it. Kotlin's standard library therefore cannot be shaded in, and must instead be declared as a server-resolved runtime dependency.

Empirical checks were run against a standalone Kotlin 2.4.21 compiler and a scratch Gradle project before writing this document. Their results are cited below as **verified**; every claim in the Decisions section that constrains the implementation was checked rather than assumed.

## Goals / Non-Goals

**Goals:**

- Byte-for-byte equivalent runtime behavior: same recipe matching, same prefix rejection and error strings, same extraction curve and score, same state machine, same PDC payload bytes, same player-facing text.
- A build that fails on any compiler warning in plugin or test code.
- A plugin jar that contains only plugin classes and the four resource files.
- The 38 existing tests ported, not rewritten — same assertions, same expected values.

**Non-Goals:**

- Changing any gameplay rule, message, config key, or recipe schema.
- Introducing a static-analysis toolchain (detekt, ktlint) — see D3.
- Restructuring the package layout or class responsibilities.
- Shading or relocating any dependency.
- Backporting Kotlin features that require a newer runtime than Paper 26.1 provides.

## Decisions

### D1 — Kotlin 2.4.21 with `kotlin("jvm")` and `jvmToolchain(25)`

**Decision.** Replace the `java` plugin with `kotlin("jvm") version "2.4.21"`, configure `kotlin { jvmToolchain(25) }`, and set `allWarningsAsErrors.set(true)` in the Kotlin extension's `compilerOptions`.

**Rationale.** 2.4.21 is the newest stable release and satisfies the 2.3+ floor. `jvmToolchain(25)` alone configures both the Kotlin and Java toolchains — **verified**: with only that block, `java.toolchain` resolves to 25 and `compileJava`'s launcher is `JavaToolchain(jdk-25.0.5+8)`, so the separate `java { toolchain { … } }` block is removed rather than duplicated. `JvmTarget.JVM_25` exists in 2.4.21, and a real build produced class files with major version 69.

**Alternatives considered.** *Kotlin 2.5.0-RC2*: prerelease, not "stable", so rejected. *Keeping the `java` plugin alongside `kotlin("jvm")`*: redundant — the Kotlin plugin already applies `java`, and keeping both invites the two toolchains drifting apart.

### D2 — Warnings are build errors, and the Kotlin compiler covers more than `javac` did

**Decision.** `allWarningsAsErrors.set(true)` applies to all Kotlin compilations, main and test.

**Rationale.** The Kotlin compiler's warning set is strictly wider than the Java one for this codebase, and the extra coverage is worth the stricter gate:

- **Deprecated Bukkit APIs are caught.** **Verified**: calling `PotionMeta#setCustomName` and `PotionMeta#setMainEffect` fails the build with `is deprecated. Deprecated in Java.` The existing "Deprecated API ban" requirement therefore keeps its enforcement mechanism without `javac`'s `-Xlint:all`. Note the receiver matters — these methods live on `PotionMeta`, not `ItemMeta`; `ItemMeta` only declares `hasCustomName()`.
- **JDK collection types are caught.** **Verified**: importing `java.util.List`, `java.util.Map`, `java.util.Set`, `java.util.Collection`, or `java.util.Iterator` emits `this class is not recommended for use in Kotlin. Use 'kotlin.collections.X' instead.` and fails the build. The port must therefore use Kotlin's `List`/`Map`/`Set`/`Collection`/`Iterator` — which are type aliases resolving to the same JVM classes — and import nothing from `java.util` for them. `java.util.ArrayList`, `HashMap`, `Optional`, `Collections`, `Locale`, `EnumMap`, `UUID`, and `Objects` do **not** trigger the warning and may still be imported where a concrete Java type is genuinely needed.
- **Redundant casts are caught.** **Verified**: `s as String` on a non-null `String` fails the build. Kotlin's own smart casts make most Java-era casts unnecessary.

**Limitations found.** **Verified**: Kotlin does **not** warn on an unused import (`import java.util.UUID` with no use compiles clean under `-Werror`), and does **not** warn on an unused local variable or an unused private function parameter. `javac` behaved the same way for locals and parameters, so nothing regresses there — but the unused-import gap is real and is handled in D3.

### D3 — The unused-import check is rewritten for Kotlin, not replaced by a linter

**Decision.** Keep the `checkUnusedImports` Gradle task, wired into `check`, with its source set and regex updated for Kotlin. Do not add detekt or ktlint.

**Rationale.** This preserves the existing enforcement (the build already fails on a dead import, and that property is verified) with no new dependency and a diff confined to one task body. The Kotlin-specific details the regex must handle:

- Alias imports: `import a.b.C as D` — the name referenced in the body is `D`, not `C`. The check must use the alias when present.
- Star imports: `import a.b.*` — the members are not individually nameable from the import line, so these are skipped, matching the current Java behavior for `.*`.
- The body scan must exclude the import block itself, and must also exclude `package` lines so a package segment cannot accidentally satisfy a match.

**Alternatives considered.** *detekt/ktlint*: each brings a dependency, a configuration file, and a rule set to reconcile with the existing one; the only rule actually needed here is unused imports. *Deleting the task*: regresses an enforcement the project already has, and Kotlin will not catch the regression.

### D4 — `kotlin-stdlib` is a server-resolved runtime dependency, declared in `plugin.yml`

**Decision.** Add to `src/main/resources/plugin.yml`:

```yaml
libraries:
  - org.jetbrains.kotlin:kotlin-stdlib:2.4.21
```

Do not shade it. Keep `kotlin-stdlib` off the runtime classpath in the jar.

**Rationale.** **Verified**: Paper's `PluginDescriptionFile.getLibraries()` parses a YAML list cleanly (`libraries=[org.jetbrains.kotlin:kotlin-stdlib:2.4.21]`, size 1), and `SpigotPluginProvider` passes the description file into `LIBRARY_LOADER.createLoader(description, paperLibraryPaths)`. Replicating Paper's real Aether loader wiring (`BasicRepositoryConnectorFactory` + `HttpTransporterFactory`, mirroring `MAVEN_CENTRAL_DEFAULT_MIRROR`) resolved `kotlin-stdlib-2.4.21.jar` (1,853,315 bytes) plus its transitive `annotations-13.0.jar` (17,536 bytes). **Verified** in a real build that `runtimeClasspath` contains `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` → `org.jetbrains:annotations:13.0` and that the produced jar does **not** bundle the standard library.

This keeps the jar compliant with the existing "Adventure from the server bundle" requirement's spirit and the jar audit: one declared runtime dependency, resolved by the server, absent from the jar.

**Trade-off.** The plugin now needs the server to reach Maven Central (or a pre-seeded local copy) at load time. An air-gapped server operator must pre-stage the dependency. This is recorded in the proposal as the one user-visible behavior change.

### D5 — Records become data classes; the Gson payload keeps nullable fields and no defaults

**Decision.** Java records become Kotlin `data class`es. For `BrewPayload` specifically, the six Gson-visible reference fields (`recipeId`, `quality`, `brewerUuid`, `brewerName`, `heatSource`, `ext`) become nullable, and the class gets **no** default values.

**Rationale.** **Verified** against a live Gson 2.13.2 comparison of the Java record and the equivalent Kotlin data class:

| Case | Java record | Kotlin data class |
| :--- | :--- | :--- |
| Populated | `{"v":1,"recipe_id":"potion_of_ember",…,"ext":{"a":1.5,"b":"x"}}` | identical |
| All reference fields null | `{"v":1,"recipe_id":null,…,"ext":null}` | identical |
| Non-empty `ext` | `{"v":1,…,"ext":{"k":2.0}}` | identical |
| Missing field in input JSON | all reference fields `null`, primitives `0` | identical |
| `ext` value types after round-trip | `Double`, `String` | `Double`, `String` |

(Gson serializes `Map` entries in iteration order, so a multi-entry `ext` can differ in key order between runs. That is a property of `Map`, not of the port; the plugin always writes an empty `ext`.)

Two non-obvious constraints follow from this, both **verified**:

- **Nullable is mandatory, not optional.** Gson can write a null into any of those fields. A non-null Kotlin declaration makes the compiler flag `if (quality == null)` as `condition is always 'false'` — which under `allWarningsAsErrors` becomes a build failure.
- **No default values.** A data class with defaults keeps the Kotlin default when the field is absent from the input JSON; a data class without defaults matches the Java record's behavior exactly (missing field → null). The port must therefore declare no defaults on `BrewPayload`.

The other records map cleanly: `Recipe` → `data class` with `itemModel: String?` and `customModelData: Int?` (both already nullable in Java); `PluginConfig`, `PotionEffectSpec`, `BlockKey`, `MatchResult`, and `LoadResult` likewise.

### D6 — `Optional` becomes nullable types; enums and switch statements keep their shape

**Decision.** Replace every `Optional<T>` return with `T?`. Translate Java `enum` to Kotlin `enum class`, and Java `switch` to Kotlin `when`.

**Rationale.** `Optional` is a Java-idiom wrapper with no spec requirement behind it; the nullable form is the Kotlin equivalent and removes a layer of wrapping at every call site. The ported call sites are:

| Java | Kotlin |
| :--- | :--- |
| `BrewPayload.parse` → `Optional<BrewPayload>` | `BrewPayload?` |
| `BrewPayload.qualityTier` → `Optional<QualityTier>` | `QualityTier?` |
| `RecipeRegistry.byId` / `exactMatch` → `Optional<Recipe>` | `Recipe?` |
| `PotionEffectSpec.resolveType` / `keyOf` → `Optional<…>` | `…?` |
| `ActiveCauldronRegistry.at` → `Optional<BrewContext>` | `BrewContext?` |
| `BrewingPlugin.detectUntestedVersion` → `Optional<String>` | `String?` |
| `HeatSource.byMaterial` → `null` | `HeatSource?` |
| `BrewStation.heatSourceAt` → `null` | `HeatSource?` |
| `BrewingPlugin.blockOf` → `null` | `Block?` |
| `BrewContext.recipe` / `heatSource` → `null` | `Recipe?` / `HeatSource?` |

For `switch`: `BeverageFactory.colorFor` is an exhaustive switch expression over `QualityTier` and becomes an exhaustive `when` expression with no `else` branch — Kotlin's exhaustiveness check then guarantees no tier is silently unhandled. `BrewContext.elapsedNanos` switches over `BrewState` with a `default` branch and becomes a `when` with an `else -> 0L` branch, preserving the "not brewing" result exactly.

**Alternative considered.** *Keeping `Optional`*: preserves the Java call shape verbatim but keeps a wrapper the codebase does not need. No spec, test, or caller outside this plugin depends on `Optional` specifically.

### D7 — `serialVersionUID` moves into a companion object

**Decision.** `InvalidRecipeException` keeps `serialVersionUID = 1L`, declared as `private const val serialVersionUID = 1L` inside a `private companion object`.

**Rationale.** **Verified** with `javap -p` that a `const val` in a companion object compiles to a `private static final long serialVersionUID` field on the *outer* class — the same shape Java produced. The serialization identity of the exception is unchanged.

### D8 — Version `0.1.0`, Git repository, and `.gitignore`

**Decision.** Set `version = "0.1.0"` in `build.gradle.kts`. `plugin.yml` already interpolates `${version}`, so no change is needed there — only the token value changes, and the built artifact name follows it. Initialize a Git repository, add a `.gitignore`, and make the initial commit.

**Rationale.** The version is the release identity the project is moving to; `plugin.yml` reads it from the build, so one edit covers the descriptor, the artifact file name, and the jar manifest.

`.gitignore` covers the generated and machine-local paths that must not be tracked: the Gradle build output directory, the Gradle cache directory, the local Gradle user home, IDE metadata (`.idea/`, `.vscode/`, `*.iml`), and OS cruft (`.DS_Store`, `Thumbs.db`). Local server state (`world*/`, `logs/`, `plugins/`) and smoke-test output are excluded as well.

**Considered.** *Keeping `1.0.0`*: rejected, the requested release identity is `0.1.0`. *Adding a LICENSE or CONTRIBUTING file*: out of scope; not requested.

### D9 — The three maintained documents are edited in place

**Decision.** Update `docs/GDD-Artisan Brewing-Plugin.md`, `docs/compat-26x.md`, and `docs/smoke-test-26x.md` in place. Do not create new documents, and do not touch `docs/spike-cauldron-placement.md`.

**Rationale.** These documents are the project's evidence trail; replacing them with new files would break the cross-references between them and the specs. The content that must change:

| Document | What changes |
| :--- | :--- |
| GDD | The source-tree listing (`*.java` → `*.kt`, new paths); the `compileJava` / `-Xlint:all -Werror` reference in §4; the toolchain row in §2.5; the §5.4 requirement-mapping rows for the modified and new `brew-platform-compat` requirements. |
| `compat-26x.md` | The toolchain row (now a Kotlin JVM toolchain at target 25); the build-evidence line in §1; the deprecated-API section gains the note that Kotlin's `-Werror` enforces the ban; the spec path reference now points at the archived main specs. |
| `smoke-test-26x.md` | The jar audit entry count (currently `33`); the new smoke-test timestamps and log excerpts; the Kotlin build command. |

**Constraint.** The jar entry count cannot be known until the port is built. The task that updates this document must run the audit first and record the measured count — it must not be guessed.

### D10 — The port keeps the existing package and class names

**Decision.** Package structure, class names, public member names, and the `main: com.server.brewing.BrewingPlugin` entry in `plugin.yml` all stay as they are. Kotlin files are named after the class they contain.

**Rationale.** `plugin.yml`'s `main:` key is resolved by class name at server load. Renaming anything would require editing `plugin.yml` and would invalidate the existing test suite's references for no benefit. A Kotlin file containing a single top-level class of the same name produces the same fully-qualified class name, so `plugin.yml` needs no edit — with one exception to watch: top-level *functions* would land in a generated `<FileName>Kt` class, so the port keeps every function inside a class or companion object.

The one deliberate exception is `BrewingPlugin`: it extends `JavaPlugin`, so it becomes a Kotlin `class BrewingPlugin : JavaPlugin()` with `override fun onEnable()` / `override fun onDisable()`.

## Risks / Trade-offs

**[The server must resolve `kotlin-stdlib` at load time]** → Paper resolves it from Maven Central on first load and caches it locally, which is the same mechanism the project already relies on for its own plugin dependencies. An air-gapped server operator must pre-stage the artifact. This is the only user-visible behavior change and is called out in the proposal.

**[The strict warning gate will surface porting mistakes as build failures]** → This is the point of the gate, and the known triggers are enumerated in D2 so they are encountered as a checklist rather than as surprises. The build fails loudly at the offending line instead of silently shipping.

**[Kotlin's `when` exhaustiveness can reject code Java accepted]** → For `QualityTier` and `BrewState` the port uses exhaustive `when` branches, matching the Java switches exactly. Where Java had a `default`, Kotlin gets an `else` branch with the same fallback value. No `default` branch is dropped and no new one is invented.

**[Kotlin adds jar entries, changing the audit entry count]** → `META-INF/main.kotlin_module`, `<File>Kt$WhenMappings` classes for `when` over enums, and `*Companion` classes for companion objects all appear in the jar. **Verified** on a Kotlin class-shape probe. The count rises above the current 33; the exact figure is measured by the audit and written into `docs/smoke-test-26x.md`. The audit's pass/fail criteria are about forbidden prefixes and NMS references, neither of which the new entries affect.

**[Nullable declarations can turn a Java null check into a compile error]** → **Verified**: with a non-null `quality`, `if (quality == null)` is rejected as `condition is always 'false'`. Every field that Gson can null is declared nullable in D5, and the port must not "helpfully" tighten those types afterward.

**[`java.util` collection imports fail the build]** → D2 documents the exact set. The port uses Kotlin's collection types; `java.util.ArrayList`, `HashMap`, `LinkedHashMap`, `EnumMap`, `Locale`, `UUID`, `Optional`, `Collections`, and `Objects` remain importable.

**[A stale `openspec/changes/…` path in the docs points at an archived change]** → The prior change `add-phase-1-extraction-loop` has been archived to `openspec/changes/archive/2026-12-01-add-phase-1-extraction-loop/` with its deltas merged into `openspec/specs/`. `docs/GDD-Artisan Brewing-Plugin.md` and `docs/compat-26x.md` both reference the old path and are updated in place under D9.

**[Porting 29 files could silently drop a rule]** → Mitigation: the 38 tests are ported assertion-for-assertion rather than rewritten, and the pure-logic classes (`ExtractionEngine`, `RecipeRegistry`, `BrewPayload`) carry the spec-critical rules. The build, the jar audit, and the three-version smoke test are the gates.

## Migration Plan

The port is one atomic source-tree replacement; there is no dual-source or feature-flag period, because the plugin ships as a single jar and the old and new source trees cannot coexist in one build.

1. **Build file** — switch to `kotlin("jvm")` 2.4.21, `jvmToolchain(25)`, `allWarningsAsErrors`, and the rewritten `checkUnusedImports`. Set `version = "0.1.0"`. Add `libraries:` to `plugin.yml`.
2. **Port, leaf-first** — pure-logic classes first (`ExtractionEngine`, `QualityTier`, `HeatSource`, `BrewState`, `BlockKey`), then config and state, then engine and listeners, then the plugin entry point and command. Port the tests alongside each group so failures localize to one package at a time.
3. **Delete the Java trees** — remove `src/main/java` and `src/test/java` once the Kotlin equivalents compile. A stray Java file would be compiled by the still-applied `java` plugin and could mask a missing port, so the trees must be gone, not merely unused.
4. **Verify** — `.\gradlew.bat build --no-daemon` (all tests pass, zero warnings), then `scripts\audit-jar.ps1` (expect `OVERALL: PASS`), then `scripts\smoke-test.ps1` (expect PASS on 26.1.2, 26.2, 26.3).
5. **Update the documents in place** with the measured entry count and the real smoke-test output.
6. **Version control** — `git init`, add `.gitignore`, commit.

**Rollback.** The change is reversible by reverting the source tree to the Java implementation and removing the `libraries:` entry; no data format, config key, or stored item changes across the migration, so a rolled-back server can still read items produced by the Kotlin build and vice versa. The payload format is unchanged (`v: 1`, key `brewing:payload`), and the Gson byte-for-byte parity in D5 is what makes that safe.

**Deployment note.** A server that already has items with the `brewing:payload` key continues to work unchanged. A server going from the Java build to the Kotlin build must have network access to Maven Central on the first plugin load, or the dependency must be pre-staged.

## Open Questions

None. Every decision that would affect the specs, the approach, or the task breakdown was resolved and verified during design.
