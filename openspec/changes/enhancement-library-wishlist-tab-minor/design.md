# Design

## Context

Today `LibraryScreen` renders one `LazyColumn`. From the top, it contains the controls, an
attention row, the lookup panel, `wishlistSection(...)`, Focus, and Your games. During search,
`wishlistSection` is emitted a second time beneath the owned results. `WishlistViewModel.setExpanded(true)`
is the only refresh trigger. `LibraryVisitState` owns the query, filters, and a single scroll anchor
for the five-minute visit window. The Library harden pass (PR #263) added a selection contextual bar
and Back handling, which this change builds on.

The archived `2026-08-30-add-wishlist-section` design argued freshness, DTO shape, and storage, but
not placement. Its only placement statement is the spec clause "reachable without displacing the
owned-library lists". The section-above-Focus layout broke that clause once the section could be
expanded, and this change satisfies it. Its Decision 1, refresh on view, is kept. Only the event
that counts as a view changes.

## Goals / Non-Goals

**Goals:**

- Your games never contains wishlist content, so Focus is the first section.
- The wishlist is reachable in one tap at any scroll position in Your games.
- Going online for wishlist data stays tied to an explicit player action.

**Non-Goals:**

- Swipe navigation between tabs.
- Any change to the wishlist row, grid tile, price states, bundles, or sort semantics.
- A wishlist count badge on the tab.
- Moving the wishlist out of Library, for example to a sixth destination or to Home.

## Decisions

### 1. A Material 3 primary tab row, not a segmented button, pushed screen, or destination

The tab row sits at the top of Library's content, above the search field. It is the M3 pattern for
peer views of one destination, and it reads as a place. A segmented button reads as a filter over
one list, which the wishlist is not, and on narrow phones it would sit beside the search field and
truncate it further. A top-bar icon that opens a pushed screen hides the wishlist and gives Back two
meanings. A sixth bottom-navigation destination exceeds Material's five-item ceiling. The row is
pinned outside the lazy list, so it stays reachable while Your games scrolls.

### 2. Two lazy lists without a pager

Each tab owns its own `LazyListState` and lazy grid states. The tab body switches on the selected
tab and is not a `HorizontalPager`. Library already has horizontally scrolling chip rows, and the
wishlist expands bundle panels in place, so a swipe gesture would compete with both. Tab selection
uses a short crossfade.

### 3. Shared query, tab-scoped controls

One text query is shared by both tabs, which makes the cross-tab link a plain tab switch. The search
field stays above the tab body on both tabs. Tools, the genre filter button, active-filter chips, the
ready-to-play line, the HLTB attention row, and the lookup panel appear only on Your games. Their
state stays in `LibraryVisitState`, so it is untouched by a switch. The wishlist sort menu stays in
the wishlist body's header, as it is today.

### 4. Selection mode owns the top of the screen

Multi-select exists only on Your games. When selection is active, the contextual bar replaces the
tab row, so a tab switch can never strand a selection. Back exits selection first, as the harden pass
defined. After that, Back from the Wishlist tab leaves Library like any top-level Back and does not
return to Your games. This keeps the tab row from becoming a back stack.

### 5. Refresh follows tab selection

`setExpanded` and the `expanded` flag are removed. An `onWishlistShown()` entry point is called when
the Wishlist tab becomes visible. That happens on a tap, on a cross-tab link, or on a visit restored
onto the tab. It calls the existing `refresh()`, whose freshness gate and per-storefront dedupe
already absorb repeated calls. Nothing calls it while Your games is visible, so the cross-tab count
reads only cached entries. The bundle panel's expanded app ID is kept.

### 6. Visit state gains a tab and a second anchor

`LibraryVisitState` adds `selectedTab` and a per-tab `LibraryScrollAnchor`, and both reset with the
rest of a fresh visit. Recording and restoring the anchor stay in `LibraryScrollContext`, keyed by
tab. Like the query, the tab is not persisted beyond the visit.

### 7. Cross-tab counts come from the existing search model

`LibraryWishlistSearch` already computes wishlist-only matches and suppresses overlaps. It now also
returns the owned match count for the Wishlist side, so each tab renders one link row at the top of
its results when the other tab has matches. Owned-only filters exclude wishlist titles from the count,
as they excluded them from results before.

## Risks / Trade-offs

- [The wishlist is less discoverable than a visible section for a player who never noticed the tab]
  → The tab row is always visible whenever credentials are configured, and search surfaces the
  wishlist through the cross-tab link.
- [The tab row costs about 48dp of vertical space on Your games] → The wishlist header and row it
  replaces cost more when collapsed and far more when expanded.
- [Golden churn across the Library fixtures] → Re-record in the same change, per CLAUDE.md, and
  check the wishlist fixtures against the dark and light standard and narrow captures.
- [Tests that assert wishlist reachability or interleaved search results encode the old layout] →
  Rewrite them against the delta specs, and do not keep them passing with shims.

## Migration Plan

This is UI-only. No data migration is needed, and rollback is a revert.
