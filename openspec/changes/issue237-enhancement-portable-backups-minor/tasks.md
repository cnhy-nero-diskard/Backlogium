# Tasks

## 1. Shared destination and file publication

- [x] 1.1 Add SAF folder selection and persisted read/write access through the backup repository. Verify that a usable folder survives process recreation and that cancellation, revoked access, a missing folder, an unavailable provider, and an unsupported provider yield the expected state.
- [x] 1.2 Stage and validate bounded JSON, write a pending document, verify its bytes, and publish a readable JSON file. Test partial writes, insufficient space, failed rename, a changed URI after rename, and recovery after interruption before and after publication.
- [x] 1.3 Store verified document ownership and backup outcomes per destination. Test that only owned, verified files are pruned after a successful scheduled write, that unrelated files and files from another install or folder survive, and that refusal to delete is reported as incomplete retention.

## 2. Upgrade and automatic backups

- [x] 2.1 Migrate valid snapshots from both private directories after folder authorization. Verify bytes and timestamps for supported legacy backups, preserve originals on failure or lost permission, and test repeat attempts, differing files with the same timestamp, corrupt sources, and interruption before source retirement.
- [x] 2.2 Move the automatic backup hook to the successful library sync path outside the sync barrier, including a resumed committed poll. Test the toggle, exact interval boundary, due checks for the active folder, failure outcomes independent of sync, and account or destination changes while work is in flight.
- [x] 2.3 Wire repository observations for the backup list, migration progress, and last verified time and attempt status. Verify that a failed attempt stays visible across recreation, retains the prior verified date, and leaves the next eligible sync able to retry.

## 3. Restore and share stored backups

- [x] 3.1 Route stored backup restore through the existing bounded import, validation, and merge path. Verify valid, corrupt, oversized, and missing inputs from both shared and private storage, including cancellation and explicit confirmation for a different Steam account.
- [ ] 3.2 Add the shared `FileProvider` handoff using a dedicated cache directory. Test byte equality with the selected file, opening the delayed read URI as a receiving app with temporary read access, exclusion of other files and write access, and cache cleanup that allows in-progress transfers to read.
- [x] 3.3 Test sharing for an older row and the latest available backup. Verify that invalid, altered, or disappeared files produce an error before handoff, cancellation preserves the originals, and sharing uses the existing credential-free backup bytes.

## 4. Settings integration and visuals

- [x] 4.1 Add folder selection and replacement, last verified backup, failure and migration states, and recovery actions to Backups & snapshots. Verify picker cancellation, an enabled schedule with no grant, folder reauthorization, and status updates from background work after returning to the page.
- [x] 4.2 Add latest and per-row share actions with disclosure, preserve per-row restore and confirmed deletion, and keep manual export and import accessible. Verify actions and accessible error states for empty, legacy, and shared lists with automation on, paused, or off.
- [x] 4.3 Register localized public labels and synonyms on the existing Settings route and control inventory. Extend Settings search and navigation tests to verify available results, back navigation, and privacy of folder paths and backup filenames.
- [x] 4.4 Record and verify the affected Settings Roborazzi baselines, including an unconfigured or paused state and an authorized folder with saved backups.

## 5. End-to-end device verification

- [ ] 5.1 On a launcher-verified, explicitly targeted test emulator, authorize a real local SAF folder and verify that a due periodic Steam sync writes a readable backup with the UI closed, after process restart, and after reboot.
- [ ] 5.2 With disposable app data and test backups, separately clear app data and uninstall/reinstall. In each case verify that the shared file is still selectable and restorable through Import backup, then reauthorize the folder and verify that newly scheduled writes preserve the prior install's files.
- [ ] 5.3 Transfer a saved backup between two test devices using Quick Share or another compatible Sharesheet target. Verify the receiver restores supported library and history fields through the existing validation flow and that the source file's contents and location are preserved.
