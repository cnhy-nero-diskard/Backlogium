# Spec Delta

## MODIFIED Requirements

### Requirement: One source at a time
The player SHALL choose one source: Steam's player tags or Jev. Steam SHALL be the standard source and SHALL need no other source, account, key or payment. Jev SHALL be an optional alternative. Tags that are shown, filtered and compared SHALL all come from the chosen source, never from a mix. Tags that the player has checked SHALL count as Jev's tags.

#### Scenario: Jev is not set up
- **WHEN** the player chooses Steam and has never connected Jev
- **THEN** tags, tag filters and the tag comparison all work, and nothing is sent to TypeSafe

#### Scenario: Switching source
- **WHEN** the player switches from one source to the other
- **THEN** only the new source's tags are used from then on, including while some games are still being looked up

#### Scenario: Some games are checked
- **WHEN** Jev is the chosen source and the player has checked some games
- **THEN** these games have the tags that the player saved, the others have Jev's, and none has a tag because of Steam

### Requirement: Only strong tags are used
From Steam, the app SHALL use only tags among the first 12 that Steam ranks for a game. From Jev, it SHALL use only tags that Jev gives a probability of at least 70%, unless the player has checked the game's tags. A weaker tag SHALL NOT be presented as one of the game's tags, matched by a filter or counted in a comparison.

#### Scenario: Weak Steam tag
- **WHEN** Steam ranks Open World 17th for a game
- **THEN** the game neither shows Open World nor matches it in a filter or comparison

#### Scenario: Fewer Steam tags than the limit
- **WHEN** Steam reports five tags for a game and none names a broad Store genre
- **THEN** all five are used

#### Scenario: Unsure Jev answer
- **WHEN** Jev gives Open World a probability of 55% for a game that the player has not checked
- **THEN** the game neither shows Open World as its tag nor matches it in a filter or comparison

#### Scenario: Unsure Jev answer for a checked game
- **WHEN** Jev gives Open World a probability of 55% for a game, and the player has added it while checking the game's tags
- **THEN** the game shows Open World and matches it in filters and comparisons

### Requirement: Missing tags stay unknown
A game that the chosen source has not been asked about, or gave no usable answer for, SHALL have unknown tags unless the player has checked them. Unknown tags SHALL NOT be presented or counted as the absence of a tag.

#### Scenario: Steam gives no usable answer
- **WHEN** Steam refuses a game that has no saved Steam tags, such as one removed from sale
- **THEN** its tags stay unknown, other games in the same lookup keep their results, and Steam is not asked for its tags again until the normal refresh interval has passed

#### Scenario: The source reports no tags
- **WHEN** the source answers for a game without any tag that the app uses
- **THEN** the game is known to have no tags rather than unknown

#### Scenario: Tags chosen by the player
- **WHEN** Jev has no answer for a game and the player saves its tags
- **THEN** the game's tags are known, and a tag that the player did not choose counts as absent

### Requirement: Tag lookup is bounded and independent of sync
While a source is chosen, the app SHALL look up tags in the background for library games that it has no answer for. Steam tags SHALL also be refreshed once they are at least 30 days old, with up to 100 games per request. Hidden games SHALL NOT be looked up, and Jev SHALL NOT be asked about games that the player has checked. Lookup SHALL NOT delay or fail Steam sync.

#### Scenario: New game after a sync
- **WHEN** a sync adds a game while a source is chosen
- **THEN** its tags are looked up after that sync, and the sync's result does not depend on the lookup

#### Scenario: Everything is current
- **WHEN** every eligible game has an answer and none is due for a refresh
- **THEN** no tag request is made

#### Scenario: Interrupted lookup
- **WHEN** a lookup stops after saving answers for some games
- **THEN** those answers are kept and a later run continues with the remaining games

### Requirement: The player can ask Jev again
While Jev is the chosen source, the player SHALL be able to request a new answer for one game or for every game with a saved Jev answer, except games whose tags the player has checked. The app SHALL first state the number of games and the estimated cost, and SHALL send nothing until the player confirms. A saved answer SHALL stay in use until its replacement is saved, and SHALL be kept if the request fails. The app SHALL NOT promise better tags.

#### Scenario: One game
- **WHEN** the player requests a new answer for one game and confirms
- **THEN** Jev is asked about that game only, with its current Store description and the app's current questions and model

#### Scenario: All games
- **WHEN** the player requests new answers for all games and confirms
- **THEN** each visible library game that has a saved answer and is not checked is asked about again, and an interrupted run later goes on with the remaining games without another confirmation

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

### Requirement: Disconnecting Jev removes its key and tags
Disconnecting Jev SHALL delete the saved TypeSafe key and every saved Jev answer, after a confirmation that says that only a backup or another paid lookup can bring them back. Tags that the player has checked SHALL be kept, and the confirmation SHALL say so if there are any. If Jev is the chosen source, game tags SHALL turn off. Steam's saved tags SHALL NOT change.

#### Scenario: Disconnected while in use
- **WHEN** the player disconnects Jev while it is the chosen source
- **THEN** no further request goes to TypeSafe, its key and answers are gone, and game tags stay off until the player chooses a source

#### Scenario: Disconnected while Steam is in use
- **WHEN** the player disconnects Jev while Steam is the chosen source
- **THEN** Steam's tags stay in use without interruption

#### Scenario: Disconnected after checking games
- **WHEN** the player disconnects Jev after checking games, and later connects and chooses it again
- **THEN** the checked games have their checked tags again, without a new answer from Jev

### Requirement: Saved tags follow the Steam account
Saved tags from both sources, and the tags that the player has checked, SHALL be removed when the connected Steam account changes. Backups SHALL include Jev's saved answers, because the player paid for them, and the checked tags. They SHALL NOT include Steam's tags, the chosen source or the TypeSafe key, and restoring a backup SHALL leave this device's own unchanged.

#### Scenario: Account change while Steam is chosen
- **WHEN** the player connects a different Steam account while Steam is the chosen source
- **THEN** the previous library's tags are removed, and the new library's tags are looked up after its first sync

#### Scenario: Account change while Jev is chosen
- **WHEN** the player connects a different Steam account while Jev is the chosen source
- **THEN** the previous library's tags are removed and game tags turn off, so that Jev is not asked about the new library until the player chooses it again
- **AND** the saved TypeSafe key is kept

#### Scenario: Reinstall or new phone
- **WHEN** the player restores a backup with Jev answers and checked tags on a new installation
- **THEN** game tags stay off, and once the player has connected and chosen Jev, games with a restored answer or restored checked tags show their tags without another paid lookup

#### Scenario: Restore where a source is already chosen
- **WHEN** the player restores a backup while a source is chosen
- **THEN** that choice, the TypeSafe key and Steam's saved tags stay as they are on this device

## ADDED Requirements

### Requirement: The player can check a game's tags
While Jev is the chosen source, the player SHALL be able to check the tags of each visible library game by confirming them as they are, or by removing and adding tags from Jev's list. Saving SHALL store the complete list of the game's tags, and nothing SHALL be stored before that. Checked tags SHALL stay on the device and in its backups, and SHALL NOT be sent to Steam or TypeSafe.

#### Scenario: Confirmed as they are
- **WHEN** the player confirms a game's tags without a change
- **THEN** exactly these tags are saved, and the game counts as checked

#### Scenario: Corrected
- **WHEN** the player removes Horror, adds Open World and saves
- **THEN** the game has Open World and its other tags, but no longer Horror, and counts as checked

#### Scenario: No tag fits
- **WHEN** the player removes every tag and saves
- **THEN** the game is known to have no tags, and counts as checked

#### Scenario: Game that Jev has no answer for
- **WHEN** Jev has no answer for a game, for example because the game has no Store description
- **THEN** the player can choose the game's tags from the same list

#### Scenario: Closed without saving
- **WHEN** the player closes the check of a game without saving
- **THEN** its tags stay as they were, and so does whether it counts as checked

#### Scenario: Another source
- **WHEN** Steam is the chosen source or game tags are off
- **THEN** the app does not offer to check tags

### Requirement: Checked tags replace Jev's answer
While Jev is the chosen source, a checked game SHALL have exactly the tags that the player saved, wherever tags are shown, filtered or compared. They SHALL stay as saved, whatever Jev answers later, until the player changes them or goes back to Jev's tags.

#### Scenario: Filters and comparison
- **WHEN** the player has removed Horror from a game
- **THEN** the game no longer matches Horror in Library's filters, and its time no longer counts toward Horror in Analytics

#### Scenario: Another answer from Jev
- **WHEN** a Jev answer is saved for a game that is already checked
- **THEN** the game's tags do not change

#### Scenario: App update
- **WHEN** an app update changes Jev's model, its questions or the probability from which its tags count
- **THEN** checked games keep their tags

#### Scenario: Switching source
- **WHEN** the player switches to Steam and later returns to Jev
- **THEN** only Steam's tags are used in between, and the checked tags are used again afterwards

### Requirement: Jev is not asked about checked games
The app SHALL leave checked games out of Jev lookups, and out of every number of games and estimated cost that it asks the player to confirm.

#### Scenario: Asking again about all games
- **WHEN** Jev has answered for 351 games, the player has checked 39 of them and asks Jev again about all games
- **THEN** the confirmation states 312 games and their estimated cost, and no checked game is sent to TypeSafe

#### Scenario: Checked before Jev has answered
- **WHEN** the player has saved the tags of a game that Jev has no answer for
- **THEN** later lookups leave the game out

#### Scenario: Checked during a lookup
- **WHEN** the player checks a game while a lookup that covers it is running
- **THEN** Jev can still answer for it once, and the checked tags do not change

#### Scenario: Checked while waiting for a new answer
- **WHEN** the player checks a game for which a new answer was requested and has not arrived
- **THEN** the request is dropped, and the app does not claim that Jev has answered again

### Requirement: The player can go back to Jev's tags
The player SHALL be able to discard the checked tags of a game. The game SHALL then have the tags of Jev's saved answer and no longer count as checked. Without a saved answer, its tags SHALL be unknown.

#### Scenario: With a saved answer
- **WHEN** the player goes back to Jev's tags for a game with a saved answer
- **THEN** its tags follow that answer at once, and nothing is sent to TypeSafe for it

#### Scenario: Without a saved answer
- **WHEN** the player goes back to Jev's tags for a game without a saved answer
- **THEN** its tags are unknown, and the next lookup covers it like a newly added game
