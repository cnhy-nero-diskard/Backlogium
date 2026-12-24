# Spec Delta

## Purpose

Lets a player describe, filter and compare their games by the tags Steam players give them. Tags are an optional extra: they stay separate from Store genres, and a missing tag is never treated as evidence.

## ADDED Requirements

### Requirement: Game tags are off until the player turns them on
Game tags SHALL be off on a fresh install and after an upgrade. While they are off, the app SHALL make no tag request, SHALL show no tags, tag filters or tag comparison, and SHALL NOT interrupt the player to set them up. Every other feature SHALL behave as it does without game tags.

#### Scenario: Fresh install or upgrade
- **WHEN** the app is installed or upgraded and the player has not turned game tags on
- **THEN** no tag request is made, and sync, Library, genre filters, genre analytics, tracking and backups behave as before

#### Scenario: Turned on
- **WHEN** the player turns game tags on while connected
- **THEN** tag lookup starts without waiting for the next Steam sync

#### Scenario: Turned on while offline
- **WHEN** the player turns game tags on without a connection
- **THEN** the choice is kept and lookup starts once a connection returns

### Requirement: Steam tags work on their own
Steam's player tags SHALL be the standard source and SHALL need no other source, account, key or payment. Any other source SHALL be an optional alternative that a player chooses in place of Steam's tags. Tags that are shown, filtered and compared SHALL all come from the one chosen source, never from a mix.

#### Scenario: No other provider set up
- **WHEN** the player turns game tags on and has set up no other provider
- **THEN** tags, tag filters and the tag comparison all work from Steam's tags alone

#### Scenario: What a tag request contains
- **WHEN** the app looks up Steam tags
- **THEN** the request contains app ids and no Steam ID, Web API key or play history

### Requirement: Tags stay separate from genres
Tags SHALL be stored and presented separately from Store genres. A tag that names a broad Store genre SHALL be left to genres and SHALL NOT be used as a tag.

#### Scenario: Tag repeats a broad genre
- **WHEN** Steam's tags for a game include RPG and Story Rich
- **THEN** Story Rich is used as a tag, and RPG appears only if the game's Store genres include it

### Requirement: Only a game's strongest tags are used
The app SHALL use only tags among the first 12 that Steam ranks for a game, because weaker tags are often wrong. A weaker tag SHALL NOT be shown, matched by a filter or counted in a comparison.

#### Scenario: Weak tag
- **WHEN** Steam ranks Open World 17th for a game
- **THEN** the game neither shows Open World nor matches it in a filter or comparison

#### Scenario: Fewer tags than the limit
- **WHEN** Steam reports five tags for a game and none names a broad Store genre
- **THEN** all five are used

### Requirement: Specific tags also count as their general tag
Filters and comparisons SHALL treat a game with a specific tag as also having its general tag. This covers the turn-based, roguelike, co-op and platformer variants, FPS as First-Person, and Third-Person Shooter as Third Person. A game's own tag list SHALL show only tags that Steam reported for it.

#### Scenario: Only a variant is reported
- **WHEN** a game is tagged Turn-Based Tactics but not Turn-Based, and the player includes Turn-Based
- **THEN** the game matches, and its tag list still shows Turn-Based Tactics without adding Turn-Based

#### Scenario: General tag does not imply a variant
- **WHEN** a game is tagged Turn-Based only, and the player includes Turn-Based Tactics
- **THEN** the game does not match

### Requirement: Missing tags stay unknown
A game that has not been looked up, or for which Steam gives no usable answer, SHALL have unknown tags. Unknown tags SHALL NOT be presented or counted as the absence of a tag.

#### Scenario: Steam gives no usable answer
- **WHEN** Steam refuses a game that has no saved tags, such as one removed from sale
- **THEN** its tags stay unknown, other games in the same lookup keep their results, and the game is not asked for again until the normal refresh interval has passed

#### Scenario: Steam reports no tags
- **WHEN** Steam answers for a game and reports no tags
- **THEN** the game is known to have no tags rather than unknown

### Requirement: Tag lookup is bounded and independent of sync
While game tags are on, the app SHALL look up tags in the background for library games that are missing them or were last checked at least 30 days ago, missing games first and up to 100 games per request. Hidden games SHALL NOT be looked up. Lookup SHALL NOT delay or fail Steam sync.

#### Scenario: New game after a sync
- **WHEN** a sync adds a game while game tags are on
- **THEN** its tags are looked up after that sync, and the sync's result does not depend on the lookup

#### Scenario: Everything is current
- **WHEN** every eligible game was checked less than 30 days ago
- **THEN** no tag request is made

#### Scenario: Interrupted lookup
- **WHEN** a lookup stops after saving tags for some games
- **THEN** those tags are kept and a later run continues with the remaining games

### Requirement: A failed lookup keeps the last known tags
A failed lookup or an empty response SHALL leave saved tags in place and SHALL be retried with increasing delays. Saved tags SHALL remain usable offline.

#### Scenario: Steam is unreachable
- **WHEN** a refresh fails because of a network, server or rate-limit error
- **THEN** saved tags, tag filters and comparisons keep working, and the lookup is retried later

#### Scenario: A known game is later refused
- **WHEN** Steam gives no usable answer for a game whose tags are already saved
- **THEN** its last known tags stay in use

### Requirement: Turning game tags off removes them
Turning game tags off SHALL cancel queued and running lookups, remove saved tags and clear any active tag filter. It SHALL NOT change genres, play history or any other setting.

#### Scenario: Turned off during a lookup
- **WHEN** the player turns game tags off while a lookup is running
- **THEN** no further tag request is started, and no tag appears afterwards, even from an answer that was already on its way

#### Scenario: Turned on again
- **WHEN** the player turns game tags back on
- **THEN** tags are looked up again

### Requirement: Saved tags belong to this device and account
Saved tags SHALL be removed when the connected Steam account changes and SHALL NOT be included in backups. Restoring a backup SHALL leave this device's game tags choice unchanged.

#### Scenario: Account change
- **WHEN** the player connects a different Steam account while game tags are on
- **THEN** the previous library's tags are removed, and the new library's tags are looked up after its first sync

#### Scenario: Backup and restore
- **WHEN** the player exports a backup and later restores it
- **THEN** the file contains no tags, and game tags stay on or off as they were on this device
