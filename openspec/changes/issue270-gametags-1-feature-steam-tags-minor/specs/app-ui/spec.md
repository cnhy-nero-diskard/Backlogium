# Spec Delta

## MODIFIED Requirements

### Requirement: Library filter state has complete recovery
Library SHALL model the text query, selected genres, included and excluded tags with their match
choice, coverage-only state, Family Shared-only state, and ready-to-play state as one visible
active-filter set. Each active filter SHALL be removable individually, and a single clear-all
action, presented with the active filters, SHALL restore the unfiltered library.

#### Scenario: Family Shared filter has no matches
- **WHEN** Family Shared-only is active and no visible game matches
- **THEN** the empty result explicitly names the Family Shared filter and offers an action that clears it

#### Scenario: Tag filters have no matches
- **WHEN** only tag filters are active and no visible game matches
- **THEN** the empty result explicitly names the tag filters and offers an action that clears them

#### Scenario: Combined filters have no matches
- **WHEN** two or more active filters produce no visible games
- **THEN** the empty result states that the active filters have no matches and offers individual removal, while the active-filter row above it keeps the clear-all action in view
- **AND** every individual removal remains reachable on screen without horizontal scrolling

#### Scenario: Clear all filters
- **WHEN** the player activates clear all
- **THEN** the text query, genres, included and excluded tags, tag match choice, coverage-only state,
  Family Shared-only state, and ready-to-play state are all reset while density and sort preferences
  remain unchanged

## ADDED Requirements

### Requirement: Library filters by game tags
While game tags are on, Library filters SHALL let the player include or exclude individual tags and choose whether games need any or all of the included tags, starting with any. Tag filters SHALL combine with every other Library filter.

#### Scenario: Any included tag
- **WHEN** the player includes Turn-Based and Story Rich and keeps the any choice
- **THEN** games with at least one of the two tags are shown

#### Scenario: All included tags
- **WHEN** the player includes Turn-Based and Story Rich and chooses all
- **THEN** only games with both tags are shown, and the active filters say that all tags are required and let the player remove that condition

#### Scenario: Excluded tag
- **WHEN** the player includes Turn-Based and excludes Horror
- **THEN** Turn-Based games are shown except those tagged Horror, and the excluded tag's active filter reads as an exclusion

#### Scenario: Combined with a genre
- **WHEN** a genre and an included tag are both active
- **THEN** only games that satisfy both are shown

#### Scenario: Unknown tags
- **WHEN** a tag filter is active and some games have unknown tags
- **THEN** those games do not match an included tag and are not removed by an excluded tag, and the tag filters say how many games have no tag information

#### Scenario: Library visit
- **WHEN** the player leaves Library and returns
- **THEN** tag filters are kept or cleared together with the other Library filters under Library visit context retention

#### Scenario: Wishlist
- **WHEN** a tag filter is active on Your games and the player views the Wishlist tab
- **THEN** tag filters are not offered there, stay set for Your games, and no wishlist title is counted as matching them

### Requirement: Tag picker scales to a large catalog
The tag picker SHALL list the tags found in the visible library with the number of games that have each, most common first. It SHALL offer text search that keeps choices outside the current results. Each tag SHALL show whether it is included, excluded or unused without relying on color alone, and accessibility services SHALL announce that state.

#### Scenario: Search tags
- **WHEN** the player types into the tag picker's search field
- **THEN** matching tags are shown, and tags already included or excluded stay chosen even when they are outside the results

#### Scenario: One state per tag
- **WHEN** the player excludes a tag that is currently included
- **THEN** the tag becomes excluded and is no longer included

### Requirement: Library explains when tag filters are unavailable
Library filters SHALL replace the tag choices with one short explanation while game tags are off or no tags have been saved yet. The explanation SHALL NOT turn game tags on by itself.

#### Scenario: Game tags are off
- **WHEN** the player opens Library filters while game tags are off
- **THEN** one line says that games can also be filtered by tags and opens the Game tags page

#### Scenario: First lookup is not finished
- **WHEN** game tags are on and no tags have been saved yet
- **THEN** the tag filters say that tags are being looked up, or that the lookup has not worked and the Game tags page says why

### Requirement: Game detail tag summary
While game tags are on, game detail SHALL show the game's tags, strongest first, as a compact group that is separate from genres and says whether Steam's players or an AI judged them. An action SHALL show the tags that do not fit the compact form. Tags SHALL be informational only. The group SHALL be omitted when the game has no tags or its tags are unknown.

#### Scenario: More tags than fit
- **WHEN** a game has more tags than the compact form shows
- **THEN** the strongest tags appear first, and an action states how many more there are and shows or hides them in place

#### Scenario: Unknown or no tags
- **WHEN** a game's tags are unknown or it has none
- **THEN** no tag group, error or empty placeholder is shown

#### Scenario: Where Steam's tags come from
- **WHEN** the player opens About these numbers on a game that shows Steam's tags
- **THEN** it says that Steam players choose the tags, that only the strongest are shown, and when they were last checked

#### Scenario: Where Jev's tags come from
- **WHEN** the player opens About these numbers on a game that shows Jev's tags
- **THEN** it says that Jev, an AI model, judged them from the game's name and Store description, that they can be wrong, and when it was asked

#### Scenario: Screen reader
- **WHEN** a screen reader reaches the group
- **THEN** it reads the group's name and each tag as text, and announces whether the full list is shown

### Requirement: Analytics compares tags owned with tags played
While game tags are on, Analytics SHALL offer one section, collapsed at first, that compares each tag's share of the player's owned games with its share of their playtime in the selected period. Expanding it SHALL name the tag source, show the largest supported differences and give access to every supported tag. Shares and differences SHALL be available as text.

#### Scenario: Collapsed
- **WHEN** the comparison is supported and the section is collapsed
- **THEN** one line states the leading difference with both shares

#### Scenario: Expanded
- **WHEN** the player expands the section
- **THEN** up to five leading differences are listed, and an action opens a searchable list of every supported tag

#### Scenario: One tag in detail
- **WHEN** the player opens a tag in the comparison
- **THEN** it shows the games that contributed most with their minutes, the games and minutes behind each share, and the change since the previous period when that is supported

#### Scenario: Shares overlap
- **WHEN** the section is expanded
- **THEN** it says that a game counts toward every tag it has, so the shares do not add up to 100%

#### Scenario: Not enough information
- **WHEN** the comparison is withheld
- **THEN** the section says why and how many owned games have tags, and it states no difference
