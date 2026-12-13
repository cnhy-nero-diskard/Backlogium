# Tasks

## 1. Clarify the Library controls

- [x] 1.1 Replace the direction chevrons with arrows and give active filter chips a trailing remove icon. Verify with a UI test that each chip is announced as removing its filter.
- [x] 1.2 Split the combined dialog into a Focus confirmation and a Completion times dialog, with separate menu items and the grid clock opening Completion times. Verify with a UI test that each path shows only its own controls.
- [x] 1.3 Apply the HLTB / HowLongToBeat rule to Library strings.
- [x] 1.4 Add the symbol legend to Library tools and the "Not covered" explanation to Filters. Verify with a UI test.
- [x] 1.5 Update instrumented tests that use the combined menu item or dialog, and verify `./gradlew :gamification:test :app:testDebugUnitTest lintDebug` passes.

## 2. Goldens

- [x] 2.1 Re-record the affected Library baselines, leaving `PlayerProfileScreenshot*` untouched, and verify with `:app:verifyRoborazziDebug`.

## Workflow follow-up

- Open a PR, then sync and archive this change before merging.
