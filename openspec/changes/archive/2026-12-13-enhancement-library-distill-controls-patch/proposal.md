# Proposal

## Why

The Library critique of 2026-12-12 (`.impeccable/critique/2026-12-12T15-41-21Z__in-java-com-example-backlogium-ui-library-2e87bee3.md`, P2 issue 3) found about a dozen equal-weight targets above the fold. "Library tools" is a full-width button with the same rank as Search, even though its own subtitle calls it less-frequent. "Clear all" appears three times. A section with one game still offers sort and a sort direction. This is step 3 of the Library critique plan. It follows `enhancement-library-wishlist-tab-minor`, archived 2026-12-13, and no GitHub issue tracks it.

## What Changes

- Library tools becomes a labeled icon action at the end of the search row. It opens the same tools sheet, and the sheet's contents are unchanged.
- One clear-all remains: the action in the active-filter row. The duplicate beside Library tools and the one in the no-results row are removed.
- The no-results row keeps its per-filter resets and wraps them onto further lines instead of scrolling them off-screen.
- A section's sort controls appear only when the section shows two or more games.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui`: "Library presents discovery before enrichment tools" changes how tools are entered and when section sort is shown. "Library filter state has complete recovery" defines where the single clear-all lives during a no-match state.

## Impact

- Code: `ui/library/LibraryScreen.kt` (control area, `SectionHeader`, `NoMatchesRow`) and `res/values/strings.xml`.
- Tests: Library unit and UI tests, and the instrumented tests that click "Library tools" or the no-results "Clear all filters".
- Goldens: the Library baselines are re-recorded in this change.
