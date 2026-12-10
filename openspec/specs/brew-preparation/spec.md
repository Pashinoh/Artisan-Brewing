# brew-preparation Specification

## Purpose

Establishing how an ingredient is prepared before it is brewed: which preparations exist, which
vanilla station produces them, how one matcher resolves a raw or a prepared item into an
ingredient, and how the recipes of the plugin are discovered in the vanilla recipe book.

## Requirements

### Requirement: The preparations are configured
The system SHALL load the preparations of the ingredients from `preparations.yml`, where every entry names a base material, a preparation kind of `crushed` or `dried`, the vanilla stations that produce it, the persistent data tag the prepared item carries, and its optional `item_model`, and SHALL skip an entry that is faulty and report it in the log.

#### Scenario: A preparation loads
- **WHEN** `preparations.yml` holds a complete entry
- **THEN** the system loads that preparation with its material, its kind, its stations, its tag, and its model

#### Scenario: A faulty entry is skipped
- **WHEN** an entry of `preparations.yml` names an unknown material or an unknown preparation kind
- **THEN** the system skips that entry and reports it in the log

### Requirement: Crushing happens at a crafting table or a stonecutter
The system SHALL produce a `crushed` preparation at a vanilla crafting table or at a vanilla stonecutter, and SHALL tag the result with the persistent data tag of the preparation and with its `item_model`.

#### Scenario: A crushed item is crafted
- **WHEN** a player crafts a preparation of the kind `crushed` at a crafting table
- **THEN** the result carries the preparation tag and the model of that preparation

#### Scenario: A crushed item is cut
- **WHEN** a player cuts a preparation of the kind `crushed` at a stonecutter
- **THEN** the result carries the preparation tag and the model of that preparation

### Requirement: Drying happens at a campfire or a smoker
The system SHALL produce a `dried` preparation at a vanilla campfire or at a vanilla smoker after `100` ticks, and SHALL tag the result with the persistent data tag of the preparation and with its `item_model`.

#### Scenario: A dried item takes five seconds
- **WHEN** a player puts a material that has a `dried` preparation into a lit campfire or into a lit smoker
- **THEN** the result appears after `100` ticks and carries the preparation tag and the model of that preparation

### Requirement: One matcher resolves an ingredient
The system SHALL resolve an item into one ingredient key through a single matcher, where the key of a raw item is its material and the key of a prepared item is its material and its preparation kind separated by a colon.

#### Scenario: A raw item resolves to its material
- **WHEN** the matcher reads an item that carries no preparation tag
- **THEN** the key of the item is its material

#### Scenario: A prepared item resolves to material and kind
- **WHEN** the matcher reads an item that carries the preparation tag `crushed`
- **THEN** the key of the item is its material and `crushed` separated by a colon

### Requirement: The recipes compare full ingredient keys
The system SHALL compare the full ingredient keys when it validates the recipes, so that a recipe whose key list is a prefix of the key list of another recipe is rejected only when the full keys match, and a raw ingredient and a prepared variant of the same material SHALL be allowed to appear in different recipes.

#### Scenario: A raw and a prepared variant live in different recipes
- **WHEN** one recipe lists `WHEAT` and another recipe lists `WHEAT:crushed`
- **THEN** the system loads both recipes and rejects neither of them

#### Scenario: A true prefix is still rejected
- **WHEN** the full keys of one recipe are a prefix of the full keys of another recipe
- **THEN** the system rejects one of the two recipes and reports the conflict

### Requirement: A prepared ingredient can be brewed
The system SHALL accept a recipe whose ingredient list names a prepared ingredient, and SHALL match a collected ingredient against the full key of the prepared item.

#### Scenario: A prepared ingredient locks the recipe
- **WHEN** a player adds a crushed item to a cauldron and the recipe names the prepared key
- **THEN** the recipe locks and the item is consumed

#### Scenario: The raw item does not match the prepared key
- **WHEN** a player adds the raw item to a cauldron whose recipe names the prepared key
- **THEN** the recipe does not lock and the raw item is refused

### Requirement: The recipes of the plugin are discovered in the recipe book
The system SHALL discover every registered recipe with the key `artisanbrewing:prep_*` and every recipe with the key `artisanbrewing:vessel_*` in the vanilla recipe book of a player on the first interaction of that player with the brewing machine, SHALL record that the discovery happened once per player in the persistent data container of the player, and SHALL open no custom interface.

#### Scenario: The first station interaction opens the recipe book
- **WHEN** a player interacts with the brewing machine for the first time
- **THEN** the recipes of the preparations and the recipes of the vessels appear in the vanilla recipe book of that player

#### Scenario: The discovery happens once per player
- **WHEN** the same player interacts with the brewing machine again
- **THEN** the system performs no second discovery because the flag of that player is already set

#### Scenario: No custom interface is used
- **WHEN** the discovery runs
- **THEN** the player sees the vanilla recipe book and no interface of the plugin
