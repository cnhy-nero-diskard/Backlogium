# Design

## Context

`SnapshotStore` holds versioned JSON in `noBackupFilesDir/backup_snapshots`. Older installs can also have files in `filesDir/backup_snapshots`. The current Steam worker writes directly to a final private filename while holding the sync barrier, and discards write errors. Settings loads the list from the store, and manual export and restore already use `BackupExportMapper`, the versioned decoder and validator, and the shared merge flow.

## Goals / Non-Goals

**Goals**

- Give the worker a destination it can reopen independently of the Settings screen.
- Make a verified file the point at which a scheduled write advances the interval and permits cleanup.
- Keep file ownership, backup preparation, and provider access in the data layer. Expose backup entries and operation state to Settings through the repository.

**Non-Goals**

- This design covers JSON backup files. Room and DataStore journals remain private for import recomputation and history re-filing.
- Android's chosen storage provider owns the folder and the Sharesheet target owns delivery. The app's restore flow remains the entry point for the recipient.

## Decisions

### Authorize a shared folder through the system picker

Use `ACTION_OPEN_DOCUMENT_TREE` with Android's on-device Documents provider as the supported baseline. A dedicated folder such as `Documents/Backlogium/Backups` keeps backup files easy to find. The player may choose another shared SAF folder that supports the required read, create, rename, and delete operations. App-specific directories are ineligible. SAF grants access to the selected tree without broad storage permission, and shared documents survive removal of the app. App-private storage and Android-managed application backups do not give the player an independently importable file. [Android shared storage guide](https://developer.android.com/training/data-storage/shared/documents-files)

Persist the granted read and write flags and the tree URI after validating the proposed destination. Keep the prior selection through canceled or failed changes. A change sends future writes to the newly authorized folder. Earlier folders remain accessible through the manual file picker or by selecting the folder again. Check the grant and the folder on use because access can be revoked and providers can disappear independently of a saved URI.

### Attach new backup attempts to completed library syncs

Keep the existing automatic-backup preference, 24-hour default minimum interval, seven-backup default retention, and the manual and periodic library sync triggers. Run the backup step after the poll's durable finalization, including when a worker resumes a committed poll. Assess the active folder and its newest verified managed backup when determining whether work is due. A new folder without a verified managed backup is eligible at the next successful sync. An extra periodic trigger would need a separate policy for exporting stale library data.

Build the payload through `BackupExportMapper` using its consistent Room read and the worker's account admission. Keep SAF I/O outside the sync coordinator and the noncancellable poll-commit section. Serialize file publication, folder replacement, deletion, and retention in the backup repository. Bind an attempt to its admitting account and folder selection so the operation cannot switch to a new account's data or a replacement folder midstream. Ordinary backup errors record a backup result and leave the committed sync result available. Cancellation leaves a recoverable attempt and the next successful sync can retry a due write.

### Verify publication before advancing the interval or pruning

Stage the canonical JSON privately, using the existing size limit, decoder, and validator to ensure the payload can be restored. Write the bytes to a uniquely named pending document, close it, and verify a bounded readback against the staged content. Publish it under a readable timestamped name such as `Backlogium-backup-20261206T120000Z-a1b2.json`. Use the URI returned after renaming and verify the published file's bytes, display name, and MIME type. A provider that cannot publish the verified document yields an actionable storage failure. [Android document operations](https://developer.android.com/reference/android/provider/DocumentsContract)

Persist enough information to recognize an interrupted publish and to reconcile a verified file after process restart, with a unique attempt identity and content fingerprint. Advance the destination's last success and expose the backup in the list only after publication and verification. Keep the prior verified time if a write fails, and surface permission loss, missing or unavailable providers, insufficient space, unsupported operations, or incomplete cleanup through the focused page. Refresh its list and outcome from the repository when background state changes.

Track the destination and identities of documents created and verified by this installation, including migrated copies. Use those records and content verification to establish ownership before automatic deletion. A timestamped name or legal backup format alone cannot establish ownership. Prune only after a successful automatic write, with the newest verified backups first in the retained set. Failed writes and migration attempts cannot trigger pruning. If deletion fails, report incomplete retention alongside the successful save. The original files remain importable after reinstall or clear data, when the ownership records and folder authorization are gone.

### Copy existing backups as files the player can already restore

Once a folder is authorized, enumerate both known private snapshot locations through one migration path. Validate each source with the existing decoder, size guard, and validator. Preserve the original bytes and timestamp, verify the published copy, record the result durably, then retire that source. Use the content fingerprint to resume interrupted work and preserve different backups with the same timestamp. Readable, valid sources remain available in Settings while they await migration. Report invalid candidates as migration failures and keep their source bytes private.

### Share a verified copy of the selected bytes

Resolve the newest available backup or the selected row, identify it to the player, and disclose that it contains personal library and history data before handoff. Copy the chosen bytes into a dedicated private share-cache directory and validate that exact copy with the existing versioned decoder and validator. For a shared-folder file, require a match with the fingerprint from publication so external edits cannot substitute bytes for a backup produced by the credential-excluding export. Legacy sources come from the app's private snapshot directories. A direct SAF document URI could become unavailable during an in-flight transfer if retention, replacement, or permission revocation removes access.

Send the staged file with `ACTION_SEND`, `application/json`, and a scoped `FileProvider` content URI with a temporary read grant. Configure the provider to expose only the dedicated share-cache directory and grant access to the selected file. Clean abandoned cache files after a safe delay so a receiver can open the URI asynchronously. A canceled chooser leaves the stored file available. Use the same handoff for a future fresh export from #172 by passing its prepared file through the same path. On the receiving device, manual import enforces its usual validation, atomic merge, and explicit cross-account confirmation. [Android Sharesheet guide](https://developer.android.com/develop/ui/compose/sharing/send)

## Risks / Trade-offs

- **An upgrade can temporarily pause automatic writes** → Preserve the player's toggle, migration sources, and manual actions. Explain how to authorize a folder on the canonical page.
- **A provider can change document IDs or report that an operation failed after a partial write** → Track pending writes, verify the final URI and content, and clean only pending files whose ownership can be established.
- **A prior install's files can make the directory exceed the configured count** → Retention counts current-install managed files. Earlier files remain recoverable through the file picker and under the player's control.
- **The selected provider or Android may delay background work** → Use the existing WorkManager success trigger and disclose the last actual verified result. Verify behavior with the first supported provider across restart and reboot. [Android WorkManager constraints](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)

## Migration Plan

1. Upgrade with the saved toggle, interval, retention, and private snapshots available in Backups & snapshots. An enabled schedule awaits folder authorization.
2. After authorization, copy and verify the private snapshots and record each completed migration before removing its source. Resume interrupted work when the destination becomes available. Future successful syncs use the active folder and its verification records to determine when a new write is due.
3. Recovery after clearing app data, reinstall, or rollback to a build with only manual import uses the shared JSON files through the existing picker. The player can reauthorize the folder when portable automatic backup is available.
