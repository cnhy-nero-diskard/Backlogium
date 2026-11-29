## ADDED Requirements

### Requirement: Installed state on game detail
Where a desktop agent is paired and has reported, game detail SHALL state whether the game is
installed on that desktop, together with when that was last confirmed, and SHALL state nothing
about installation where no report exists.

#### Scenario: Installed
- **WHEN** the game appears in the most recent installed report
- **THEN** game detail states that it is installed on the paired desktop, and when that was
  confirmed

#### Scenario: Not installed
- **WHEN** the game is absent from the most recent installed report
- **THEN** game detail states that it is not installed on the paired desktop, and when that was
  confirmed

#### Scenario: No agent paired
- **WHEN** no agent is paired
- **THEN** game detail makes no claim about installation, and is presented exactly as it is today

#### Scenario: Paired but never reported
- **WHEN** an agent is paired but no report has been received
- **THEN** game detail makes no claim about installation

### Requirement: Ready-to-play filter in the Library
When the paired desktop has reported, the Library SHALL offer a ready-to-play filter for tracked
games in that report, including Family Shared games. The filter SHALL be available for a
successful empty report and SHALL be absent when no report exists.

#### Scenario: Filtering to installed games
- **WHEN** the player applies the ready-to-play filter
- **THEN** the Library shows only games in the most recent installed report

#### Scenario: Filter reflects dated state
- **WHEN** the filter is applied while the desktop is unreachable
- **THEN** it filters on the last reported state and the Library indicates when that was reported

#### Scenario: Filter unavailable without a report
- **WHEN** no agent is paired, or none has reported
- **THEN** the filter is not offered

#### Scenario: The latest report is empty
- **WHEN** a successful report contains no installed games and the filter is applied
- **THEN** the Library shows a no-matches state with an action that clears the filter

#### Scenario: Combined with other active filters
- **WHEN** the ready-to-play filter is active with text search or another Library filter
- **THEN** the Library shows only tracked games that match all active filters

#### Scenario: Existing sorting and grouping unaffected
- **WHEN** the ready-to-play filter is applied
- **THEN** the Library's existing sort, grouping, and density behaviour are unchanged

## MODIFIED Requirements

### Requirement: Library filter state has complete recovery
Library SHALL model the text query, selected genres, coverage-only state, Family Shared-only
state, and ready-to-play state as one visible active-filter set. Each active filter SHALL be
removable individually, and a clear-all action SHALL restore the unfiltered library.

#### Scenario: Family Shared filter has no matches
- **WHEN** Family Shared-only is active and no visible game matches
- **THEN** the empty result explicitly names the Family Shared filter and offers an action that clears it

#### Scenario: Combined filters have no matches
- **WHEN** two or more active filters produce no visible games
- **THEN** the empty result states that the active filters have no matches and offers both individual removal and clear-all recovery

#### Scenario: Clear all filters
- **WHEN** the player activates clear all
- **THEN** the text query, genres, coverage-only state, Family Shared-only state, and ready-to-play
  state are all reset while density and sort preferences remain unchanged
