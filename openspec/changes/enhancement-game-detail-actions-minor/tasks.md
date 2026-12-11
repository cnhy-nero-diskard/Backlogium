# Tasks

Commands used below:
- `UNIT` = `./gradlew :app:testDebugUnitTest --tests 'com.example.backlogium.ui.gamedetail.*'`
- `RECORD` = `./gradlew :app:recordRoborazziDebug --tests 'com.example.backlogium.ui.screenshot.GameDetailScreenshot*' --tests 'com.example.backlogium.ui.screenshot.SyncFeedbackScreenshot*'`
- `BEHAVIOR` = `GameDetailBehaviorTest` on an emulator started with `scripts/test-emulator.sh start`, with `ANDROID_SERIAL` set as AGENTS.md requires

## 1. Banner menu replaces the Steam + Hide row

- [x] 1.1 Add a pure `gameDetailMenuItems(savedCover, isFocus, hidePending)` in `ui/gamedetail/`. It returns View on Steam, Add to collection, the Focus item, Change cover (only with a saved choice), and Hide this game last. Verify with a new unit test covering the saved-cover, Focus and pending-hide combinations (`UNIT`).
- [x] 1.2 Add the banner menu composable. It is a `FilledIconButton` at the banner's top-end on an opaque `surface` container, described as "More actions for <game>", opening a `DropdownMenu` that renders 1.1's items with a divider before Hide. It replaces the corner edit button in `GameArtworkControls`; the placeholder's centred "Choose cover" button stays. Verify both presentations render it through the shared `GameDetailContent`, with no presentation-specific branch.
- [x] 1.3 Wire View on Steam to the existing store URI, Hide this game to `requestHide`, and Change cover to the existing `SteamArtworkChooser`. While a hide preview or cover save is pending, the menu button shows a progress ring labelled with the pending work. Verify a `BEHAVIOR` case: open the menu, choose Hide, see the unchanged confirmation, cancel, and find the game still visible.
- [x] 1.4 Remove the View on Steam + Hide `FlowRow` and its content-description overrides from `GameSummarySection`. Update `GameDetailBehaviorTest`'s assertions that expected those buttons on the card so they reach both actions through the menu. Verify the updated `BEHAVIOR` cases pass.
- [x] 1.5 Re-record the Game Detail and offline-detail goldens (`RECORD`) and review every changed PNG. Add a menu-open capture, `detail/menu/dark/standard.png`, using Roborazzi's screen-level capture so the popup renders. If the popup can't render deterministically, drop that one golden and note it for the PR. Verify `./gradlew :app:verifyRoborazziDebug` passes for those tests.

## 2. Play on Desktop becomes the single emphasized action

- [x] 2.1 Move the installation line, `DesktopLaunchControl` and its status lines out of "Game information" into a block directly after the progress block (after rarity standing), before the shared-game measurement block. Verify the installed golden shows the block right under the progress figures.
- [x] 2.2 Make the launch button a full-width `FilledTonalButton` with a play icon, keeping its enabled, phase and live-region behaviour. Verify the existing launch `BEHAVIOR` cases and `GameDetailScreenshotNarrowTest.installed()` assertions ("Play on Desktop" displayed and enabled) still pass.
- [x] 2.3 Re-record the affected goldens (`RECORD`). Verify `verifyRoborazziDebug` passes and that `detail/installed/dark/narrow.png` shows Play on Desktop fully above the 720dp fold.

## 3. Focus action and marker

- [x] 3.1 Add `isGoal` to `GameSummaryUi` from the observed `Game`. Add `toggleFocus()` to `GameDetailViewModel`, calling `GameRepository.tagGoal` / `untagGoal` with a pending flag and a failure state that keeps the previous value. Verify with a ViewModel unit test using a fake repository: tag, untag, single-flight while pending, and failure keeping the prior state (`UNIT`).
- [x] 3.2 Render the Focus menu item as "Add to Focus" or "Remove from Focus" by state, disabled while pending. Add the "Focus" title-block badge in the Family Sharing badge's pill style, announced as "Focus game", and an inline failure message with Retry under the title block. Verify a `BEHAVIOR` case: tag shows the badge, untag removes it.
- [x] 3.3 Add a Focus fixture to `MainScreenshotFixtures` (an owned Focus game) and record its golden. Verify the badge renders without truncating the title at 320dp and at 1.5× text.

## 4. Add to collection on detail

- [x] 4.1 Host `CollectionPickerViewModel` (keyed by `appId`) and `CollectionPickerDialog` in `GameDetailScreen`, opened from the menu item. Add an `onCreateCollection` callback, wired in `BacklogiumAppRoot` to `collectionRoute(0L)` for the full route and through `CollectionScreen` for the overlay. Verify a `BEHAVIOR` case: the picker lists collections, marks existing membership, and adds without a duplicate.
- [x] 4.2 Verify that closing the picker keeps the detail visit's scroll position, filter and sort, both full-screen and in the overlay, with a `BEHAVIOR` case that scrolls, opens and closes the picker, then asserts the same achievement row is still displayed.

## 5. Find completion time

- [x] 5.1 Derive the game's awaiting-review state in `GameDetailViewModel` from `HltbRepository.matchCenterQueue`. Add `findCompletionTime()` with lookup states (idle, in progress, failed) and a one-shot `openMatchCenter` state consumed by the screen, following Library's `needsAttention` pattern. Verify with ViewModel unit tests for: a confident match (no navigation), a needs-review or unmatched result (opens the Match Center), an already-awaiting-review game (opens without calling `refresh`), a null result (failed), and no duplicate lookup while one is in progress (`UNIT`).
- [x] 5.2 Replace "No completion estimates cached." in the Completion estimates group with "No completion estimate yet" and a "Find completion time" text button, plus the "Looking up completion time…" and "Couldn't look up the completion time" / "Try again" states. Add strings to `strings.xml`. Verify the missing-metadata golden and a `BEHAVIOR` case for the failed state.
- [x] 5.3 Add an `onOpenMatchCenter(appId)` callback, wired in `BacklogiumAppRoot` to `hltbReviewRoute(appId)` and through `CollectionScreen` for the overlay. Verify a `BEHAVIOR` case: an awaiting-review game opens the Match Center scoped to it, and Back returns to the same detail visit, with the overlay still open when started from a collection.
- [x] 5.4 Re-record the affected goldens (`RECORD`) and verify `verifyRoborazziDebug` passes.

## 6. Integration checks

- [x] 6.1 Run `./gradlew :gamification:test :app:testDebugUnitTest` and `./gradlew :app:verifyRoborazziDebug`. Verify both pass, apart from the PlayerProfile goldens that already differ locally on this machine, which CI's Visual baseline check decides.
- [x] 6.2 Run CLAUDE.md's layering and haptics greps (the `ui/` storage-import grep and the `performHapticFeedback|LocalHapticFeedback|VibrationEffect` grep). Verify the haptics grep prints nothing and the layering results match the starting commit.
- [x] 6.3 Run `openspec validate enhancement-game-detail-actions-minor --strict` and verify it passes.
- [x] 6.4 On a device or GPU emulator, check both presentations in dark and light themes at font scale 1.0 and 1.5 with TalkBack on: the menu button announces its game, every menu item is reachable, Hide confirms unchanged, the Focus badge is announced, and Play on Desktop sits above the fold at 320dp. Record which device produced the evidence in the PR.

## Verification evidence for the PR

- The `Medium_Phone_API_37.0` AVD ran Android 17 (API 37) with Goldfish GFXStream
  on Apple M5 at 840 × 2400 px and 420 dpi (320 dp wide). `GameDetailTalkBackTest`
  verified Android accessibility focus with TalkBack 17.0 active in light and
  dark themes at font scales 1.0 and 1.5. All eight combinations covered the
  menu labels and game name, the Focus badge, Hide disclosure and cancellation,
  and the complete Play on Desktop button in the first viewport.
- All 3,077 unit tests passed. The full Roborazzi run reported only the 23
  existing local Player Profile differences. Game Detail, offline detail and
  Collection Roulette passed screenshot verification.
- All 13 Game Detail and seven Collection Roulette device tests passed. The six
  Gap Plan recommendation-card failures also reproduced on the starting commit
  `d7918e00` on the same emulator.
- The layering scan matched all six imports already present at `d7918e00`.
  Two are in `HomeViewModel`, and four are in Cloud Settings. The haptics scan
  was empty.

## Workflow follow-up

- Open the PR with `/make-pr` from `feat/game-detail-critique`, which already carries the layout and typeset commits.
- Archive the change with `/opsx:archive` after review, so the `app-ui` delta syncs into `openspec/specs/app-ui/spec.md`.
