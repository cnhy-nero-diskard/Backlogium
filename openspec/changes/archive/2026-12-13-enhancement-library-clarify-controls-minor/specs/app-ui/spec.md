# Spec Delta

## ADDED Requirements

### Requirement: Library keeps Focus and completion times as separate actions
Each tracked game in Library SHALL offer its Focus action and its completion times as separately named actions, and each SHALL open a surface whose title matches the action. The Focus surface SHALL confirm only the change to Focus. The completion-times surface SHALL show the game's HowLongToBeat state and offer refresh and, where applicable, choosing or changing the match.

#### Scenario: Focus action
- **WHEN** the player chooses Add to Focus or Remove from Focus from a game's menu
- **THEN** a confirmation titled with that action is shown without HowLongToBeat controls

#### Scenario: Completion times from the menu
- **WHEN** the player chooses Completion times from a game's menu at any density
- **THEN** a surface titled Completion times is shown for that game, and it does not change Focus

#### Scenario: Grid shortcut
- **WHEN** the player activates the completion-times button on a grid tile
- **THEN** the same Completion times surface is shown

### Requirement: Library sort and filter controls state what they do
The sort-direction control SHALL use a directional arrow, not an expand or collapse chevron, and SHALL describe the current direction to accessibility services. Every removable active-filter chip SHALL show a remove icon.

#### Scenario: Sort direction
- **WHEN** a section offers sorting
- **THEN** the direction control shows an up arrow for ascending and a down arrow for descending, and its accessible description names the current direction and the one it will change to

#### Scenario: Removing an active filter
- **WHEN** a filter is active
- **THEN** its chip shows a trailing remove icon, is announced as removing that filter, and activating it removes only that filter

### Requirement: Library explains its compact symbols
Library SHALL offer, without onboarding or interruption, an explanation of the symbols and percentages shown on game rows and tiles, and SHALL state what "Not covered" means where that filter is chosen.

#### Scenario: Opening the legend
- **WHEN** the player opens "What the symbols mean" in Library tools
- **THEN** it explains the completion percentage and past-estimate mark, the contributed-XP mark, the achievement count, each HowLongToBeat status symbol and each recency symbol

#### Scenario: Not covered filter
- **WHEN** the player opens Filters
- **THEN** the Not covered choice is accompanied by a plain explanation that the dataset has no time for those games and they have not been looked up

### Requirement: Library names HowLongToBeat consistently
Library buttons, menu items, titles and chips SHALL use "HLTB". Library sentences, errors and accessibility descriptions SHALL use "HowLongToBeat", and the symbol legend SHALL state that HLTB means HowLongToBeat.

#### Scenario: Label and sentence
- **WHEN** Library shows a button that refreshes completion data and a message about a failed lookup
- **THEN** the button says HLTB and the message says HowLongToBeat
