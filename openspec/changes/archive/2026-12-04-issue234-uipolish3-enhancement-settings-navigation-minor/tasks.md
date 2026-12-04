# Tasks

## 1. Inventory and preserve current behavior

- [x] 1.1 Extend the existing inventory to enumerate every current control, status, permission, dialog, launcher, action target, and guarded branch. Record each old and proposed canonical route for debug and release, configured and unconfigured, and conditional features. Verify that each visible operation has one owner, including newer notification, storefront, matching, and desktop controls.
- [x] 1.2 Record and test the current deep entry and return contracts for onboarding, setup, manual sync, diagnostics, hidden games, Match Center, updates, and rule drafts. Capture the current Settings overview and major pages in light and dark, including narrow and standard layouts.

## 2. Build the Settings graph and reusable layout

- [x] 2.1 Add the Steam account entry and three preference sections, with shared Material 3 row, switch, header, status, and destructive-action components. Verify initial loading, quiet healthy states, unconfigured help, error summaries, active sync, and update availability using existing overview and foundation tests.
- [x] 2.2 Keep graph-level state, launchers and dialogs while adding sticky detail headers and nested pages compatible with the shell insets. Update the navigation contract tests for Back, search origin, restored overview scroll, registered direct entry, and rule draft save/discard.

## 3. Move controls by task and verify parity

- [x] 3.1 Move credentials and setup to Steam account, shared/hidden games and the existing storefront control to Library & games, and monitor/quest/rules to Gameplay & tracking. Update unconfigured guidance and verify masked credentials, unconfigured setup, and existing import, hide, and quest behavior. Verify the storefront has one destination, search opens it, a saved country survives the move, and changing it or switching back to Auto refreshes the wishlist on its next opening.
- [x] 3.2 Move achievement watch, unlock and progress notifications to Notifications. Keep access to permission actions and the Live Monitor prerequisite. Test independent preferences, denied permission, offline toggles and persisted values.
- [x] 3.3 Move Steam sync, reconciliation, cloud connection and bounded history acquisition, import, transfer and re-filing into Synchronization and focused pages. Verify measured operation progress and constraint waits, persisted work, failure/retry, cancellation, consent, preview, apply and undo.
- [x] 3.4 Move existing pairing, connection status, refresh and unpair to Desktop companion. Coordinate with #232 and verify address text and cursor visibility at 360 dp and 150% text with the keyboard open. Exercise the fingerprint and PIN step, draft restoration, and pairing and unpair safeguards.
- [x] 3.5 Move offline Steam assets, backups and snapshots to Storage & backups. Verify durable progress, asset download mode and cancellation, retention and interval updates, manual import/export, restore, account mismatch, and destructive confirmations.
- [x] 3.6 Put dataset, contribution and Match Center in Completion times, permission and data disclosures in Privacy & permissions, diagnostics and expert rules in Advanced & diagnostics, and version and eligible update actions in About & updates. Test canonical links, consent, draft handling, and release-only update visibility.
- [x] 3.7 Capture before and after for the overview and major destinations in both themes, including healthy, unconfigured, error, syncing and update-available states. Update the existing inventory and screen tests for the verified control parity.
- [x] 3.8 Update the Settings navigation steps in `docs/desktop-agent-setup.md`, `docs/ui-screens-descriptor.md`, and `docs/progress-notifications.md` when the new routes ship. Verify each path against the shipped screen labels and identify the applicable build in version-specific instructions such as the screenshot capture guide.

## 4. Add and validate local Settings search

- [x] 4.1 Index local resource-backed labels and synonyms using canonical route and availability metadata. Verify matches across locales, no-results, prerequisites, build gates, and an index free of private account or credential data.
- [x] 4.2 Open the destination and identify its setting without triggering the action. Verify Back returns to the query and result scroll position, including a nested page, recreation, and changed availability.

## 5. Verify Settings through the app shell

- [x] 5.1 Verify long text, narrow width, font scaling, contrast, TalkBack labels and roles, touch targets, insets/keyboard, and Back. Smoke-test navigation, draft dialogs, recovery and backup flows, and notification controls through the real shell.
- [x] 5.2 Re-record affected screenshot baselines and run Roborazzi verification. Run the Settings inventory, navigation, unit, Compose and instrumented regressions using the documented GPU emulator launcher and explicit serial for device runs.

## 6. Refine Settings from hands-on feedback

- [x] 6.1 Compact the progress alert rows and verify each category still opens its own Android sound and vibration controls.
- [x] 6.2 Group full achievement refresh with its scope, on-demand browsing explanation, and operation progress.
- [x] 6.3 Show animated cloud reader progress and results beside the verification action. Keep the masked form available through a failed attempt and verify retry and success.
- [x] 6.4 Present the five existing routine catch-up policies with a labeled stepped slider that saves on selection.
- [x] 6.5 Explain the optional dating of imported Steam playtime and the required tracking-start estimate next to their controls.
- [x] 6.6 Label the Library & games import section Manual Addition and keep it discoverable through Family Sharing search terms.
- [x] 6.7 Show the paired desktop’s reported installation count, details, freshness, and launch support.
- [x] 6.8 Give Match Center, dataset checks, and contribution export consistent buttons in Completion times.
- [x] 6.9 Explain what each privacy shortcut covers and verify its canonical owner and return path.
- [x] 6.10 Clarify the diagnostics link and the review and discard actions shared by the rule editors.
- [x] 6.11 Show the project and maintainer in About & updates and verify all public links and in-app update gating.
- [x] 6.12 Show named installations and icons inline on Paired desktop, distinguish saved reports, and add the refresh icon.
- [x] 6.13 Add name and size sorting to the installation list and verify both orders.
- [x] 6.14 Add the connected player's Steam profile link and saved library stats to Library & games. Verify the account link, first-sync and unconfigured states, and refresh the Library & games baselines.
