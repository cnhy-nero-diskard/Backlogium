# Spec Delta

## ADDED Requirements

### Requirement: Backups carry checked tags
Backups and snapshots SHALL include the tags of every game that the player has checked, with the game's app ID, the time of the check and the version of the tag list it used, whichever tag source is chosen. Supported backups without checked tags SHALL remain importable and SHALL leave checked tags on the device unchanged.

#### Scenario: Round trip
- **WHEN** a backup with checked tags is restored on a device without any
- **THEN** every checked game has the same tags, time and list version as before, including games that were checked without any tag

#### Scenario: Older backup
- **WHEN** the player restores a supported backup that has no checked tags
- **THEN** it restores as before, and games checked on the device stay as they are

#### Scenario: Backup without Jev's answers
- **WHEN** a backup leaves out Jev's answers because only they would exceed the import size limit
- **THEN** it still includes the checked tags

#### Scenario: Unknown tag
- **WHEN** a backup contains a checked tag that this app version does not know, for example from a newer version
- **THEN** the tag is kept with the game but not shown, and the game's other checked tags are used

#### Scenario: Invalid entry
- **WHEN** a backup contains checked tags with an invalid app ID, a game missing from the backup's own list, an implausible time, or a second entry for the same game
- **THEN** the import is rejected before any write

### Requirement: Restoring checked tags keeps the later check
Import SHALL merge checked tags by app ID. The more recent check of a game SHALL win as a whole, or the device's own when both have the same time. Import SHALL NOT change the chosen source or start a paid lookup because of checked tags.

#### Scenario: Later check on the device
- **WHEN** the player has checked a game on the device after the backup was written
- **THEN** the device's tags for it are kept

#### Scenario: Later check in the backup
- **WHEN** the backup holds a more recent check of a game than the device, or the device has none
- **THEN** the backup's tags for it are saved in the same all-or-nothing import as the rest of the file

#### Scenario: Back to Jev's tags since the backup
- **WHEN** a game was checked when the backup was written, and the player has gone back to Jev's tags since
- **THEN** restoring the backup makes the game checked again

#### Scenario: Restored game without a Jev answer
- **WHEN** an import brings checked tags for a game that has no Jev answer
- **THEN** the game is not among those that wait for the player to confirm a lookup

#### Scenario: Backup from another account
- **WHEN** the player confirms importing a backup from another Steam account
- **THEN** its checked tags merge by the same rule as Jev's answers, because they describe games and not the player
