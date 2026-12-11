# Proposal

## Why

Game Detail gives about eight controls equal weight in one card. The action that matters most,
Play on Desktop, sits between the install line and the genre tags. View on Steam and Hide this game
sit under the "Achievement progress" label as an emphasised pair, although a player hides a game
about once in its lifetime.

The layout and typeset passes on `feat/game-detail-critique` now lead the card with progress. That
pushes these actions further down: at 320dp, Play on Desktop is partly below the fold. The
`/impeccable critique` of Game Detail (2026-12-10, 26/40) ranks this as its remaining P1. There is
no GitHub issue; that critique report, under `.impeccable/critique/`, is the source.

Players also cannot act on their backlog from the game itself. Add to collection and Focus live
only in the Library row menu. An empty "Completion estimates" group says "No completion estimates
cached." and offers nothing to do, although the Match Center can already open on a single game.

## What Changes

- **Play on Desktop becomes the only emphasised action.** When it is offered, it appears directly
  after the progress figures with its installation line and request status. Every other action
  stops competing with it.
- **Secondary actions move into a banner menu.** A menu button on the banner art holds View on
  Steam, Add to collection, Add to or Remove from Focus, Change cover (when a saved cover choice
  exists), and Hide this game.
  - The menu replaces the banner's corner cover-edit button, and is the same in the full screen
    and the collection overlay.
  - The emphasised View on Steam + Hide row is removed from the summary card.
  - Placeholder banners keep their labelled "Choose cover" button.
- **Collections and Focus are reachable from detail.**
  - Add to collection opens the same picker as the Library row menu, with existing membership
    shown and duplicates prevented.
  - Focus tags or untags the game through the existing goal tagging, including its cache-first
    HowLongToBeat lookup.
  - A Focus game shows a visible Focus marker in its title block, so the committed state explains
    itself.
- **A missing completion estimate offers a lookup.** The empty "Completion estimates" group offers
  "Find completion time". It runs the existing single-game lookup (cache, then dataset, then
  HowLongToBeat) that Library's Focus dialog runs.
  - A confident match fills the group in place.
  - A result that needs the player's choice, or that found no match, opens the Match Center for
    that game.
  - A game that already has such a result goes straight to the Match Center.
  - The Match Center lists only games with a stored result, so it cannot open on a game that was
    never looked up.
- **Unchanged:**
  - The Hide confirmation and its disclosure of XP, level and goal effects
  - Favorite heart behaviour
  - Player-count capsule
  - Play on Desktop availability and request-state rules
  - Pull-to-refresh
- **Out of scope** (separate follow-ups from the same critique):
  - Shared-game measurement actions: Edit hours played and Stop tracking this game
  - The genre placeholder that the genre-tiles requirement forbids
  - App-wide colour roles

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui`:
  - "Game Detail condenses the summary and actions" replaces the emphasised Steam + Hide row with
    a banner menu and a single emphasised Play on Desktop placement.
  - New requirements cover collection and Focus actions on Game Detail, and a single-game
    completion-time lookup from an empty estimates group.

## Impact

- **Compose:**
  - `ui/gamedetail/GameDetailScreen.kt`: summary card order and action placement
  - `ui/gamedetail/GameArtworkControls.kt`: the corner edit button becomes a menu item
  - A new banner menu composable in `ui/gamedetail/`
  - `ui/gamedetail/DesktopLaunchControl.kt`: the button becomes the emphasised action
- **ViewModel:** `GameDetailViewModel` exposes:
  - the game's Focus state and tag/untag actions through `GameRepository`
  - the game's HowLongToBeat match state, and a single-game lookup through `HltbRepository.refresh`

  Repositories keep exposing domain models only.
- **Reuse:** `ui/library/CollectionPickerViewModel` and `CollectionPickerDialog` are hosted by Game
  Detail as well as Library.
- **Navigation:** `GameDetailScreen` gains callbacks to open the Match Center for a game and to
  create a collection. `BacklogiumAppRoot` (full screen) and `CollectionScreen` (overlay) wire them.
- **Copy:** strings for the menu, Focus marker and lookup action.
- **Tests:**
  - `GameDetailBehaviorTest` assertions on View on Steam and Hide
  - Unit tests for menu contents and Focus state
  - Game Detail and offline-detail Roborazzi goldens re-recorded in the same change, plus a new
    golden with the banner menu open
- **No data, sync, cloud or backup changes.** Focus tagging and collection membership use existing
  storage and repository contracts.
- **Prerequisites:** none. The change builds on the layout and typeset commits already on
  `feat/game-detail-critique`, which changed no requirements.
