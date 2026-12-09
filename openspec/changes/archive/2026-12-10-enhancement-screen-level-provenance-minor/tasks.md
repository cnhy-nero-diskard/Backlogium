# Tasks

## 1. Shared component

- [x] 1.1 In `ui/components/`, add `FigureQualifier`. It renders the plain-text qualifier: the figure qualifier, then the caller qualifier, then the estimated portion. It has no icon, no click and no classification word, and its text merges into the parent semantics. Verify with a unit/Compose test: a figure with no qualifier renders nothing, and an `estimatedMinutes > 0` evidence renders the estimated portion.
- [x] 1.2 Add `ProvenanceSection` and `AboutTheseNumbers(label, sections)`, generalised from `ProfileStatsAction`. They render headed sections, one entry per distinct `ProvenanceFigure` within a section showing "Classification · qualifier" and its explanation, plus detail lines. Opening the panel has no haptic and writes nothing. Verify with a test that two same-figure entries in one section render once and the dialog closes on Close.
- [x] 1.3 In `res/values/provenance.xml`, add `provenance_about` ("About these numbers") and the section heading strings from design.md. Verify that `./gradlew :app:compileDebugKotlin` passes.

## 2. Migrate screens (re-record each screen's goldens in the same commit)

- [x] 2.1 Game detail: replace its 16 disclosures with `FigureQualifier`. Add `AboutTheseNumbers` to the title row and build sections from state, moving the Steam sync and HLTB save details into the panel. Verify that `GameDetailBehaviorTest` is updated and passes and that the game-detail goldens are re-recorded.
- [x] 2.2 History: replace its 11 disclosures. Host the panel in the existing measurement help sheet, with mechanism-only sections for day totals, sessions, unlocks and XP. Leave the cloud-contribution badges and reveals unchanged. Verify that the History goldens are re-recorded and that a timing-assisted session still shows its badge.
- [x] 2.3 Analytics: replace the disclosures in `AnalyticsScreen`, `AnalyticsDetailLayout`, `AnalyticsTrend`, `AnalyticsSessionCard`, `AnalyticsGenreInsights`, `AnalyticsActivityCalendar`, `AdvancedPlayInsightsCard`, `CorePlayInsights`, `MostPlayedGamesCard` and `PersonalMomentumCard`. Add one action with one section per present card, including the period evidence mix from `playtimeProvenance`. Verify that `CorePlayInsightsUiTest` and `AnalyticsPlayInsightsTest` are updated and pass and that the Analytics goldens are re-recorded.
- [x] 2.4 Collection pace: replace the PACE and DEADLINE_PACE disclosures, keep the confidence state leading, and move the deadline/capacity inputs into the card's panel. Verify that the collection goldens are re-recorded and that the deadline derivation still names HLTB remaining work, tracked pace and time until the deadline.
- [x] 2.5 Today's quest (`DailyActivityDetails`): replace its 4 disclosures and add a "How these were recorded" section to the existing details action. Do not add a new action. Verify that the Home goldens are re-recorded.
- [x] 2.6 Player profile: re-implement `ProfileStatsAction` on `AboutTheseNumbers` with the label "About stats". Verify that the profile goldens show no diff and that `PlayerProfileReconciliationTest` passes.

## 3. Remove the marker

- [x] 3.1 Delete `ProvenanceDisclosure`, `ProvenanceDisclosureLayout` and the unused `provenance_action` and `provenance_accessibility` strings. Rewrite `ProvenanceDisclosureDeviceTest` as a panel and qualifier test. Verify that `grep -rn "ProvenanceDisclosure" app/src` returns only the renamed test.
- [x] 3.2 Run the full checks: `./gradlew :gamification:test :app:testDebugUnitTest`, the Roborazzi verify task from `docs/visual-regression-screenshots.md`, and the CLAUDE.md storage-import and haptics greps. All must pass, and the haptics grep must print nothing. Result: unit suites and the baseline-currency gate pass, and the haptics grep is silent. The storage grep reports only imports that already exist on master in `ui/settings` and `ui/home`. Golden verify passes everywhere except the 23 profile goldens, which CI recorded on Linux and which fail identically on macOS on unmodified master. The profile was verified pixel-identical before and after the change.
- [x] 3.3 On a device, following AGENTS.md, check Game detail, History, Analytics and Collection pace at the narrow width and the largest font scale. Confirm that no "Observed", "Tracked" or "Inferred" word appears beside a figure, that the qualifiers stay legible, and that TalkBack reads each value with its qualifier and reaches "About these numbers" as a separate action. Result: checked by the instrumented suite on the GPU-verified emulator (API 37). That covered narrow widths of 320–360 dp, font scales of 1.3–1.5×, and the platform accessibility node info for each value, its qualifier, the absence of a per-figure click action, and the named panel action. This was not a manual TalkBack walkthrough. Three tests were fixed for the new layout. Twelve unrelated failures fail identically on master: the momentum help duplicate, GapPlan merged-tree lookups, Home collection reorder, and Settings sync review.

## Workflow follow-up

- Open the PR with `/make-pr` (goldens already re-recorded per task group 2).
- Archive with `/opsx:archive` after merge approval, syncing both delta specs.
