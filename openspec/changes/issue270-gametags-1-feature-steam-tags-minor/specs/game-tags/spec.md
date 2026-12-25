# Spec Delta

## Purpose

Lets a player describe, filter and compare their games by tags from one source they choose: Steam's players, or Jev, an AI model. Tags are an optional extra. They stay separate from Store genres, and a missing tag is never treated as evidence.

## ADDED Requirements

### Requirement: Game tags are off until the player chooses a source
Game tags SHALL be off on a fresh install and after an upgrade. While they are off, the app SHALL make no tag request, SHALL show no tags, tag filters or tag comparison, and SHALL NOT interrupt the player to set them up. Every other feature SHALL behave as it does without game tags.

#### Scenario: Fresh install or upgrade
- **WHEN** the app is installed or upgraded and the player has not chosen a tag source
- **THEN** no tag request is made, and sync, Library, genre filters, genre analytics, tracking and backups behave as before

#### Scenario: Source chosen
- **WHEN** the player chooses a source while online
- **THEN** tag lookup starts without waiting for the next Steam sync

#### Scenario: Source chosen while offline
- **WHEN** the player chooses a source without a connection
- **THEN** the choice is kept and lookup starts once a connection returns

### Requirement: One source at a time
The player SHALL choose one source: Steam's player tags or Jev. Steam SHALL be the standard source and SHALL need no other source, account, key or payment. Jev SHALL be an optional alternative. Tags that are shown, filtered and compared SHALL all come from the chosen source, never from a mix.

#### Scenario: Jev is not set up
- **WHEN** the player chooses Steam and has never connected Jev
- **THEN** tags, tag filters and the tag comparison all work, and nothing is sent to TypeSafe

#### Scenario: Switching source
- **WHEN** the player switches from one source to the other
- **THEN** only the new source's tags are used from then on, including while some games are still being looked up

### Requirement: Tag requests contain only what the source needs
A Steam tag request SHALL contain app ids and no Steam ID or Web API key. A Jev request SHALL contain only one game's name, its short Store description, the tag questions and the player's TypeSafe key. Neither SHALL contain play history or any other account detail.

#### Scenario: Steam
- **WHEN** the app looks up Steam tags
- **THEN** Steam receives app ids and no Steam ID, Web API key or play history

#### Scenario: Jev
- **WHEN** the app asks Jev about a game
- **THEN** TypeSafe receives that game's name and short Store description, which the app gets from Steam by app id

### Requirement: Jev is asked only with a Store description
The app SHALL ask Jev about a game only together with that game's short Store description. If Steam's answer for many games at once has none, the app SHALL look for it on the game's own store page. If that has none either, the app SHALL NOT ask Jev about the game and SHALL look for a description again after 30 days. A failed request to Steam SHALL NOT count as a missing description.

#### Scenario: Description only on the store page
- **WHEN** Steam's answer for many games has no description for a game, or refuses it, and the game's store page has one
- **THEN** Jev is asked about the game with the description from its store page

#### Scenario: No description anywhere
- **WHEN** the game's store page has no description either, or Steam refuses that request too
- **THEN** nothing about the game is sent to TypeSafe, and nothing is charged for it
- **AND** its earlier answer stays in use or its tags stay unknown, and the lookup goes on with the other games

#### Scenario: Store page cannot be reached
- **WHEN** the store page request fails because of the connection, a server error or a rate limit
- **THEN** the game waits for a later lookup, and games that have a description are still asked about

### Requirement: Tags stay separate from genres
Tags SHALL be stored and presented separately from Store genres. A tag that names a broad Store genre SHALL be left to genres and SHALL NOT be used as a tag.

#### Scenario: Tag repeats a broad genre
- **WHEN** Steam's tags for a game include RPG and Story Rich
- **THEN** Story Rich is used as a tag, and RPG appears only if the game's Store genres include it

### Requirement: Only strong tags are used
From Steam, the app SHALL use only tags among the first 12 that Steam ranks for a game. From Jev, it SHALL use only tags that Jev gives a probability of at least 70%. A weaker tag SHALL NOT be shown, matched by a filter or counted in a comparison.

#### Scenario: Weak Steam tag
- **WHEN** Steam ranks Open World 17th for a game
- **THEN** the game neither shows Open World nor matches it in a filter or comparison

#### Scenario: Fewer Steam tags than the limit
- **WHEN** Steam reports five tags for a game and none names a broad Store genre
- **THEN** all five are used

#### Scenario: Unsure Jev answer
- **WHEN** Jev gives Open World a probability of 55% for a game
- **THEN** the game neither shows Open World nor matches it in a filter or comparison

### Requirement: Specific tags also count as their general tag
Filters and comparisons SHALL treat a game with a specific Steam tag as also having its general tag. This covers the turn-based, roguelike, co-op and platformer variants, FPS as First-Person, and Third-Person Shooter as Third Person. A game's own tag list SHALL show only tags that its source reported.

#### Scenario: Only a variant is reported
- **WHEN** Steam tags a game Turn-Based Tactics but not Turn-Based, and the player includes Turn-Based
- **THEN** the game matches, and its tag list still shows Turn-Based Tactics without adding Turn-Based

#### Scenario: General tag does not imply a variant
- **WHEN** a game is tagged Turn-Based only, and the player includes Turn-Based Tactics
- **THEN** the game does not match

### Requirement: Missing tags stay unknown
A game that the chosen source has not been asked about, or gave no usable answer for, SHALL have unknown tags. Unknown tags SHALL NOT be presented or counted as the absence of a tag.

#### Scenario: Steam gives no usable answer
- **WHEN** Steam refuses a game that has no saved Steam tags, such as one removed from sale
- **THEN** its tags stay unknown, other games in the same lookup keep their results, and Steam is not asked for its tags again until the normal refresh interval has passed

#### Scenario: The source reports no tags
- **WHEN** the source answers for a game without any tag that the app uses
- **THEN** the game is known to have no tags rather than unknown

### Requirement: Tag lookup is bounded and independent of sync
While a source is chosen, the app SHALL look up tags in the background for library games that it has no answer for. Steam tags SHALL also be refreshed once they are at least 30 days old, with up to 100 games per request. Hidden games SHALL NOT be looked up. Lookup SHALL NOT delay or fail Steam sync.

#### Scenario: New game after a sync
- **WHEN** a sync adds a game while a source is chosen
- **THEN** its tags are looked up after that sync, and the sync's result does not depend on the lookup

#### Scenario: Everything is current
- **WHEN** every eligible game has an answer and none is due for a refresh
- **THEN** no tag request is made

#### Scenario: Interrupted lookup
- **WHEN** a lookup stops after saving answers for some games
- **THEN** those answers are kept and a later run continues with the remaining games

### Requirement: The app never repeats a paid Jev lookup by itself
Choosing Jev SHALL require a confirmation that states how many games will be looked up, the estimated cost, and that the player's own TypeSafe credit pays for it. The app SHALL then ask Jev only about games without a saved Jev answer. It SHALL NOT ask about an answered game again unless the player requests it.

#### Scenario: Before the first lookup
- **WHEN** the player chooses Jev with 273 games still to look up
- **THEN** the app states that number and the estimated cost, says that games without a Store description cost nothing and that later games are looked up without asking again, and sends no game until the player confirms

#### Scenario: New game later
- **WHEN** a sync adds a game while Jev is the chosen source
- **THEN** Jev is asked about that game and about no game that already has an answer

#### Scenario: App update
- **WHEN** an app update changes the tag questions or the Jev model
- **THEN** saved answers stay in use, and no answered game is asked about again until the player requests it

#### Scenario: More games than confirmed
- **WHEN** more games are due for Jev than the player has just confirmed, for example because a restore was running at that moment
- **THEN** none of them is sent, and they wait until the player confirms the new number and its cost

#### Scenario: Nothing left to look up
- **WHEN** the player chooses Jev and every game already has a saved answer, for example from a restored backup
- **THEN** the confirmation says that nothing will be charged now

### Requirement: The player can ask Jev again
While Jev is the chosen source, the player SHALL be able to request a new answer for one game or for every game with a saved Jev answer. The app SHALL first state the number of games and the estimated cost, and SHALL send nothing until the player confirms. A saved answer SHALL stay in use until its replacement is saved, and SHALL be kept if the request fails. The app SHALL NOT promise better tags.

#### Scenario: One game
- **WHEN** the player requests a new answer for one game and confirms
- **THEN** Jev is asked about that game only, with its current Store description and the app's current questions and model

#### Scenario: All games
- **WHEN** the player requests new answers for all games and confirms
- **THEN** each visible library game with a saved answer is asked about again, and an interrupted run later goes on with the remaining games without another confirmation

#### Scenario: Not confirmed
- **WHEN** the player closes the confirmation
- **THEN** nothing is sent, and every answer stays as it was

#### Scenario: No new answer arrives
- **WHEN** a request fails, TypeSafe refuses it, or Steam no longer has a description for the game
- **THEN** the game keeps its earlier answer, and the app says that its tags have not changed

#### Scenario: Tags turned off while games are waiting
- **WHEN** the player turns game tags off or switches source before every new answer has arrived
- **THEN** the remaining games keep their earlier answers, and returning to Jev does not resume the request

#### Scenario: What the player is told
- **WHEN** the app offers to ask Jev again
- **THEN** it says that the tags may stay the same, and that asking again mostly helps after an app update with a newer Jev model or after a game's Store description has changed

### Requirement: A failed lookup keeps the last known tags
A failed lookup or an empty response SHALL leave saved tags in place and SHALL be retried with increasing delays. Saved tags SHALL remain usable offline.

#### Scenario: The source is unreachable
- **WHEN** a lookup fails because of a network, server, overload or rate-limit error
- **THEN** saved tags, tag filters and comparisons keep working, and the lookup is retried later

#### Scenario: A known game is later refused
- **WHEN** Steam gives no usable answer for a game whose Steam tags are already saved
- **THEN** its last known tags stay in use

#### Scenario: Steam stops sending tags
- **WHEN** Steam answers a request without a tag for any of its games, although some of them have saved tags
- **THEN** this counts as a failed lookup, the saved tags stay in use, and no game in that request is recorded as having no tags

#### Scenario: TypeSafe asks for a break
- **WHEN** TypeSafe asks the app to wait, and the player asks Jev again before that time is over
- **THEN** the new request is sent after the break, together with the games that were waiting already

### Requirement: A refused Jev lookup waits for the player
When TypeSafe rejects the key or stops serving the player's account, the app SHALL stop asking Jev and SHALL NOT try again until the player acts. A refusal that concerns a single game SHALL affect only that game. Without a readable key, the app SHALL ask the player for one and SHALL NOT ask Jev about any game. Saved Jev tags SHALL stay in use.

#### Scenario: Key no longer accepted
- **WHEN** TypeSafe rejects the saved key during a lookup
- **THEN** the lookup stops, the Game tags page says that the key is no longer accepted, and saved tags, filters and comparisons keep working

#### Scenario: Credit used up
- **WHEN** TypeSafe refuses further requests because the player's credit is used up
- **THEN** the lookup stops, answers saved so far are kept, and the Game tags page asks the player to check their key and credit

#### Scenario: Rate limit that does not clear
- **WHEN** five lookups in a row end with a rate limit and without a single new answer
- **THEN** the app treats this as a refusal and stops until the player acts

#### Scenario: One game is refused
- **WHEN** TypeSafe refuses the request for one game as invalid
- **THEN** the lookup goes on with the other games, and the refused game keeps its earlier answer, or stays unknown and is not asked about again for 30 days

#### Scenario: Many games are refused
- **WHEN** TypeSafe refuses the requests for five games in a row as invalid
- **THEN** the lookup stops until the player acts, and each of these games is left alone for 30 days like any other refused game, so that they cannot hold up the rest

#### Scenario: Continuing
- **WHEN** the player replaces the key or chooses to try again
- **THEN** the lookup goes on with the games that have no answer yet or are waiting for a new one, except those that were refused in the last 30 days

#### Scenario: Refusal of an earlier key
- **WHEN** the player replaces the key during a lookup, and TypeSafe then refuses a request that was sent with the earlier key
- **THEN** the lookup goes on with the new key, and the page does not report a refusal

#### Scenario: Key can no longer be read
- **WHEN** Jev is the chosen source and the device can no longer decrypt the saved key
- **THEN** Jev stays chosen and its saved tags stay in use, and the lookup goes on once the player has entered a key, without another confirmation

### Requirement: Turning tags off or switching source keeps saved tags
Turning game tags off or choosing the other source SHALL cancel the current source's queued and running lookups, hide its tags and clear any active tag filter. Its saved tags SHALL stay on the device, so that returning to it repeats no lookup that is still current. Genres, play history and other settings SHALL NOT change.

#### Scenario: Turned off during a lookup
- **WHEN** the player turns game tags off while a lookup is running
- **THEN** no further tag request is started, and no tag appears afterwards, even from an answer that was already on its way

#### Scenario: Returning to a source
- **WHEN** the player returns to a source they used before
- **THEN** its saved tags appear at once, and only missing or outdated games are looked up

### Requirement: Jev's token use is counted on the device
The app SHALL add up the input and output tokens that TypeSafe reports with its replies, for the saved key and for all keys together. Every reply with such a report SHALL count, even if its answer is incomplete or no longer saved. A newly saved key SHALL start its own count at zero. Disconnecting Jev or changing the Steam account SHALL NOT reduce the total. The counts SHALL NOT be part of backups.

#### Scenario: Several replies at once
- **WHEN** four replies arrive at the same moment
- **THEN** the tokens of all four are added

#### Scenario: Reply after disconnecting
- **WHEN** a reply arrives after the player has disconnected Jev
- **THEN** its answer is not saved, and its tokens are added to the total

#### Scenario: Another key
- **WHEN** the player replaces the saved key with a different one
- **THEN** the count for the current key starts again at zero with a new date, and the total goes on
- **AND** a late reply to the earlier key is added only to the total

#### Scenario: The same key again
- **WHEN** the player enters the key that is already saved
- **THEN** its count goes on

### Requirement: Disconnecting Jev removes its key and tags
Disconnecting Jev SHALL delete the saved TypeSafe key and every saved Jev answer, after a confirmation that says that only a backup or another paid lookup can bring them back. If Jev is the chosen source, game tags SHALL turn off. Steam's saved tags SHALL NOT change.

#### Scenario: Disconnected while in use
- **WHEN** the player disconnects Jev while it is the chosen source
- **THEN** no further request goes to TypeSafe, its key and tags are gone, and game tags stay off until the player chooses a source

#### Scenario: Disconnected while Steam is in use
- **WHEN** the player disconnects Jev while Steam is the chosen source
- **THEN** Steam's tags stay in use without interruption

### Requirement: The TypeSafe key stays private
The app SHALL use only a TypeSafe key that the player provides, SHALL store it encrypted on the device and SHALL send it only to TypeSafe. The key SHALL NOT appear in backups, logs, diagnostics or error messages, or in full on screen once it is saved. A release build SHALL NOT contain a provider key.

#### Scenario: After saving
- **WHEN** a key has been saved
- **THEN** the app shows it only in masked form

#### Scenario: Backup, diagnostics and logs
- **WHEN** the player exports a backup or opens diagnostics after Jev lookups
- **THEN** neither these nor the app's logs contain any part of the key

### Requirement: Saved tags follow the Steam account
Saved tags from both sources SHALL be removed when the connected Steam account changes. Backups SHALL include Jev's saved answers, because the player paid for them. They SHALL NOT include Steam's tags, the chosen source or the TypeSafe key, and restoring a backup SHALL leave this device's own unchanged.

#### Scenario: Account change while Steam is chosen
- **WHEN** the player connects a different Steam account while Steam is the chosen source
- **THEN** the previous library's tags are removed, and the new library's tags are looked up after its first sync

#### Scenario: Account change while Jev is chosen
- **WHEN** the player connects a different Steam account while Jev is the chosen source
- **THEN** the previous library's tags are removed and game tags turn off, so that Jev is not asked about the new library until the player chooses it again
- **AND** the saved TypeSafe key is kept

#### Scenario: Reinstall or new phone
- **WHEN** the player restores a backup with Jev answers on a new installation
- **THEN** game tags stay off, and once the player has connected and chosen Jev, games with a restored answer show their tags without another paid lookup

#### Scenario: Restore where a source is already chosen
- **WHEN** the player restores a backup while a source is chosen
- **THEN** that choice, the TypeSafe key and Steam's saved tags stay as they are on this device
