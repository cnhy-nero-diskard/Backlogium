# Proposal

## Why

Automatic snapshots live in app-private storage, so uninstalling Backlogium or clearing its data can erase the only recovery copies. Sharing a saved backup should also be possible directly from Settings, using the file the player selected.

## What Changes

- Let players choose and change a durable backup folder through Android's Storage Access Framework. Show whether the folder is usable and the result of the latest backup attempt in **Settings → Storage & backups → Backups & snapshots**.
- Write automatic backups after successful Steam library syncs using the existing enablement, minimum interval, and retention controls. Require an authorized folder for new writes and verify each backup before making it available or applying retention.
- Copy valid private snapshots into the authorized folder with their original timestamps and retire each private copy after verification. Limit automatic deletion to backups managed by the current installation in the active folder.
- Add **Share backup** for the latest available successful backup and individual entries. Disclose the personal data in the file and share a read-only copy of its existing bytes through the native Android Sharesheet.
- Keep manual export and import available and route stored backups through the existing JSON format, validation, and cross-account restore confirmation.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `backup-restore` covers durable automatic backups, verification and retention, legacy snapshot migration, and sharing saved backups.
- `app-settings` covers destination selection, backup status, and backup list actions on the existing focused page.

## Impact

The change affects the Steam sync completion hook, backup storage and repository, Settings navigation and controls, persisted URI grants, and the Android file-sharing provider. Implementation includes storage, restore, and sharing regression coverage and updated Settings visual baselines.

The existing page shipped in `issue234-uipolish3-enhancement-settings-navigation-minor`. The shared Android handoff introduced here can also serve the fresh-export action tracked in [#172](https://github.com/cnhy-nero-diskard/Backlogium/issues/172).

Source [#237](https://github.com/cnhy-nero-diskard/Backlogium/issues/237).
