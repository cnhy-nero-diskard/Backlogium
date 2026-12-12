# Spec Delta

## MODIFIED Requirements

### Requirement: Library presents discovery before enrichment tools
Library SHALL keep search and active filters in its primary control area. Display density and HowLongToBeat enrichment SHALL remain reachable through a labeled secondary action that does not take a row or the search field's rank. Independent Focus/Your games sorting SHALL remain beside its section heading whenever that section shows two or more games. Pending review and active refresh states SHALL remain visible without opening those controls.

#### Scenario: Routine Library entry
- **WHEN** Library opens with no active batch operation or review queue
- **THEN** search and filter state are the primary controls and enrichment tools are available through a labeled secondary entry point

#### Scenario: HLTB work needs attention
- **WHEN** a refresh is running or one or more matches need review
- **THEN** Library surfaces the progress or review count in the primary flow while preserving search and active-filter access

#### Scenario: Density preserved
- **WHEN** the player opens the secondary Library controls
- **THEN** every existing density option remains available and retains its current persistence behavior

#### Scenario: Section-local sorting preserved
- **WHEN** the player views the Focus and Your games sections
- **THEN** each section showing two or more games exposes its independent sort options beside its heading and retains its current persistence behavior

#### Scenario: Tools do not compete with search
- **WHEN** Library opens
- **THEN** the tools entry point is an icon action in the search row with an accessible label naming Library tools, and it opens the same tools sheet

#### Scenario: Sorting a single game is not offered
- **WHEN** a section shows fewer than two games, including after filtering
- **THEN** that section shows its heading and count without sort or direction controls, and its saved sort preference is unchanged

### Requirement: Library filter state has complete recovery
Library SHALL model the text query, selected genres, coverage-only state, Family Shared-only
state, and ready-to-play state as one visible active-filter set. Each active filter SHALL be
removable individually, and a single clear-all action, presented with the active filters, SHALL
restore the unfiltered library.

#### Scenario: Family Shared filter has no matches
- **WHEN** Family Shared-only is active and no visible game matches
- **THEN** the empty result explicitly names the Family Shared filter and offers an action that clears it

#### Scenario: Combined filters have no matches
- **WHEN** two or more active filters produce no visible games
- **THEN** the empty result states that the active filters have no matches and offers individual removal, while the active-filter row above it keeps the clear-all action in view
- **AND** every individual removal remains reachable on screen without horizontal scrolling

#### Scenario: Clear all filters
- **WHEN** the player activates clear all
- **THEN** the text query, genres, coverage-only state, Family Shared-only state, and ready-to-play
  state are all reset while density and sort preferences remain unchanged
