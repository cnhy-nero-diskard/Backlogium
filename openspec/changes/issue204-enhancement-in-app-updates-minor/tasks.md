# Tasks

## 1. Release discovery and history

- [x] 1.1 Project the installed-to-target range and its published predecessors from the existing paginated catalog. Extend release-rule and repository tests for one release, mixed Major/Minor/Patch transitions, numeric ordering, duplicate entries, ignored channels, and intermediate releases without install assets.
- [x] 1.2 Load and retain versioned note sections using the existing structured validation, legacy fallback and link rules. Verify loading, missing notes and retry, that failed pagination retains last confirmed information and marks incomplete history, and that saved notes remain readable offline.
- [x] 1.3 Share in-flight discovery across startup, manual checks, and the existing app-update worker. Test overlapping requests, immediate manual and cold-start checks, the shared daily guard, unique scheduling, and development-build exclusion.
- [x] 1.4 Persist last attempt and last successful result independently and reconcile offers against the actual installed package. Test migration from existing update preferences, failed and offline checks, a confirmed no-update result, and a stale offer following an offline package replacement.

## 2. Update preview, Settings, and installation

- [ ] 2.1 Connect cold launch, manual Review, the Settings banner, and cold and warm notification taps to the shared foreground preview. Test deferred updates, one-tap navigation through About & updates, stale intents, rotation, build eligibility, and removal of the banner when the pending offer clears.
- [ ] 2.2 Coordinate app-update announcements by version using the existing notification channel. Test competing startup and daily discovery, permission and channel denial, persistent Later behavior, and eligibility of a subsequent version.
- [ ] 2.3 Render the target and historical versions in the existing sheet with accessible headings and text capsules, scrollable notes, and a fixed progress and action area. Extend the Compose tests to verify labeled classifications, one-release review, long notes at compact width and large text, link actions, and progress with known and unknown totals.
- [ ] 2.4 Keep downloads, verification, and installer callbacks tied to the user-selected release. Test cancellation and retry, digest and signer rejection, Android confirmation outcomes, and a competing refresh that preserves active partial files and any still-eligible newer offer.
- [ ] 2.5 Update the affected Settings control inventory, search and status coverage, and visual baselines in the same change. Verify that focused Settings tests and relevant light, dark, and narrow goldens pass.

## 3. Installed release highlights

- [ ] 3.1 Feed the validated structured notes into release assembly and verify the embedded file matches the upload asset and installed tag before publication. Run the release-note tests and inspect a representative APK and its matching digest.
- [ ] 3.2 Persist the installed-version baseline, rollout detection, and acknowledgment using package and onboarding state. Test a fresh or skipped setup, a pre-feature in-place upgrade, an APK upgrade recorded by Android, an unchanged version, and a downloaded or failed installation.
- [ ] 3.3 Present the installed release's highlights and full readable notes in What's New. Test offline embedded notes, exact-tag retained structured and legacy fallback, and handling of missing or mismatched notes.
- [ ] 3.4 Gate the presentation on a suitable foreground session and give What's New priority over a pending update preview. Test outstanding onboarding, rotation, process death before and after acknowledgment, and sequential dismissal and preview without stacking.

## 4. HowLongToBeat dataset availability

- [ ] 4.1 Reuse dataset release selection for a metadata-only check and keep explicit download and setup on the verified apply path. Test numeric dataset versions independently of app versions, an unapplied baseline, unavailable metadata, and preservation of manually matched entries after apply.
- [ ] 4.2 Add the saved off-by-default preference and one network-constrained daily schedule. Test enabling, disabling, reconciling after restart, and ordinary startup with the preference off.
- [ ] 4.3 Post a dataset notification once per successfully announced version. Test denial, offline and failed checks, no change, restart deduplication, and a manual apply that makes a worker's candidate obsolete.
- [ ] 4.4 Route dataset notification taps to Completion times and expose the check, preference, and explicit Download and apply actions with local status. Verify cold and warm navigation, no asset transfer on tap, and the affected Settings inventory and visual baselines.

## 5. End-to-end verification

- [ ] 5.1 On a signed release test build, exercise daily notification posting and tap-through, cold startup, Later, the Settings banner, download progress, system confirmation, and successful cleanup. Verify the notification-denied path still leaves a reachable offer.
- [ ] 5.2 Install the first supporting signed APK over a pre-feature build through Android, launch offline, and verify that What's New appears once with its packaged notes. Compare a fresh install, a same-version reinstall after acknowledgment, and an eligible newer update queued behind What's New.
- [ ] 5.3 Verify the daily dataset notification opens Completion times and that applied coverage changes only after an explicit verified download. Run the affected Android integration checks on a device targeted according to the repository's emulator and ADB instructions.
