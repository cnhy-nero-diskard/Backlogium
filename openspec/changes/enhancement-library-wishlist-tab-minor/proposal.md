# Proposal

## Why

The Library draws the wishlist as a collapsible section *above* Focus. When the section is
expanded, Focus is pushed off the first screen, so games the player does not own appear before the
backlog the player chose. This breaks the existing rule that the wishlist is "reachable without
displacing the owned-library lists". The 2026-12-12 Impeccable critique of `ui/library` rated it
its top P1 finding (`.impeccable/critique/2026-12-12T15-41-21Z__in-java-com-example-backlogium-ui-library-2e87bee3.md`).
The player has rejected the current placement and also any placement below the owned games,
because the wishlist needs to stay one tap away.

This is step 2 of the Library critique follow-up. It builds on the Library harden pass, merged in
PR #263, which had no OpenSpec change ID. No GitHub issue tracks it.

## What Changes

- Library gains a two-destination tab row under its title: **Your games** and **Wishlist**.
  Your games opens with Focus first and no longer contains any wishlist section.
- The Wishlist tab shows the same entries, states, sort orders, bundle details, and density
  treatment as today's expanded section, with its own scroll position.
- Steam wishlist membership and prices are refreshed when the player **opens the Wishlist tab**,
  replacing "when the section is opened". Freshness windows and bundle rules are unchanged.
- Library search covers only the tab being viewed. When the other tab has matches, a labelled link
  such as "3 wishlist matches" switches tabs and keeps the query. This replaces the wishlist-only
  result section shown beneath owned results.
- The selected tab is part of the Library visit. It resumes and expires with the query and filters.
  A fresh visit opens on Your games.
- Without configured Steam credentials there is no tab row, and Library is the owned library alone.
- Owned-only controls (genre, coverage, Family Shared and ready-to-play filters, and multi-select)
  apply only to Your games.
- **Removed:** the collapsible wishlist section and its expand/collapse control.

Unchanged: wishlist retrieval and storage, price history, the background price sampler, bundle
discovery, and the exclusion of wishlist games from every library statistic.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui`: "Wishlist section" becomes a Wishlist tab that does not share a scroll with owned
  games. "Wishlist matches in Library search" becomes a cross-tab match link. "Library visit context
  retention" adds the selected tab.
- `wishlist`: ordering retention now refers to switching tabs instead of collapsing and reopening
  the section. Refresh-on-viewing is triggered by opening the Wishlist tab.

## Impact

- Code: `ui/library/LibraryScreen.kt` (tab row and splitting the list), `WishlistSection.kt` (becomes
  the tab body, without its collapsible header), `WishlistViewModel.kt` (refresh triggered by tab
  selection instead of `setExpanded`), `LibraryVisitState.kt` (selected tab),
  `LibraryWishlistSearch.kt` (counts for the cross-tab link), and `res/values/strings.xml`.
- Tests: `LibraryWishlistReachabilityTest`, `LibraryWishlistSearchTest`, and `WishlistSortUiTest`
  are rewritten for the tabs.
- Goldens: the wishlist fixtures under `app/src/test/snapshots/alternatives/library/wishlist-*`
  and the default Library baselines move, so they are re-recorded in the same change.
- No data, network, schema, or cloud changes.
