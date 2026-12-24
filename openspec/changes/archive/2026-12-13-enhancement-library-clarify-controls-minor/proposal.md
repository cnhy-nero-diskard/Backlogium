# Proposal

## Why

The Library critique of 2026-12-12 (`.impeccable/critique/2026-12-12T15-41-21Z__in-java-com-example-backlogium-ui-library-2e87bee3.md`, P2 issue 4, heuristics 2, 6 and 10) found controls and metrics that do not say what they do. The sort-direction chevron reads as expand/collapse. Active filter chips give no sign that they remove anything. A button labelled "Completion times" opens a dialog titled "Add to Focus" that also manages HLTB matches. Library mixes "HLTB" and "HowLongToBeat" without a rule, and no glyph or percentage is explained. This is step 4 of the Library critique plan. No GitHub issue tracks it.

## What Changes

- The sort-direction control shows an up or down arrow instead of a chevron.
- Active filter chips show a trailing remove icon.
- The combined dialog becomes two: a Focus confirmation and a Completion times dialog. The game menu offers each by name, and the grid's clock button opens Completion times.
- Library labels use "HLTB" and sentences and spoken descriptions use "HowLongToBeat".
- Library tools gains a collapsed "What the symbols mean" legend, and the Filters sheet explains "Not covered".

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui`: adds requirements for separate Focus and completion-time actions, self-describing sort and filter controls, explanations of compact symbols, and HowLongToBeat naming.

## Impact

- Code: `ui/library/LibraryScreen.kt`, `ui/library/LibraryGameMenu.kt`, a new `ui/library/LibrarySymbolLegend.kt` and `res/values/strings.xml`.
- Tests: Library unit and UI tests, and the instrumented tests that use the combined menu item or dialog.
- Goldens: the affected Library baselines are re-recorded in this change.
- Builds on `enhancement-library-distill-controls-patch`, which is not yet merged. The deltas here only add requirements, so the two can be synced in either order.
