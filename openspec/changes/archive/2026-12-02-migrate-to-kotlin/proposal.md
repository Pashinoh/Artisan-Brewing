# Proposal

## Why

The plugin is written in Java 25 while the Paper ecosystem around it has moved to Kotlin, and the current build cannot express the strictness this project wants: `javac` has no unused-import lint, so the project carries a hand-written Gradle task for it, and the Kotlin standard library cannot be introduced without either shading it into the plugin jar or failing at runtime on a server.

Porting to Kotlin lets the build use the compiler's own warning machinery instead of a custom lint, and makes the standard library a server-resolved runtime dependency so the shipped jar keeps only plugin code.

## What Changes

- Plugin sources move from Java to Kotlin 2.4.21 (Kotlin JVM plugin, JVM target 25, Java 25 bytecode), covering all 20 classes under `com.server.brewing` and all 9 test classes with their 38 tests.
- The Java source trees `src/main/java` and `src/test/java` are removed and replaced by `src/main/kotlin` and `src/test/kotlin`.
- The build switches to `kotlin("jvm")` with `jvmToolchain(25)` and `allWarningsAsErrors`, and the hand-written unused-import check is rewritten to understand Kotlin imports instead of being replaced by a new lint plugin.
- **BREAKING** The plugin declares the Kotlin standard library as a runtime library dependency in `plugin.yml`, so the server resolves it from Maven Central when the plugin is loaded. A server with no outbound network access must pre-seed that dependency, and the plugin jar no longer carries the standard library.
- The plugin version becomes `0.1.0` (previously `1.0.0`), which also changes the built artifact name.
- The project is placed under Git version control with an ignore file that excludes generated build output, Gradle caches, and local IDE state.
- The three maintained documents are updated in place for the Kotlin build, the new source layout, the runtime library declaration, the new jar audit entry count, and the new smoke-test results. `docs/spike-cauldron-placement.md` is left untouched, and no normative rule in `openspec/` is rewritten.

Behavior is otherwise unchanged: recipe matching, prefix rejection, the extraction curve, quality tiers and score, the state machine, the versioned payload format and its `brewing:payload` key, the monotonic clock, and the ban on server-internal APIs all keep their current meaning.

## Capabilities

### New Capabilities

_(none, this change modifies an existing capability instead of introducing a new one.)_

### Modified Capabilities

- `brew-platform-compat`: the build toolchain requirement changes from a Java toolchain to a Kotlin JVM toolchain with warnings treated as build errors, and two new requirements cover runtime library provisioning and source repository hygiene.

## Impact

- **Build**: `build.gradle.kts` (Kotlin JVM plugin, toolchain, strict warnings, rewritten unused-import task), `settings.gradle.kts` (unchanged), and the Gradle wrapper stays on Gradle 9.9.3.
- **Plugin metadata**: `src/main/resources/plugin.yml` gains a `libraries` entry for the Kotlin standard library; `plugin.yml`, `config.yml`, `messages.yml`, and `recipes.yml` keep their current schemas.
- **Sources**: every file under `src/main/java` and `src/test/java` is ported and the Java trees are deleted.
- **Documentation**: `docs/GDD-Artisan Brewing-Plugin.md`, `docs/compat-26x.md`, and `docs/smoke-test-26x.md` are updated in place.
- **Tooling**: the workspace becomes a Git repository and gains a `.gitignore`.
- **Runtime**: the plugin needs the server to resolve one runtime dependency at load time; no other runtime behavior changes.
