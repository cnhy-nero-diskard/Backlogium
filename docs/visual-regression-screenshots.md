# Visual regression screenshots

The screenshot suite is host-side Compose testing through Robolectric and Roborazzi. It uses the
debug-only `ScreenshotTestActivity`, deterministic test painters, fixed fixture values, and no
Steam credentials, network, device, Hilt graph, Room database, or WorkManager runtime.

## Prerequisites

- JDK 17 and the Android SDK used by the project, including API 35.
- A configured `local.properties` for local Gradle work.
- Dependencies resolved once before using `--offline`; a fresh checkout should omit `--offline`
  on its first Gradle invocation.
- Baselines present under `app/src/test/snapshots/`.
- Host-side Robolectric tests are pinned to API 35 by `app/src/test/resources/robolectric.properties`,
  matching the supported SDK range of the pinned Robolectric release.

Roborazzi is pinned in `gradle/libs.versions.toml`. Captures use `en-US`, UTC, `mdpi`, font scale
1.0, a paused Compose clock, a fixed test clock, native Robolectric graphics, and these viewports:

| Name | Qualifiers | Size |
| --- | --- | --- |
| narrow | `en-rUS-w320dp-h720dp-mdpi` | 320 x 720 dp |
| standard | `en-rUS-w412dp-h915dp-mdpi` | 412 x 915 dp |

## Record baselines locally

Recording is an explicit developer action. Run it only after reviewing the UI change that should
alter the goldens:

```powershell
.\gradlew.bat :app:compileDebugUnitTestKotlin --no-daemon
.\gradlew.bat :app:recordRoborazziDebug `
  --tests com.example.backlogium.ui.screenshot.RoborazziSpikeTest `
  --tests com.example.backlogium.ui.screenshot.DeadlineArchiveScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.CollectionRouletteScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.MainScreenScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.MainScreenScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SettingsPagesNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SettingsPagesStandardTest `
  --tests com.example.backlogium.ui.screenshot.SettingsStatusScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.GameDetailScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.GameDetailScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SetupRecoveryScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SetupRecoveryScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SyncFeedbackScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SyncFeedbackScreenshotStandardTest `
  --tests com.example.backlogium.ui.analytics.CorePlayInsightsUiTest `
  --tests com.example.backlogium.ui.profile.PlayerProfileScreenshotNarrowTest `
  --tests com.example.backlogium.ui.profile.PlayerProfileScreenshotStandardTest `
  --no-daemon
```

Review the changed PNGs, then commit them with the test changes. Baseline paths are keyed by
screen, state, theme, and viewport:

- `main/<screen>/<state>/<theme>/<viewport>.png` contains the 20 core cells.
- `alternatives/<screen>/<state>/dark/standard.png` contains the bounded edge-state cells.
- `alternatives/analytics/{core-large,calendar-large}/dark/narrow.png` covers core facts and exact-date calendar navigation at 1.5× text size.
- `alternatives/analytics/core-estimate-comparison-large/dark/narrow.png` covers estimated average, family-shared, and comparative playtime labels at 1.5× text size.
- `alternatives/analytics/advanced-{genre,clock,achievements,records}-large/dark/narrow.png` covers advanced values, evidence scopes and expandable records at 1.5× text size; `advanced-clock-values/dark/narrow.png` shows the full matrix at default text size.
- `alternatives/analytics/advanced-genre-drift-large/dark/narrow.png` covers the signed genre share chart at 1.5× text size.
- `settings-pages/<destination>/<theme>/<viewport>.png` covers the 15 Settings destinations at both widths.
- `settings-states/<state>/<theme>/standard.png` covers healthy, unconfigured, failed sync, active sync and update-available overviews. The release-eligible update fixture runs locally.
- `spike/dark-standard/theme-card.png` is the toolchain compatibility spike.
- `collections/archive-preview/dark/narrow.png` covers the deadline result, hidden member evidence and permanent archive confirmation.
- `collections/roulette-{overview,result}/dark/narrow.png` covers the random-choice entry and the queue result with actual sampled-pool disclosure.
- `detail/<state>/<theme>/<viewport>.png` covers owned, shared-overlay, missing-data, completed-game, and achievement states.
- `setup/<state>/<theme>/<viewport>.png` covers waiting, backoff, failure/recovery, and the optional history decision (ready, not ready, error). Every state has its own isolated composition, with actionable controls asserted before capture.

- `profile/<state>/<theme>/<viewport>.png` covers the player profile's first viewport, unscrolled, in populated, sparse, never-synced, latest-sync-failed, and identity-hidden states. Below the hero, the lifetime record shows Steam's figures labelled as Steam's and the days Backlogium has tracked since it began; `sparse` has no Steam level, no tracked history, and no unlocks, so the record explains itself instead of showing zeros. At default type each capture must hold the whole hero and freshness line. `large-font` shows the 2× layout with the single "About stats" action.
- `profile/highlights/<theme>/<viewport>.png` scrolls to the rarest and recent unlocks to show their artwork, rarity glows, and missing-art fallback.
- `profile/shell-header/<theme>/<viewport>.png` pins the shell profile header, the profile's entry point on every tab, with a long persona name, in-game presence, and the trailing chevron that marks it as a button.
- `sync-feedback/<state>/<theme>/<viewport>.png` covers measured Setup phases, independent Settings operations and partial outcomes, constraint wait, history errors, and the shell offline status above Library/detail.

Generated actual, compare/diff, JSON, and HTML report files live below `app/build/` and are
ignored. They must not be committed as baselines.

## Verify baselines locally

Verification never records or rewrites tracked PNGs. Run it with the same screenshot test
classes used by CI:

```powershell
.\gradlew.bat :app:compileDebugUnitTestKotlin --offline --no-daemon
.\gradlew.bat :app:verifyRoborazziDebug `
  --tests com.example.backlogium.ui.screenshot.RoborazziSpikeTest `
  --tests com.example.backlogium.ui.screenshot.DeadlineArchiveScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.CollectionRouletteScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.MainScreenScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.MainScreenScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SettingsPagesNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SettingsPagesStandardTest `
  --tests com.example.backlogium.ui.screenshot.SettingsStatusScreenshotTest `
  --tests com.example.backlogium.ui.screenshot.GameDetailScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.GameDetailScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SetupRecoveryScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SetupRecoveryScreenshotStandardTest `
  --tests com.example.backlogium.ui.screenshot.SyncFeedbackScreenshotNarrowTest `
  --tests com.example.backlogium.ui.screenshot.SyncFeedbackScreenshotStandardTest `
  --tests com.example.backlogium.ui.analytics.CorePlayInsightsUiTest `
  --tests com.example.backlogium.ui.profile.PlayerProfileScreenshotNarrowTest `
  --tests com.example.backlogium.ui.profile.PlayerProfileScreenshotStandardTest `
  --offline --no-daemon
```

For a clean repeat, remove only the generated Roborazzi directories under `app/build/`, run the
command twice, and confirm `git status` shows no baseline rewrites. A mismatch leaves expected
baselines in `app/src/test/snapshots/` and actual/compare images plus reports under
`app/build/outputs/roborazzi/compare/`, `app/build/test-results/roborazzi/`, and
`app/build/reports/roborazzi/`.

CI runs compilation and verification only. It never runs a record task. On failure, the named
`roborazzi-visual-regression-*` artifact contains the tracked expected snapshots and generated
comparison outputs for review.

## The baseline currency check

`verifyRoborazziDebug` fails when a rendered screen stops matching its golden. That check cannot
tell you the change was *supposed* to alter the pixels, and it costs a full Gradle round-trip to
discover. A separate `Visual baseline check` workflow therefore asks the cheaper question first: does
the pull request edit a screen the goldens render while re-recording nothing?

```
python scripts/check_visual_baseline.py check --changed-file <(git diff --name-only BASE...HEAD)
```

It fails only when a fixture-rendered source changed and no file under
`app/src/test/snapshots/` changed with it. Two things keep it from firing on most pull requests:

- It is scoped to the composables `MainScreenshotFixtureHost` actually renders — the five screen
  packages, `ui/gamedetail`, the shared `ui/components`, `ui/theme`, `res/values/strings.xml`, and the two fixture
  files themselves. Adding a fixture-rendered screen means adding one entry to
  `FIXTURE_RENDERED_SOURCES` in `scripts/check_visual_baseline.py` and nothing else.
- Where a covered directory changes without moving a pixel, label the pull request
  `no-golden-change`. That downgrades the failure to a warning rather than editing the scope, so the
  list stays a statement about the fixtures instead of a judgement about each change. Removing the
  label re-runs the check.

A copy-only edit to `strings.xml` counts as visual, because it moves rendered pixels. A pull request
that regenerates the whole suite satisfies the gate on any recorded baseline, because
`recordRoborazziDebug` always re-records every matching test.
