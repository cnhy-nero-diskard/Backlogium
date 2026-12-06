# Spec Delta

## MODIFIED Requirements

### Requirement: Data & Backup section

Storage & backups SHALL offer a focused Backups & snapshots page separate from history import. The page SHALL provide destination controls and backup status, the automatic-backup toggle, adjustable retention and interval, available backups with their actions, and manual Export backup and Import backup.

#### Scenario: Data & Backup section shown

- **WHEN** the player opens Settings → Storage & backups → Backups & snapshots
- **THEN** the page shows the selected folder's display name when configured, the automatic-backup toggle, retention count, interval, backup list, and manual export and import actions
- **AND** the page offers the appropriate action to choose, change, or reconnect the backup folder

#### Scenario: Manual actions independent of the toggle

- **WHEN** automatic backups are disabled, paused, or have no authorized folder
- **THEN** the manual Export backup and Import backup actions remain visible and usable
- **AND** readable backups already available to the app retain their actions

#### Scenario: Adjusting retention count

- **WHEN** the player changes the backup retention count and confirms
- **THEN** the new count is persisted and used the next time retention runs after a verified automatic write

#### Scenario: Adjusting snapshot interval

- **WHEN** the player changes the automatic backup interval and confirms
- **THEN** the new interval is persisted and used the next time a successful Steam library sync evaluates whether a backup is due

#### Scenario: Automatic backups need a folder

- **WHEN** automatic backups are enabled but folder access is missing or has been revoked
- **THEN** the page explains that automatic writes are paused and offers the relevant folder picker action
- **AND** the page distinguishes available private snapshots from shared backup files

#### Scenario: Background backup result is visible

- **WHEN** the player views or returns to Backups & snapshots after automatic backup work
- **THEN** the page reflects newly available backups and shows the active folder's last verified write time when known
- **AND** it displays any current storage or cleanup problem with an actionable next step, even after process restart

#### Scenario: Migration is in progress or interrupted

- **WHEN** private snapshots are being copied or a migration still needs attention
- **THEN** the page shows the copy state and any action needed to resume it
- **AND** the player's remaining readable private snapshots stay accessible

#### Scenario: Sharing or deleting a backup requires a selection

- **WHEN** the page shows one or more available backups
- **THEN** it offers Share backup for the newest available backup and Share backup, Restore, and confirmed Delete for each available entry
- **AND** beginning a share presents the selected file and the personal-data disclosure before opening the Sharesheet
- **AND** an unavailable file or destination results in an actionable message

#### Scenario: Finding backup settings with search

- **WHEN** the player searches Settings for the backup folder or backup sharing controls
- **THEN** results reflect the controls' availability and open the matching control on Backups & snapshots
- **AND** search uses localized control labels and synonyms without revealing saved folder paths or backup filenames
