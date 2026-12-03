# Settings control inventory

The source routes below refer to the four-group layout at b9fae2b2. The Kotlin Settings inventory checks uniqueness of each operation, dialog and busy state. Both builds expose the controls below before and after setup, subject to the conditions in the last column. The overview stays navigable while settings load.

| Previous group | Destination | Controls, entry points and guards |
| --- | --- | --- |
| Account & sync | Steam account | Connect or edit through onboarding. Only configured accounts show the Steam ID and masked key. Run the existing setup checklist after connection. |
| Account & sync | Library & games | Configured accounts can choose Auto or a validated country override in the storefront dialog. Cancel preserves the saved value. |
| New | Library & games | Open the connected player's Steam Community profile and see the saved Steam level, synced owned-game count, and Steam playtime after a library sync. |
| Gameplay | Library & games | Enter a shared app ID or store URL, submit, inspect validation or busy/error feedback. Removed games show Track again per game with pending and retry states. Hidden games opens the existing list with individual visibility and bulk non-game review. |
| Gameplay | Gameplay & tracking | Live Monitor requires credentials. Daily quest goal, counting mode and grace days edit the shared draft. |
| Gameplay | Notifications | Watch active-game achievements, choose 30 or 60 seconds and enable unlock alerts independently. Sampling requires Live Monitor. Progress preferences cover owned, shared, streak, quota, completion and recap. Show denied app permission, blocked channels and vibration status. Open Android app or channel settings and read fresh status on return. |
| Account & sync | Synchronization | Sync now and full achievement refresh have independent busy guards. Show last successful sync, measured phase, genre enrichment, partial outcomes and constraint waits. |
| Data & privacy | Synchronization → Cloud connection | Reader disclosure, URL, masked credential, verify/save or verify replacement. Connected readers expose last read, failure, manual read, remove, routine detail disclosure, scheduling policy, last attempt, outcome and next eligibility. |
| Data & privacy | Synchronization → Cloud history | Connected reader required. Refresh range, pick start boundary or custom date, opt into transfer, resolve cutoff, inspect canonical range and balance ceiling, confirm or cancel. Continue incomplete batches, change dates, inspect progress/failures, apply and inspect receipt, undo a completed re-filing. |
| Data & privacy | Synchronization → Steam history | First sync prerequisite, ready import confirmation, pending resume, operation failure, imported summary and reset confirmation. Applied cloud transfer prevents reset until undo. |
| Account & sync | Desktop companion | Discover or enter an address, select a candidate, inspect no results or failure, verify fingerprint, confirm and submit six-digit PIN or dismiss. Paired state shows reachability and an inline installation list with names, icons, sizes, and report freshness. Sort by name or size and use Check installed games to refresh. Busy actions disable repeat submission. |
| Data & privacy | Storage & backups | Show offline asset status and bytes, choose download mode, monitor queue/progress, cancel active work or retry a failure. |
| Data & privacy | Storage & backups → Backups & snapshots | Toggle automatic snapshots, enter positive retention and interval. Restore a retained snapshot or confirm deletion. Manual export launches CreateDocument and import launches OpenDocument even with automatic snapshots off. Busy guard, cancel, cross-account confirmation and result dismissal use the graph session. |
| Data & privacy | Completion times | Dataset date and coverage, check now, check result, contribution disclosure, confirm/cancel, CreateDocument export, cancellation and result. |
| Gameplay | Completion times | Open the general Match Center even with zero pending matches. The per-game Library shortcut retains its app ID. |
| Account, gameplay and data links | Privacy & permissions | Cross-link to the credential editor's account page, system notification controls, reader disclosure and contribution disclosure at their owners. |
| Advanced | Advanced & diagnostics | Open the existing diagnostics route. Expand expert constants, edit each advanced RuleField, inspect inline validation, preview recomputation, save after confirmation or discard the shared draft. |
| Account & sync | About & updates | Installed version, maintainer, and GitHub repository, issues, releases, and license links in both builds. Release builds show check/time/outcome, including failures and no update, and preview with release notes when an update is available, including declined updates. |

## Return paths

Onboarding completion pops to its caller. Setup, hidden games, Match Center and diagnostics are registered shell destinations and system Back returns to their initiating detail. Update preview is a sheet over its caller. Starting manual sync and leaving its page keeps the graph-owned feedback collector alive. Rule editing and recomputation share the Settings graph's state across pages. Selecting Settings again returns to its overview. Leaving Settings for another tab clears its graph and restores the selected tab's saved state.

## Visual comparisons

Commit 7b282295 contains the original overview and four detail groups in light and dark at 320 and 412 dp. The original overview status captures at 412 dp are in `evidence/original-statuses`. Compare them with `app/src/test/snapshots/settings-states` for healthy, unconfigured, failed sync, active sync and update-available fixtures. The update fixture uses release eligibility. The redesigned detail pages are in `app/src/test/snapshots/settings-pages`.

## Acceptance checks

The API 37 hardware-rendered emulator passed 43 instrumented checks. The real app shell covered search and scroll restoration after recreation, rule preview and discard, the Steam history prerequisite link, navigation to notification controls, and cancellation of both Android backup document pickers. Compose accessibility checks covered labels, roles and the 48 dp Back and automatic-snapshot targets. At 360 dp and 150% text, the desktop address and PIN steps remained reachable with the software keyboard open. The desktop peer and Steam data used test fixtures.

For the overview, primary text, secondary text and the section accent measured at least 6.02:1 against the light background and 8.63:1 against the dark background. The screenshot grid covers 15 destinations at 320 and 412 dp in each theme, plus the five overview states. The debug build, release Kotlin compilation, 2,817 host tests, and Roborazzi verification passed.
