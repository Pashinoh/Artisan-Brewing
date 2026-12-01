# Paper 26.x Compatibility — Artisan Brewing

**Date:** 1 December 2026
**Status:** ✅ Verified on 26.1.2 (build 74), 26.2 (build 135), 26.3 (build 271)

This document records the API constraints the plugin uses, the verification evidence, and a list of APIs that
**must not** be called. Behavioral specifications are in `openspec/specs/` specifically `brew-platform-compat`.

## 1. Baseline and support range

| Item | Value | Reason |
| :--- | :--- | :--- |
| Compile baseline | `io.papermc.paper:paper-api:26.1.+` → 26.1.2.build.74 | Release 26.1 is the lowest supported version; no pure `26.1` artifact |
| `api-version` | `'26.1'` | Plugin loads on 26.1, 26.2, and 26.3; rejected on servers < 26.1 |
| Language | Kotlin 2.4.21 (`kotlin("jvm")`) | Kotlin JVM plugin, warnings treated as build errors |
| JVM toolchain | 25 (Temurin 25.0.5+8), Kotlin `jvmTarget = JVM_25` | Paper 26.1+ requires Java 25; produced bytecode is class file major version 69 |
| Gradle wrapper | 9.9.3 | Downloaded and verified SHA-256 |
| Adventure | From server bundle (4.26.1 in 26.1; 5.2.0 in 26.2+) | Not shaded; plugin jar contains no Adventure copy |
| Kotlin standard library | `org.jetbrains.kotlin:kotlin-stdlib:2.4.21`, declared in `plugin.yml` under `libraries:` | Resolved by the server's library loader at load time; not bundled in the plugin jar |
| NMS | Forbidden | No `net/minecraft/**` in plugin source or bytecode |

Verification: `gradlew build` succeeds without compiler warnings, `gradlew dependencies` shows no adventure-api as a separate dependency, `scripts/audit-jar.ps1` → OVERALL PASS, `scripts/smoke-test.ps1` → PASS on 26.1.2, 26.2, 26.3.

## 2. Forbidden deprecated-for-removal APIs

The `PotionMeta` methods below are **deprecated for removal** (`@Deprecated(forRemoval = true)` on paper-api 26.1.2) and must not be used:

| Method | Replacement used by plugin | Source |
| :--- | :--- | :--- |
| `PotionMeta#setBasePotionData(PotionData)` | `setBasePotionType(PotionType)` | [Paper javadoc — PotionMeta](https://jd.papermc.io/paper/1.21.11/org/bukkit/inventory/meta/PotionMeta.html) · [paper-api source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#getBasePotionData()` | `getBasePotionType()` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#hasCustomName()` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#getCustomName()` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |
| `PotionMeta#setCustomName(String)` | `ItemMeta#customName(Component)` | [Same source](https://github.com/PaperMC/Paper/blob/main/paper-api/src/main/java/org/bukkit/inventory/meta/PotionMeta.java) |

> **Note.** Deprecation status verified directly from bytecode paper-api 26.1.2
> (`javap -v`), not from other version documentation. `PotionMeta#setCustomPotionName(String)` and
> `#getCustomPotionName()` do **not** have deprecated flag on 26.1.2 — both are valid `PotionMeta` methods,
> though plugin more often uses `ItemMeta#displayName(Component)` which applies to all items.

Other methods deprecated (without `forRemoval` flag) that remain forbidden:

| Method | Note |
| :--- | :--- |
| `PotionMeta#setMainEffect(PotionEffectType)` | Deprecated since 1.9; plugin uses `PotionMeta#addCustomEffect` |
| `ItemMeta#setCustomModelData(Integer)` | Deprecated since 1.21.5; plugin uses `setCustomModelDataComponent(CustomModelDataComponent)` |

Other forbidden APIs for same reasons:

| API | Replacement | Source |
| :--- | :--- | :--- |
| `PotionEffectType#getByName(String)` | `Registry.EFFECT` (used in `PotionEffectSpec.resolveType`) | [Paper javadoc — PotionEffectType](https://jd.papermc.io/paper/1.21.11/org/bukkit/potion/PotionEffectType.html) |
| `CauldronLevelChangeEvent#getOldLevel()` / `#getNewLevel()` | Read `Levelled#getLevel()` from `getBlock().getBlockData()` and `getNewState().getBlockData()` | [Paper javadoc — CauldronLevelChangeEvent](https://jd.papermc.io/paper/1.21.11/org/bukkit/event/block/CauldronLevelChangeEvent.html) |

Evidence in code: the Kotlin compiler runs with `allWarningsAsErrors`, so any deprecated Java API called from Kotlin fails the build — the Kotlin compiler reports `is deprecated. Deprecated in Java.` for `forRemoval` and plain deprecations alike. This replaces the old `javac -Xlint:all -Werror` gate and keeps the ban enforced without extra lint configuration. Kotlin has no unused-import lint, so the `checkUnusedImports` Gradle task covers that case and is wired into `check`. `Select-String` search for forbidden methods in `src/main/kotlin` finds no usage.

## 3. Verified API facts from bytecode

| Fact | Evidence |
| :--- | :--- |
| `org.bukkit.block.Cauldron` **does not exist** in paper-api 26.1.2 | `javap ... org.bukkit.block.Cauldron` → class not found |
| `Levelled#getLevel()` and `CauldronLevelChangeEvent#getNewState()` exist | `javap -p` on paper-api 26.1.2 |
| `ItemMeta#setItemModel(NamespacedKey)` and `setCustomModelDataComponent(...)` exist, not deprecated | `javap -v` on paper-api 26.1.2 |
| `Color.fromRGB(int,int,int)` exists | `javap -p` on paper-api 26.1.2 |
| `Registry.EFFECT` available | `javap -p` on paper-api 26.1.2 |
| `PotionMeta`: 5 methods `forRemoval=true` (`setBasePotionData`, `getBasePotionData`, `hasCustomName`, `getCustomName`, `setCustomName`), 1 deprecated plain (`setMainEffect`) | `javap -v` on paper-api 26.1.2, `Deprecated` flag + `forRemoval` attribute read per method |
| Cauldron can be placed on `CAMPFIRE`, `SOUL_CAMPFIRE`, `MAGMA_BLOCK` | `docs/spike-cauldron-placement.md` (vanilla bytecode 26.1.2 build 74) |

## 4. New release policy

* Releases 26.1–26.3: supported; 26.1/26.2/26.3 in automatic smoke test (plugin loading).
* Full verification (gameplay behavior) done on 26.1 and 26.2. Therefore
  `HIGHEST_TESTED_VERSION = "26.2"`: running on 26.3, plugin stays active but logs
  warning naming server version and bound 26.2 (task 9.2). Evidence in
  `build\smoke-logs\26.3.log`.
* Releases 26.4+: only policy — plugin still tries loading, but runtime warning names
  that version and behavior is not guaranteed.
* Deprecation audit must be repeated for each new Paper release; deprecation status changes
  go to table §2 before code uses that API. How to audit:

```powershell
$jp = "C:\Program Files\Java\Eclipse Temurin jdk-25.0.5+8\bin\javap.exe"
& $jp -v -cp "$env:LOCALAPPDATA\Temp\opencode\paper-api\paper-api.jar" org.bukkit.inventory.meta.PotionMeta
```

## 5. How to re-verify

```powershell
.\gradlew.bat build --no-daemon
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1
```

Smoke test logs per version: `build\smoke-logs\<version>.log`. Summary and PASS criteria are in
`docs/smoke-test-26x.md`.

## 6. Runtime library provisioning

The plugin is written in Kotlin, so the Kotlin standard library must be on the server's plugin classpath.
It is declared in `src/main/resources/plugin.yml`:

```yaml
libraries:
  - org.jetbrains.kotlin:kotlin-stdlib:2.4.21
```

Paper's plugin loader resolves this from Maven Central on first load and caches it locally. The standard
library is **not** bundled in the plugin jar — `scripts/audit-jar.ps1` confirms zero `org/jetbrains/**`
entries. The declared version is the same version the plugin is compiled with, so the compiler and the
runtime agree.

**Operational note.** A server with no outbound network access to Maven Central must pre-seed
`kotlin-stdlib:2.4.21` (and its transitive `org.jetbrains:annotations:13.0`) into the Paper library cache.
This is the only user-visible behavior change introduced by the Kotlin migration.