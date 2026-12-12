# Design

## Context

See proposal.md for the motivation. These facts about the current code constrain the approach:

- **Two presentations, one body.** Game Detail renders through one shared body,
  `GameDetailContent`. That body appears either as the full-screen route or as the collection
  overlay (`CollectionScreen`, inside a bottom sheet).
- **The full screen already has a header.** The full-screen route sits under the app shell's
  `ProfileHeader`. A player-profile scenario relies on activating that header from a game's detail.
  The overlay has no header.
- **The banner already hosts two controls:**
  - `GameArtworkControls`: a centred "Choose cover" button on a placeholder, and a corner edit
    button when a saved cover choice exists.
  - The player-count capsule, at the bottom-right.
- **Action placement today:**
  - View on Steam and Hide this game are a `FlowRow` of tonal buttons at the end of
    `GameSummarySection`.
  - Play on Desktop (`DesktopLaunchControl`) is a tonal button inside the "Game information" group,
    after the installation line.
- **Library's single-game tools depend on `LibraryViewModel`:**
  - Focus and completion-time management is `GoalDialog`, a private composable in `LibraryScreen`.
    It is bound to `LibraryViewModel` fetch operations, the match picker, and change-match flows.
  - Add to collection is `CollectionPickerViewModel` plus `CollectionPickerDialog` in `ui/library`.
    Both are self-contained.
- **The Match Center lists only stored results.** `HltbReviewScreen(initialAppId)` lists only games
  in `HltbRepository.matchCenterQueue`, meaning games with a stored result that needs review or has
  no match. A scoped visit to a game outside that queue closes immediately.

## Goals / Non-Goals

**Goals:**

- One component builds the banner menu for both presentations, and a pure function decides its
  items, so tests can cover the menu without rendering it.
- Every new action reuses an existing repository operation: Focus tagging, collection membership,
  and the single-game HLTB lookup. No new storage, sync, or network paths.
- Active work stays visible near the control that started it, as "Essential actions have clear
  feedback" requires.

**Non-Goals:**

- No top app bar, Up button, or collapsing title. The user chose the banner menu over a top bar
  because of the shell header and the overlay.
- No change to the Hide confirmation, favorite heart, artwork chooser, launch availability, or
  request-state behaviour.
- No port of Library's `GoalDialog` and no change-match flow on detail. Changing an existing match
  stays in Library and the Match Center.
- No change to the shared-game measurement actions, the genre placeholder, or theme colour roles.

## Decisions

### 1. The banner menu replaces the corner cover-edit button

- **Placement:** a `FilledIconButton` at the banner's top-end corner, styled like the existing
  control. It sits on an opaque `surface` container because the art underneath is arbitrary.
- **Content:** a `DropdownMenu` in this order:
  1. View on Steam
  2. Add to collection
  3. Add to Focus / Remove from Focus
  4. Change cover, only when a saved choice exists
  5. About these numbers
  6. A divider, then Hide this game
- **Labels:** each item's visible label is its accessible name, with an icon to help find it.
  This also fixes the critique's
  WCAG 2.5.3 mismatch, where the old buttons overrode their names. The menu button is described as
  "More actions for <game>".
- **Placeholder banners** keep the centred labelled "Choose cover" button that the "Placeholder
  covers offer a Steam artwork chooser" requirement needs. The menu sits beside it at top-end.
- **Item list:** a pure function `gameDetailMenuItems(savedCover, isFocus, hidePending)` returns
  it. The composable only renders.

Alternatives considered:

- **A top app bar replacing `ProfileHeader` on the full screen.** Rejected. It changes the shell,
  the accent-wash containment requirement, and the profile-return scenario. The overlay would still
  need a separate menu, so the same items would live in two places.
- **A ⋮ in the title row beside the heart.** Rejected. It costs about 48dp of title width, and long
  titles already wrap to 4–5 lines at 320dp with 1.5× text.

### 2. Play on Desktop moves up and becomes the only emphasized button

- **Position:** the installation line, `DesktopLaunchControl` and its status lines move out of
  "Game information" into their own block, placed directly after the progress block (playtime,
  achievements, rarity standing) and before the shared-game measurement block.
- **Button:** it becomes a full-width `FilledTonalButton` with a play icon.
- **Why it now stands out:** the Steam + Hide row is gone, so it is the only contained button on
  the summary. Its emphasis comes from position, width and being the only contained button.
- **Colour:** it stays tonal rather than becoming a filled primary button. Primary is gold in this
  theme, and the theme documents gold as the milestone colour. Spending it on an action would
  pre-empt the planned app-wide colour pass.
- **Other states:** when launch is unavailable, the check status and "Check desktop again" sit in
  the same block, so nothing else takes the emphasized position.

Alternative considered: an extended FAB above the navigation bar. Rejected. A FAB cannot carry the
multi-line request status and its live region. It would also need a different treatment inside the
overlay sheet.

### 3. Focus toggles directly, and a title-block marker confirms it

- **State:** `GameDetailViewModel` adds `isGoal` to `GameSummaryUi` from the `Game` domain model it
  already observes.
- **Actions:** `toggleFocus()` calls `GameRepository.tagGoal` or `GameRepository.untagGoal`, both
  existing operations. Tagging already runs the cache-first HowLongToBeat fetch, and a failed fetch
  never blocks the tag.
- **Pending and failure:** a pending flag disables the menu item while the write runs. A failure
  keeps the previous state and shows an inline message under the title block with Retry, mirroring
  `FavoriteFailure`.
- **Marker:** the committed state is a "Focus" badge in the title block, beside the ownership label
  and using the same pill treatment as the Family Sharing badge. It is announced as "Focus game".
  Under "Essential actions have clear feedback", a self-explanatory committed state needs no
  snackbar.

Alternative considered: extracting Library's `GoalDialog`. Rejected. It is bound to
`LibraryViewModel` fetch operations, the match picker and change-match, so extracting it would
roughly double the change. The dialog exists to show HLTB status while tagging. On detail, the
Completion estimates group already shows that status and updates when the tag's lookup resolves.

### 4. Add to collection reuses the Library picker as-is

- **Hosting:** `GameDetailScreen` hosts `CollectionPickerViewModel` (`hiltViewModel`, keyed by
  `appId` so the overlay and the full route don't share an instance) and `CollectionPickerDialog`,
  exactly as `LibraryScreen` does.
- **Create collection:** the picker's create action raises a new `onCreateCollection` callback.
  `BacklogiumAppRoot` wires it to `collectionRoute(0L)` for the full route, and `CollectionScreen`
  receives the same callback for the overlay.
- **Package:** the picker stays in `ui/library` for now. Moving it to a neutral package is
  deferrable and doesn't change behaviour.

### 5. Find completion time is a small state machine in the ViewModel

- **Match state:** `GameDetailViewModel` derives the game's state from
  `HltbRepository.matchCenterQueue`, which already excludes hidden games. A game in that queue is
  "awaiting review"; otherwise its state is whatever the `Game` model's HLTB fields say.
- **`findCompletionTime()`:**
  - **Awaiting review:** sets a one-shot `openMatchCenter` state.
  - **Otherwise:** sets the lookup state to `IN_PROGRESS` and calls `HltbRepository.refresh(appId,
    name)`, the same call Library's `refreshGame` makes.
    - A null result sets `FAILED`.
    - A `NEEDS_REVIEW` or `UNMATCHED` result sets `openMatchCenter`.
    - A confident match needs nothing more: the `Game` flow updates and the group renders the
      lengths.
- **Navigation:** the screen consumes `openMatchCenter` and calls a new `onOpenMatchCenter(appId)`
  callback.
  - `BacklogiumAppRoot` wires it to `hltbReviewRoute(appId)`. `CollectionScreen` receives the same
    callback, and its `selectedGameAppId` is already `rememberSaveable`, so the overlay returns.
  - This follows Library's `needsAttention` pattern: state rather than a captured callback, so a
    lookup that outlives a recomposition still navigates.
- **Group copy:**
  - Idle shows a search icon with the "Find completion time" button.
  - Running shows "Looking up times…" and disables the button.
  - Failure shows "Couldn’t check times" and offers "Try again".

### 6. The summary card's order after the change

1. Title block (with the Focus marker)
2. Progress (playtime, achievements, rarity standing)
3. Desktop block
4. Shared-game measurement block
5. Genres when known
6. Time to beat

About these numbers opens the screen's measurement explanations from the banner menu when
the player wants context for the figures. The card ends with the estimates or their lookup.

### 7. Pending menu work shows on the menu button

- **Hide:** choosing Hide closes the menu and calls the existing `requestHide`. While the effect
  preview is computing, the Hide item is disabled. The previous "Checking effect…" text has no
  button to live on any more. `VisibilityChangeDialog` then appears unchanged.
- **Cover:** a cover save from Change cover (`ArtworkActionState.pending`) does the same. The menu
  button inherits the progress ring that the old edit button showed while a cover was saving.
- **The ring:** while either is pending, the menu button shows that indeterminate progress ring.
  Its accessible label names the pending work ("Checking effect…" or "Saving cover…"). The menu
  stays openable for the other items.
- **Failures:** they keep their existing inline places. The cover failure stays below the banner,
  and a Hide preview failure keeps its existing handling.

## Risks / Trade-offs

- **[Risk] View on Steam and Hide are one tap less discoverable.**
  → ⋮ on header art is a standard Android pattern. The items keep their visible labels, and the
  menu button's accessible name says what it holds.
- **[Trade-off] The menu scrolls away with the banner.** A player deep in a long achievement list
  scrolls up to reach it.
  → Accepted for now. These actions are occasional. A collapsing top bar can come later without
  changing these requirements.
- **[Risk] Roborazzi's default capture skips popup windows, so a menu-open golden would capture
  nothing.**
  → Capture the menu-open state with the screen-level capture Roborazzi provides for dialogs and
  popups. If that can't render the popup deterministically, assert the menu contents in a
  behaviour test and skip that one golden, saying so in the PR.
- **[Risk] A Focus write and a Hide confirmation could race.**
  → Hide already discloses and clears goal designation on confirm. The pending flags keep each
  action single-flight, and the repository writes are independent rows.
- **[Risk] The lookup goes to the network.**
  → It runs only on an explicit tap, the same deliberate per-game lookup Library offers. Offline,
  it fails fast into the "Try again" state and claims no result.

## Migration Plan

UI only, with no stored-data or contract changes. It ships with the re-recorded Game Detail and
offline-detail goldens in the same change. Rollback is a revert.
