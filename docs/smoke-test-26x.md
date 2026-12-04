# PaperMC 26.x Smoke Test Document

## What Is Run

Script `scripts/smoke-test.ps1` is a cross-version smoke test for Artisan Brewing plugin. This script:

1. **Creates/waits for plugin JAR** - Builds plugin JAR using `./gradlew.bat build` if `build\libs` folder is empty
2. **Downloads PaperMC** - Fetches latest Paper version 26.1.2, 26.2, 26.3 builds from API `https://fill.papermc.io/v3/projects/paper/versions/<version>/builds`
3. **Sets up server** - Creates per-version server directories with minimal configuration, then deletes old logs so polling only sees output from the server instance that was just started
4. **Runs server** - Starts Java process; only stdin is redirected (for `stop` command), output is read from Paper's `logs/latest.log`
5. **Monitors log** - Polls `logs/latest.log` every 500 ms until plugin reports "Artisan Brewing active"
6. **Snapshots log** - Copies `logs/latest.log` to `%LOCALAPPDATA%\Temp\opencode\paper-smoke\logs\<version>.log` **before** the `stop` command is sent
7. **Stops server** - Sends `stop` command and waits for process to exit

> **Implementation note.** Previous script versions used `StandardOutput.ReadToEnd()` inside
> the monitoring loop. That method blocks until the stream closes, while the new stream closes
> after the server stops — but the `stop` command is only sent after the loop finishes. Result: deadlock
> script hangs until timeout. Now the monitor reads Paper's log file directly,
> so `stop` is always sent on time.
>
> Paper also rotates `logs/latest.log` on shutdown: file content after server stops only
> contains tail of log, while startup — including "Artisan Brewing active" and version warnings — moves to `.log.gz`. Therefore log is copied to snapshot
> **before** `stop` is sent, then merged with shutdown tail.

## How to Use

```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
```

### With specific versions

```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1 -Versions @("26.2", "26.3")
```

## PASS Criteria Per Version

Each Paper version is **PASS** if all criteria below are met:

1. **Plugin active** - Server log contains line `Artisan Brewing active` (exactly as in `BrewingPlugin.kt`)
2. **No errors** - Server log does NOT contain `Error occurred while enabling` or `Could not load` for Artisan Brewing plugin
3. **Exit code 0 or 1** - Server process exits with code 0 or 1 after `stop` command (code 1 is normal for PaperMC shutdown)
4. **No timeout** - Plugin active within 180 seconds per version

## FAIL Criteria

- Timeout > 180 seconds
- Error in plugin log
- Failed to download Paper
- Unexpected exit code (not 0, 1, or -1)

## Log Locations

- **Snapshot (full content)**: `%LOCALAPPDATA%\Temp\opencode\paper-smoke\logs\<version>.log`
- **Repo (full content)**: `build\smoke-logs\<version>.log` (build folder not committed)
- **Console**: `%LOCALAPPDATA%\Temp\opencode\paper-smoke\console\<version>.log`
- **Raw server**: `%LOCALAPPDATA%\Temp\opencode\paper-smoke\run\<version>\logs\latest.log`
  (only log tail after shutdown; startup part is in `<date>-1.log.gz`)

## Actual Run Results

Latest run: **4 Dec 2026, 12:44 – 12:53** — command `scripts\smoke-test.ps1`, exit code **0**.

```
=== Testing PaperMC version 26.1.2 ===
Using cached Paper jar: ...\paper-smoke\26.1.2\paper.jar
Starting server...
[SpigotLibraryLoader] [ArtisanBrewing] Loading 1 libraries... please wait
[SpigotLibraryLoader] [ArtisanBrewing] Loaded library ...\kotlin-stdlib-2.4.21.jar
[SpigotLibraryLoader] [ArtisanBrewing] Loaded library ...\annotations-13.0.jar
Plugin reported active
PASS

=== Testing PaperMC version 26.2 ===
...
Plugin reported active
PASS

=== Testing PaperMC version 26.3 ===
...
Plugin reported active
PASS

=== SMOKE TEST SUMMARY ===
Version 26.1.2: PASS
Version 26.2: PASS
Version 26.3: PASS

All versions PASSED
```

Direct evidence from server logs (`build\smoke-logs\<version>.log`):

```
[12:44:21] [Server thread/INFO]: [ArtisanBrewing] Artisan Brewing active (3 recipes loaded).   # 26.1.2
[12:47:22] [Server thread/INFO]: [ArtisanBrewing] Artisan Brewing active (3 recipes loaded).   # 26.2
[12:50:22] [Server thread/WARN]: [ArtisanBrewing] Server Paper 26.3 is newer than the highest tested version (26.2). Plugin behavior is not guaranteed on this release.
[12:50:22] [Server thread/INFO]: [ArtisanBrewing] Artisan Brewing active (3 recipes loaded).   # 26.3
```

Each run also shows the server resolving the declared runtime library before the plugin loads:

```
[12:44:18] [Server thread/INFO]: [SpigotLibraryLoader] [ArtisanBrewing] Loading 1 libraries... please wait
[12:44:18] [Server thread/INFO]: [SpigotLibraryLoader] [ArtisanBrewing] Loaded library ...\libraries\org\jetbrains\kotlin\kotlin-stdlib\2.4.21\kotlin-stdlib-2.4.21.jar
[12:44:18] [Server thread/INFO]: [SpigotLibraryLoader] [ArtisanBrewing] Loaded library ...\libraries\org\jetbrains\annotations\13.0\annotations-13.0.jar
```

Version warning on 26.3 is expected: 26.3 enters smoke test matrix (evidence of loading),
but `HIGHEST_TESTED_VERSION = "26.2"` because 26.1 and 26.2 were fully behavior-verified.

## Jar Audit Results

Command `scripts\audit-jar.ps1`, exit code **0**:

```
=== AUDIT SUMMARY ===
Entry count: 45
Forbidden libraries: 0
Internal references: 0
Resources found: 4/4

OVERALL: PASS - Jar is clean
```

The entry count rose from 33 (Java build) to 45 because the Kotlin build adds generated classes:
`*Companion` for every companion object, `*WhenMappings` for every `when` over an enum, and
`META-INF/com.server_artisan-brewing.kotlin_module`. No `org/jetbrains/**` entry is present — the Kotlin
standard library is declared in `plugin.yml` under `libraries:` and resolved by the server, not bundled.

## Commands Used

### Download Paper Build API

```
GET https://fill.papermc.io/v3/projects/paper/versions/26.1.2/builds
```

### Java Command

```
java -jar paper.jar
```

### server.properties Configuration (per version)

```
online-mode=false
level-type=flat
view-distance=4
simulation-distance=4
spawn-protection=0
max-players=1
server-port=25566
```

## Notes

- Script is idempotent - can be run repeatedly
- Uses Java 25 (Temurin) that is already installed
- Port automatically starts from 25566 (25565 + version index + 1)
- PaperMC builds downloaded: 26.1.2-74, 26.2-135, 26.3-271 (STABLE)
- Timeout 180 seconds per version; `stop` sent after plugin active detected, not after
  server exits on its own
- Release 26.3 triggers version warning from plugin (`HIGHEST_TESTED_VERSION = "26.2"`), which
  is expected: 26.3 enters smoke test matrix (evidence of loading) but not included in
  full gameplay verification
- The Kotlin standard library is resolved by the server at load time (`libraries:` in `plugin.yml`),
  so the first run on each version downloads it from Maven Central; later runs reuse the cache
- Build command for the artifact under test: `.\gradlew.bat build --no-daemon`