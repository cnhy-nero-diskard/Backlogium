# Tasks

## 1. Shared derivations (behaviour-neutral extraction)

Land this group as its own commit before any profile code. No rendered pixel or computed value may
change.

- [x] 1.1 Move Home's today-quest derivation (`homeDayFields` plus the `observeDay` account/date/zone keying) out of `ui/home` into a domain-level function that `HomeViewModel` calls. Verify `HomeDayFieldsTest` (moved alongside it if needed) and the Home ViewModel tests pass unchanged.
- [x] 1.2 Move Home's level computation (`Gamification.levelState` over `config.coercedToSafeCeilings()`) into a shared helper that `HomeViewModel` calls, and verify the existing Home level/XP tests pass unchanged.
- [x] 1.3 Extract the Analytics path that turns a window into a `DatedActivityLedgerSnapshot` and then into tracked minutes, active days, and quest-met days into a use case. It takes the account, zone, today, and window (or plain `LocalDate` bounds, clipped to the earliest tracked date as `resolveActivityBounds` does). Make `AnalyticsViewModel` delegate to it. Verify `AnalyticsWindowTest`, `AnalyticsQuestOutcomeTest`, `AnalyticsOverviewSnapshotTest`, and `AnalyticsHeadlineTest` pass unchanged.
- [x] 1.4 Confirm the extraction moved no pixel: `:app:verifyRoborazziDebug` with the CI screenshot classes passes with no re-record, and the repository-boundary grep in CLAUDE.md reports nothing beyond the documented `HomeViewModel` breach.

## 2. Identity visibility preference

- [x] 2.1 Add `profileIdentityVisible: Flow<Boolean>` (default `true`) and `setProfileIdentityVisible(Boolean)` to `SettingsRepository`, backed by the DataStore key `profile_identity_visible`, and update test fakes. Verify a unit test covers the default `true` on a fresh store and a written `false` that survives re-reading the store.
- [x] 2.2 Keep the preference out of backup export. Verify the existing backup/restore tests pass and an export assertion shows no `profile_identity_visible` entry.

## 3. Player profile ViewModel

- [x] 3.1 Define the domain-only `PlayerProfileUiState` (loading, not-connected, and ready, with hero, freshness, quest, 30-day activity, highlights, and identity-visible fields) under `ui/profile/`. Verify the repository-boundary grep finds no storage import in `ui/profile/`.
- [x] 3.2 Implement `PlayerProfileViewModel` by combining `ProfileRepository.profile`, the rule config, the shared quest and level helpers from 1.1–1.2, the 30-day use case from 1.3, the identity preference, credentials state, and a calendar input that re-emits at midnight. Verify with unit tests for: a populated ready state, never synced, latest attempt failed (freshness names the last successful sync), the imported-history qualifier when `playtimeBackfilled`, identity hidden → neutral name and avatar, account switch → only the new account's data, credentials removed → not-connected with no prior data, and midnight rollover.
- [x] 3.3 Derive the achievement highlights: rarest unlock by recorded percent with a deterministic tie-break (most recent unlock, then app ID), and the three most recent dated unlocks. Exclude `unsupportedUnlocks` and hidden games. Verify with unit tests for each rule, including a hidden game holding the rarest and the most recent unlock.
- [x] 3.4 Add reconciliation tests that run the profile ViewModel against the Home and Analytics ViewModels over shared fixtures. Level, XP, streaks, and today's quest must equal Home's. Tracked minutes, active days, and quest-met days must equal Analytics' `THIRTY_DAYS` window ending today. Fixtures cover shared-game presence, recovery allocations, a window clipped by the first tracked date, and undated credit (excluded from the 30 days, still in XP).
- [x] 3.5 Add a no-work test: collecting the profile state calls no `syncNow`, `reconcileNow`, recompute, Steam, or cloud entry point, and toggling the preference writes only `profile_identity_visible` (fakes record calls).

## 4. Player profile screen

- [x] 4.1 Build `PlayerProfileScreen`: a pushed top bar with Back and the identity toggle (semantics label "Show my Steam name and avatar"), and a hero with the avatar and themed fallback, the persona name wrapping to at most two lines, the "Backlogium level" and XP bar, the streak (using Home's pending wording while today's quest is unmet), all-time/Inferred qualifiers, and the freshness line. All copy goes in `strings.xml`. Verify with Robolectric Compose semantics tests: every level is labelled as the Backlogium level, there is no SteamID, profile URL, or credential in any state, no live presence is shown, and each figure announces its value, unit, period, and provenance together.
- [x] 4.2 Add the Today's quest, Last 30 days (with stated dates and a clipped start), and Achievement highlights cards, using `ProvenanceDisclosure` inline qualifiers and card-level disclosure only where mechanisms agree. Verify with Compose tests for: the credit-unavailable quest state, empty activity and no-unlock states showing explanatory copy instead of zero-valued results, and the shared-game mix qualifier.
- [x] 4.3 Make highlighted achievements open their game through an `onOpenGame(appId)` callback, and verify with a Compose test that activating a highlight invokes it with the right app ID.
- [x] 4.4 Verify the first viewport: a Robolectric Compose test at a compact phone window and default font scale asserts that the hero and the freshness line are fully inside the root bounds without scrolling. A large-font (1.5×+) test asserts that labels, units, periods, and qualifiers are not truncated.

## 5. Shell entry point and route

- [x] 5.1 Add `ROUTE_PLAYER_PROFILE` to `BacklogiumAppRoot` and a navigation helper that returns to an existing profile (`popBackStack(…, inclusive = false)`) or else navigates with `launchSingleTop`. Wire `onOpenGame` to `game_detail/{appId}`. Verify a unit test of the helper shows the back stack holds at most one profile after profile → game detail → open profile.
- [x] 5.2 Make `ProfileHeader` take an `onOpenProfile` callback: a whole-row `clickable(role = Button)` with an "Open your profile" click label, merged semantics announcing name and presence, and a minimum touch target. Do not render it on `ROUTE_PLAYER_PROFILE`. Verify with `ProfileHeaderPresentationTest` (or a new semantics test) and with the haptics grep in CLAUDE.md producing no output.
- [x] 5.3 Add an instrumented navigation test under `app/src/androidTest/.../ui/profile/`. It covers: header tap from Library opens the profile with no bottom navigation and no shell header; Back restores Library; header tap from game detail opens the profile above it; profile → game detail → header returns to the same profile; an unsaved Settings draft survives opening the profile and returning. Run it on a GPU-verified emulator following AGENTS.md.

## 6. Visual baselines

- [x] 6.1 Add `PlayerProfileScreenshotNarrowTest` and `PlayerProfileScreenshotStandardTest` covering light and dark themes for: populated, sparse (no activity, no unlocks), never synced, latest sync failed, identity hidden, and large font. Record them with `:app:recordRoborazziDebug`, and inspect the PNGs to confirm the first viewport holds the hero and freshness line.
- [x] 6.2 Add both classes to the screenshot class lists in `.github/workflows/ci.yml` and in the record and verify commands of `docs/visual-regression-screenshots.md`. Describe the new baseline set there. Verify that the documented verify command runs as written.
- [x] 6.3 Run `:app:verifyRoborazziDebug` across every existing screenshot class. If the header change moved any tab pixel, re-record those baselines in this change. If not, record in the PR that the header change was semantics-only.

## 7. Integration verification

- [x] 7.1 Verify `./gradlew :gamification:test :app:testDebugUnitTest`, `./gradlew assembleDebug`, and `./gradlew lintDebug` all pass.
- [x] 7.2 Check that Home, Analytics, and Game detail still meet their existing screenshot-framing requirements (Game detail summary framing, the Analytics featured-game and period scope, the Home quest card) without a redesign, and record the outcome per surface in the PR description.
- [ ] 7.3 On a device (run-on-device), open the profile online, then in airplane mode, and confirm every figure renders from local data with the last-sync time. Toggle identity, relaunch, and confirm it stays hidden while the shell header still shows the name. Record the device and Android version in the PR.
- [ ] 7.4 Verify `openspec validate issue170-feature-player-profile-minor --strict` passes and every spec scenario maps to a test from groups 1–6 or a check in 7.2–7.3.

## 8. Review follow-up: polish and the Steam profile link

- [x] 8.1 Declutter the profile: state each period once in its section heading, put each provenance marker on the line of the figure it qualifies, show the last-sync line under the name, and show quest progress as a bar. Keep every figure's value, unit, period, and provenance in its accessibility description. Update the Compose tests and re-record the profile goldens, and confirm the hero and freshness line still fill the first compact viewport.
- [x] 8.2 Add the top-bar Steam profile action: resolve `SteamRoutes.profileUrl` from the credentials at tap time (never through the UI state), open it as an `https` link so the Steam app handles it when installed, and offer no action when not connected. Verify with ViewModel and Compose tests that the action opens the active account's profile URL, is absent when not connected, and that no SteamID or URL appears in any state's text or semantics.
- [x] 8.3 Make the profile entry visible in the shell, label the identity and Steam actions, and give the player's progression priority over source labels. Consolidate the first-sync state and verify the resulting profile at both widths in light and dark themes and at large font scale.
- [x] 8.4 Replace all profile figure disclosures with one "About stats" action. Keep units, periods, and freshness on the profile, and verify that the grouped explanation is reachable at 2× text size. Re-record the profile baselines.

## 9. Lifetime record replaces today's quest and 30 days

The profile describes the player as a whole, so its daily and windowed cards give way to one
lifetime record (design.md, "A lifetime record replaces today's quest and 30 days"). This group
supersedes the quest and 30-day parts of 3.2, 3.4, 4.2, and 8.1.

- [x] 9.1 Remove the today's-quest and 30-day activity fields from `PlayerProfileUiState`, the ViewModel, and the screen, along with their now-unused strings, fixtures, and tests. Keep Home's and Analytics' extracted helpers from 1.1 and 1.3, which those screens still use. Verify that no `profile_todays_quest`, `profile_last_30_days`, or quest card test tag remains under `ui/profile/` or its tests.
- [x] 9.2 Add the lifetime record to the state and ViewModel. The Steam level, owned-game count, and Steam lifetime playtime come from `ProfileRepository.steamLibraryStats`, and no SteamID enters the UI state. The achievements-unlocked count comes from confirmed local unlock evidence and includes hidden games. Active days and quest-met days come from the 1.3 ledger use case, bounded from the first tracked date to today, with that date carried for display. Verify with ViewModel tests for: a populated record, a missing Steam level (omitted, other figures kept), hidden games counted in games owned, playtime and unlocks, no tracked history (no zero-day result), an account switch showing only the new account's figures, and credentials removed.
- [x] 9.3 Replace the quest and 30-day reconciliation tests with ones that compare the profile's Steam figures with Settings' `steamLibraryStats` over shared fixtures, including hidden owned games, and keep the level, XP, and streak checks against Home.
- [x] 9.4 Build the Lifetime card below the hero, with labels that name Steam's figures ("Steam level", "Games owned", "Steam playtime") and state the tracking start date. Each figure announces its value, unit, and period together. Add a lifetime section to "About stats" that says which figures are Steam's and which Backlogium tracked. Update the level test so that a level number must be labelled "Backlogium level" or "Steam level". Verify with Compose tests that no quest or windowed figure appears in any state, that no SteamID, profile URL, or credential appears, and that the no-history state explains itself.
- [x] 9.5 Re-record the profile goldens. Confirm that the hero and freshness line still fill the first compact viewport at default type, and that nothing is truncated at 2× text. Update the profile entry in `docs/visual-regression-screenshots.md` for the lifetime record.
- [x] 9.6 Verify `./gradlew :gamification:test :app:testDebugUnitTest`, `assembleDebug`, `lintDebug`, `:app:verifyRoborazziDebug` with the CI screenshot classes, the repository-boundary and haptics greps in CLAUDE.md, and `openspec validate issue170-feature-player-profile-minor --strict`.

## Workflow follow-up

- Open the PR with `make-pr`, linking #170. Its body should state that it closes #170, and note the screenshot-framing verification from 7.2.
- After merge, archive the change so `player-profile` and the `app-ui` delta sync into `openspec/specs/`.
- Update the #174 index row for #170 once it closes.
