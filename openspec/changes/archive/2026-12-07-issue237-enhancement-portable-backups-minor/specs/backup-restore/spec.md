# Spec Delta

## MODIFIED Requirements

### Requirement: Automatic rolling snapshots

After a successful Steam library sync, the system SHALL write a portable JSON backup to the authorized shared folder when automatic backups are enabled and due. The minimum interval SHALL be configurable and default to 24 hours. The system SHALL apply the configured retention limit, which defaults to seven, to verified backups managed by this installation in the active folder.

#### Scenario: Snapshot written after sync when due

- **WHEN** a manual or periodic Steam library sync succeeds with automatic backups enabled and an authorized, writable folder
- **AND** the active folder has no verified managed backup or the configured interval has elapsed
- **THEN** the system saves a new backup in the authorized folder using the existing versioned format
- **AND** the periodic trigger can run with the app closed and after reboot, subject to Android's existing scheduling constraints

#### Scenario: Snapshot skipped when not due

- **WHEN** a Steam library sync succeeds before the minimum interval has elapsed since the newest verified managed backup in the active folder
- **THEN** the system waits for a later successful sync before writing another backup

#### Scenario: Oldest snapshot discarded beyond retention count

- **WHEN** publishing a verified automatic backup would exceed the configured retention count
- **THEN** the system removes the oldest managed backups from the active folder until the managed count meets the limit, subject to successful deletion
- **AND** it preserves files it cannot identify as owned by this installation, including backups from a previous installation and unrelated documents

#### Scenario: Auto-snapshot disabled

- **WHEN** a Steam library sync succeeds while automatic backups are disabled
- **THEN** the system skips the automatic write

### Requirement: Restoring from an automatic snapshot

The system SHALL list available managed backups and remaining private snapshots with their timestamps. Restore SHALL use the manual import size limit, version decoding, validation, cross-account confirmation and merge rules.

#### Scenario: Snapshot list shown

- **WHEN** the player opens Backups & snapshots
- **THEN** available backups appear newest first with their timestamps
- **AND** the page identifies private snapshots that have yet to be moved to a shared folder

#### Scenario: Restoring a listed snapshot

- **WHEN** the player selects Restore on a backup
- **THEN** a readable, valid backup follows the same confirmation and merge flow as a manually imported file
- **AND** a missing, unreadable or invalid backup produces an actionable error before any merge starts

#### Scenario: Restoring after reinstall or clearing app data

- **WHEN** the player reinstalls Backlogium or clears its data and selects a saved portable backup with Import backup
- **THEN** the shared file is available for the existing validated restore flow
- **AND** the player can authorize the folder again to resume automatic backups

## ADDED Requirements

### Requirement: Automatic backup destination is user-authorized

The system SHALL let the player select a writable, user-accessible backup folder outside app-specific storage through Android's directory picker. The selected folder and its read/write access SHALL persist across process restarts and device reboots where the provider supports persistent grants.

#### Scenario: Folder access needs attention

- **WHEN** an automatic backup is due and the folder is unconfigured, has lost access, is missing, or is unavailable
- **THEN** the system pauses that write, preserves the schedule preferences and existing backups, and exposes a relevant next action
- **AND** the Steam sync retains its own result

#### Scenario: Player changes the destination

- **WHEN** the player authorizes a usable replacement folder
- **THEN** future automatic backups use the new folder and files already saved to the previous folder remain available through Import backup
- **AND** an interrupted or unsuccessful folder selection leaves the previous selection in effect

### Requirement: Only verified automatic backups are published

The system SHALL count a new automatic backup toward its interval and retention only after verifying the saved document against the complete backup. It SHALL record the backup outcome independently of Steam sync and distinguish a verified write with incomplete retention from a failed write.

#### Scenario: Write fails or stops before verification

- **WHEN** the provider rejects a write, runs out of space, or the process stops before a complete backup is verified
- **THEN** the partial file is excluded from the available backups
- **AND** the last verified backup and other existing copies are preserved, no retention is triggered by that attempt, and the next eligible sync can retry
- **AND** a detected failure is available to Settings after restart

#### Scenario: Retention cannot finish

- **WHEN** a backup is verified but the provider refuses to delete an older managed file
- **THEN** the new backup remains available and the system reports the incomplete cleanup without treating the write as failed

### Requirement: Legacy automatic snapshots migrate safely

Once the player authorizes the shared folder, the system SHALL copy valid private automatic snapshots while preserving their contents and original timestamps. It SHALL verify each destination copy before retiring its source and make interrupted migration safe to retry.

#### Scenario: Private backup is copied successfully

- **WHEN** a valid private snapshot is found at either legacy location and the destination is available
- **THEN** one verified portable copy is made available before the private copy is retired
- **AND** an existing unrelated or different backup at the destination is preserved

#### Scenario: Migration is interrupted or cannot verify a copy

- **WHEN** access is lost, the copy fails verification, or the app stops partway through migration
- **THEN** private sources without verified copies stay available for restore and retry
- **AND** a retry recognizes verified copies and converges without duplicates or overwrites

### Requirement: Saved backups can be shared

The system SHALL let the player send the latest available successful backup or a selected available backup through the Android Sharesheet. Before handoff it SHALL disclose the personal library and history data, verify the selected bytes match a valid app-produced backup that excludes credentials, and grant temporary read access to only those bytes through a content URI with a readable filename and appropriate MIME type.

#### Scenario: Player confirms sharing a valid saved backup

- **WHEN** the player confirms sharing an available backup
- **THEN** the Sharesheet receives the selected backup's existing bytes
- **AND** the stored copy is preserved and the recipient can use Import backup with its existing safeguards

#### Scenario: Player cancels the share

- **WHEN** the player dismisses the disclosure or the Sharesheet
- **THEN** Backlogium returns to the backup page with the stored copy available

#### Scenario: Selected backup cannot be shared

- **WHEN** the selected backup is missing, unreadable, oversized, invalid, or has changed since verification
- **THEN** the system shows an actionable error before handing any bytes to share targets
- **AND** it preserves the stored backups
