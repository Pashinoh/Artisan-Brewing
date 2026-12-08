# brew-platform-compat Specification

## Purpose
Establishing the runtime baseline and build configuration that makes the Artisan Brewing plugin run on Paper 26.x and remains runnable on subsequent 26.x releases: the API version used as baseline, the declared api-version value, build constraint on API usage, build toolchain, and cross-version testing.

## Requirements

### Requirement: Lowest API baseline
The system SHALL be compiled against Paper API at release 26.1 as the lowest supported version, and SHALL not use APIs that only exist at releases 26.x later than 26.1.

#### Scenario: Compilation uses the 26.1 artifact
- **WHEN** the project is built
- **THEN** compilation uses `paper-api` artifact at the 26.1 line and a JVM toolchain of version 25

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

### Requirement: The release version has a single source of truth
The system SHALL take the plugin release version from the build configuration, SHALL inject it into the plugin description file, and SHALL read it at runtime from the plugin meta instead of the deprecated description file. The build SHALL name the jar after that version, so a released artifact carries the version it was built from.

#### Scenario: The description file carries the build version
- **WHEN** the plugin jar is built
- **THEN** the plugin description file carries the version of the build

#### Scenario: The runtime reads the version from the plugin meta
- **WHEN** the plugin reads its own version at runtime
- **THEN** it reads the version from the plugin meta and not from the deprecated description file

#### Scenario: The artifact is named after the version
- **WHEN** the plugin jar is built
- **THEN** the jar is named after the project and the release version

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
The system SHALL be built with Gradle Kotlin DSL and the Kotlin JVM plugin at version 2.3 or later, SHALL compile plugin and test code to JVM target 25, SHALL treat compiler warnings in project code as build errors, and SHALL provide tasks that run a local Paper server for manual testing.

#### Scenario: A clean build
- **WHEN** the standard build command is run
- **THEN** the build completes without errors and without warnings in plugin code

#### Scenario: A warning fails the build
- **WHEN** compilation produces a warning in plugin or test code
- **THEN** the build fails and reports that warning as an error

#### Scenario: Produced bytecode runs on Java 25
- **WHEN** the class files in the built plugin jar are inspected
- **THEN** they declare class file major version 69, which is the Java 25 target

#### Scenario: Running a local server
- **WHEN** the run-local-server task is used
- **THEN** Paper version 26.1 server runs with plugin installed

### Requirement: Runtime library provisioning
The system SHALL declare the Kotlin standard library as a runtime library dependency in the plugin description file so the server provides it when the plugin loads, and SHALL NOT bundle a copy of the standard library inside the plugin jar.

#### Scenario: The server provides the standard library
- **WHEN** the plugin is loaded on a Paper 26.x server
- **THEN** the server resolves the declared standard library and the plugin loads without a missing-class failure

#### Scenario: The declared version matches the build
- **WHEN** the declared runtime library version is compared with the Kotlin version used to compile the plugin
- **THEN** both are the same version

#### Scenario: No standard library copy in the plugin jar
- **WHEN** the plugin jar contents are checked
- **THEN** the plugin jar does not contain an embedded copy of the Kotlin standard library

### Requirement: Plugin release identity
The system SHALL declare the plugin version `0.1.0` in the built plugin descriptor and SHALL name the produced plugin artifact after that version.

#### Scenario: The built plugin reports the release version
- **WHEN** the plugin descriptor inside the built artifact is read
- **THEN** it declares the version `0.1.0`

#### Scenario: The artifact is named after the version
- **WHEN** the build output directory is listed
- **THEN** the plugin jar file name contains `0.1.0`

### Requirement: Source repository hygiene
The project SHALL be tracked in a Git repository and SHALL ignore generated build output, Gradle caches, and local IDE state so that only source, resource, script, documentation, and specification files are tracked.

#### Scenario: Generated files are not tracked
- **WHEN** the tracked file list of the repository is inspected
- **THEN** it contains no build output directory, no Gradle cache directory, and no local IDE state directory

#### Scenario: The project is under version control
- **WHEN** version control metadata is inspected at the project root
- **THEN** a Git repository exists and the project sources are recorded in its initial revision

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

### Requirement: Primitive collections from the server bundle
The system SHALL use the `it.unimi.dsi.fastutil` primitive collection classes that the Paper server provides at runtime, and SHALL NOT bundle a copy of that library inside the plugin jar. The session registry SHALL store its entries in primitive-keyed maps grouped per world so that a cauldron lookup and a per-chunk count do not allocate.

#### Scenario: No primitive collection copy in the plugin jar
- **WHEN** the plugin jar contents are checked
- **THEN** the plugin jar does not contain an embedded copy of the primitive collection library

#### Scenario: The server provides the primitive collection classes
- **WHEN** the plugin is loaded on a Paper 26.x server
- **THEN** the session registry resolves the primitive collection classes from the server runtime and the plugin loads without a missing-class failure

#### Scenario: The registry stores packed positions
- **WHEN** a brewing session is registered
- **THEN** the registry stores the session under a packed block position and counts it under a packed chunk position without allocating a per-session coordinate object
