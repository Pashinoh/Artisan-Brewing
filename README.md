# Artisan Brewing

A 100% server-side PaperMC plugin that turns a water cauldron over a heat source into a timed
thermal-extraction brewing station. No client mod, no resource pack required, no NMS.

## Overview & Requirements

| Item | Value |
| :--- | :--- |
| Server | PaperMC `26.1+` (declared `api-version: '26.1'`) |
| Java | 25 (Temurin 25+); produced bytecode is class file major version 69 |
| Gradle | Wrapper `9.9.3`, Kotlin DSL (`build.gradle.kts`) |
| Language | Kotlin `2.4.21` (`kotlin("jvm")`), JVM target 25 |
| Runtime library | `org.jetbrains.kotlin:kotlin-stdlib:2.4.21`, declared under `libraries:` in `plugin.yml` and resolved by Paper at plugin load — never shaded into the jar |

> **Offline / air-gapped servers.** Paper downloads the declared runtime library from Maven Central on
> first load and caches it under the server's `libraries/` directory. A server with no outbound network
> access must pre-seed `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` and its transitive
> `org.jetbrains:annotations:13.0` into that cache, otherwise the plugin fails to load.

## Build, Audit & Verification Commands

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

## Smoke Test Criteria & Server Baseline

`scripts\smoke-test.ps1` downloads each Paper build, starts it with the plugin installed, polls the
server log, then stops the server.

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

- [`docs/design.md`](docs/design.md) — design and technical specification: gameplay mechanics, state
  machine, extraction math, payload schema, package layout, and the Paper 26.x compatibility appendix.
- [`openspec/specs/`](openspec/specs/) — the normative behavioral contract. Every requirement has
  scenarios, and the specs win over the design document on any conflict.
