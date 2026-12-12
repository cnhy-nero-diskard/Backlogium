# Tasks

## 1. Distill the Library controls

- [ ] 1.1 Replace the full-width Library tools button with a labeled icon action at the end of the search row that opens the same sheet, and delete the second control row together with its duplicate "Clear all filters". Verify with a UI test: the icon, found by its "Library tools" label, opens the tools sheet, and only one clear-all exists while filters are active.
- [ ] 1.2 Remove the no-results clear-all and wrap the per-filter resets instead of scrolling them horizontally. Verify with a UI test that, with four filters active on a narrow width, every reset is displayed and the active-filter Clear all is present.
- [ ] 1.3 Show `SectionHeader` sort controls only when the section has two or more visible games. Verify with a UI test: a one-game Focus section has no "Change sort order" control, and a two-game section does.
- [ ] 1.4 Update instrumented tests that use the removed controls, run them on the GPU test emulator, and verify `./gradlew :gamification:test :app:testDebugUnitTest lintDebug` passes.

## 2. Goldens

- [ ] 2.1 Re-record the Library baselines with `:app:recordRoborazziDebug`, leaving `PlayerProfileScreenshot*` untouched, and verify the rest with `:app:verifyRoborazziDebug`. Check `combined-filter-no-results` by eye for unclipped resets.

## Workflow follow-up

- Open a PR, then sync and archive this change before merging.
