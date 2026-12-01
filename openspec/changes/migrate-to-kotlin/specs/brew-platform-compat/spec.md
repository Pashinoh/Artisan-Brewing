# Spec Delta

## MODIFIED Requirements

### Requirement: Lowest API baseline
The system SHALL be compiled against Paper API at release 26.1 as the lowest supported version, and SHALL not use APIs that only exist at releases 26.x later than 26.1.

#### Scenario: Compilation uses the 26.1 artifact
- **WHEN** the project is built
- **THEN** compilation uses `paper-api` artifact at the 26.1 line and a JVM toolchain of version 25

#### Scenario: Newer APIs are not used
- **WHEN** the plugin code requires an API newly available at a release after 26.1
- **THEN** that API is not used and features dependent on it are unavailable at 26.1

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

## ADDED Requirements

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
