# brew-platform-compat Specification

## Purpose
Establishing the runtime baseline and build configuration that makes the Artisan Brewing plugin run on Paper 26.x and remains runnable on subsequent 26.x releases: the API version used as baseline, the declared api-version value, build constraint on API usage, build toolchain, and cross-version testing.

## Requirements

### Requirement: Lowest API baseline
The system SHALL be compiled against Paper API at release 26.1 as the lowest supported version, and SHALL not use APIs that only exist at releases 26.x later than 26.1.

#### Scenario: Compilation uses the 26.1 artifact
- **WHEN** the project is built
- **THEN** compilation uses `paper-api` artifact at the 26.1 line and Java 25 toolchain

#### Scenario: Newer APIs are not used
- **WHEN** the plugin code requires an API newly available at a release after 26.1
- **THEN** that API is not used and features dependent on it are unavailable at 26.1

### Requirement: Declared api-version value
The system SHALL declare `api-version` with value `26.1` in the plugin description file, so the plugin loads on Paper 26.1 and all later 26.x releases, and is rejected on servers older than 26.1.

#### Scenario: The plugin loads on 26.1
- **WHEN** the plugin is installed on Paper 26.1
- **THEN** the plugin loads without API version errors

#### Scenario: The plugin loads on a newer 26.x release
- **WHEN** the plugin is installed on Paper with version 26.x newer than 26.1
- **THEN** the plugin still loads because the declared API version is not newer than the server's API version

#### Scenario: The plugin is rejected on an older server
- **WHEN** the plugin is installed on Paper with a version older than 26.1
- **THEN** the server rejects the plugin with an unsupported API version message

### Requirement: Deprecated API ban
The system SHALL not use APIs marked deprecated or scheduled for removal, and SHALL treat those APIs as unavailable even if present in the 26.1 baseline.

#### Scenario: Deprecated APIs are not used
- **WHEN** there is an API marked deprecated or scheduled for removal at the 26.1 baseline
- **THEN** the plugin code does not call that API

#### Scenario: An API change marked as deprecated
- **WHEN** regular review of the baseline APIs finds an API that has changed status to deprecated
- **THEN** the list of forbidden APIs is updated so subsequent use is rejected

### Requirement: Zero NMS
The system SHALL only use public Paper and Bukkit APIs, without accessing internal Minecraft classes and without reflection against the server implementation.

#### Scenario: No internal dependencies
- **WHEN** the build process checks compile-time dependencies
- **THEN** there are no dependencies on the server's internal implementation packages

### Requirement: Build toolchain
The system SHALL be built with Gradle Kotlin DSL, Java toolchain 25, and tasks that run a local Paper server for manual testing.

#### Scenario: A clean build
- **WHEN** the standard build command is run
- **THEN** the build completes without errors and without warnings in plugin code

#### Scenario: Running a local server
- **WHEN** the run-local-server task is used
- **THEN** Paper version 26.1 server runs with plugin installed

### Requirement: Adventure from the server bundle
The system SHALL use the Adventure library provided by the server and SHALL NOT include its own copy, so the plugin does not conflict with the server's Adventure version.

#### Scenario: No Adventure copy in the plugin jar
- **WHEN** the plugin jar contents are checked
- **THEN** the plugin jar does not contain an embedded Adventure library

### Requirement: Cross-version testing
The system SHALL have automated checks that run the plugin on Paper 26.1, 26.2, and 26.3, and those checks SHALL fail if the plugin cannot load or JVM fails when running plugin classes.

#### Scenario: The version matrix passes
- **WHEN** cross-version checks are run for 26.1, 26.2, and 26.3
- **THEN** the plugin loads and plugin classes run without errors on all three versions

#### Scenario: Traceability of the tested versions
- **WHEN** an administrator checks build history
- **THEN** the Paper versions tested are recorded in the check results

### Requirement: Reporting an unknown server version
The system SHALL detect when running on Paper 26.x newer than tested versions, and SHALL log a warning mentioning the detected server version without stopping the plugin.

#### Scenario: A warning on a new release
- **WHEN** the plugin runs on Paper with version 26.x newer than all versions covered in testing
- **THEN** the plugin continues running and logs a warning mentioning the server version
