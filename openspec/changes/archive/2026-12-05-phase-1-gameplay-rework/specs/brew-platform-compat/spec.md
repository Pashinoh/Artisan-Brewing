# Spec Delta

## Purpose

Establishing the runtime baseline and build configuration that makes the Artisan Brewing plugin run on Paper 26.x and remains runnable on subsequent 26.x releases: the API version used as baseline, the declared api-version value, build constraint on API usage, build toolchain, and cross-version testing.

## ADDED Requirements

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
