# Spec Delta

## ADDED Requirements

### Requirement: Backups carry Jev's saved answers
Backups and snapshots SHALL include every saved Jev answer with its app ID, its time, and the model and question list it came from, whichever tag source is chosen. They SHALL NOT include the TypeSafe key, the chosen source, Steam's tags or a request that is still waiting. Supported backups without Jev answers SHALL remain importable and SHALL leave saved answers unchanged.

#### Scenario: Round trip
- **WHEN** a backup with Jev answers is restored on a device without any
- **THEN** every answer is saved with its original time, model, question list and probabilities

#### Scenario: What stays out
- **WHEN** a backup is written while Jev is connected and chosen, and a request to ask again is waiting
- **THEN** the file contains no part of the TypeSafe key, no chosen source, no Steam tags and no waiting request

#### Scenario: Older backup
- **WHEN** the player restores a supported backup that has no Jev answers
- **THEN** it restores as before, and Jev answers already on the device are unchanged

#### Scenario: Invalid answer
- **WHEN** a backup contains a Jev answer with an invalid app ID, a game missing from the backup's own list, an implausible time, a probability outside 0 to 1, or a second answer for the same game
- **THEN** the import is rejected before any write

### Requirement: Restoring Jev answers keeps newer ones and spends nothing
Import SHALL merge Jev answers by app ID and keep the more recent one, or the device's own when both have the same time. Import SHALL NOT connect Jev, change the chosen source or start a paid lookup. If Jev is the chosen source and visible library games are due for a Jev lookup after an import, lookups SHALL wait until the player confirms the number of games and the estimated cost.

#### Scenario: Newer answer on the device
- **WHEN** the device holds a more recent answer for a game than the backup
- **THEN** the device's answer is kept

#### Scenario: Newer answer in the backup
- **WHEN** the backup holds a more recent answer for a game than the device, or the device has none
- **THEN** the backup's answer is saved in the same all-or-nothing import as the rest of the file

#### Scenario: Jev is not the chosen source
- **WHEN** a backup with Jev answers is restored while game tags are off or Steam is the chosen source
- **THEN** the answers are saved but not shown, the choice stays as it was, and nothing is sent to TypeSafe

#### Scenario: Games without an answer after a restore
- **WHEN** Jev is the chosen source and an import adds games without a Jev answer or makes such games visible again
- **THEN** the next Steam sync looks up none of them, and they wait for the player's confirmation

#### Scenario: Jev is confirmed during a restore
- **WHEN** the player confirms a number of games for Jev while an import is running, and the import leaves more games due than that
- **THEN** none of them is sent to TypeSafe until the player confirms the new number and its cost

#### Scenario: Backup from another account
- **WHEN** the player confirms importing a backup from another Steam account
- **THEN** its Jev answers merge by the same rule, because they describe games and not the player

### Requirement: Jev's answers never cost the player a backup
When a backup would exceed the import size limit only because of Jev's answers, the app SHALL write it without them, and SHALL tell the player that they were left out.

#### Scenario: Automatic backup
- **WHEN** an automatic backup fits the limit without Jev's answers but not with them
- **THEN** it is saved without them and counts as a verified backup, and Backups & snapshots says that Jev's answers were left out

#### Scenario: Manual export
- **WHEN** a manual export fits the limit without Jev's answers but not with them
- **THEN** the exported file leaves them out and can be imported again, and the app says so when the export finishes
