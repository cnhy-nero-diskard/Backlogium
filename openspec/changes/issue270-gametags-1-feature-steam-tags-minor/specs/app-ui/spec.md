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

### Requirement: Game Detail condenses the summary and actions
Game Detail SHALL put the formatted Steam concurrent player count and a person icon in a legible capsule at the bottom-right of the banner when a count is available. It SHALL offer View on Steam, Hide this game, and its other secondary game actions from one accessibly labelled menu on the banner in every detail presentation, SHALL give no summary action other than Play on Desktop visual emphasis, and SHALL present game information and genre tags with compact spacing.

#### Scenario: Player count and artwork availability
- **WHEN** Steam returns a count, including a valid zero
- **THEN** the capsule displays that count and has an accessible label identifying what it measures, even with missing art
- **AND** an unavailable count has no numeric value and does not appear as a separate player-count row

#### Scenario: Summary actions at enlarged text
- **WHEN** the player opens either detail presentation and uses enlarged text
- **THEN** the banner menu remains visible and tappable, its Steam and hide items are legible, and the existing hide confirmation and safeguards are reachable

#### Scenario: Imported play and rarity standing
- **WHEN** the game has imported playtime or a supported rarity standing
- **THEN** redundant import status is absent below Steam lifetime and the tracked/imported distinction remains accessible from the summary
- **AND** rarity placement uses short wording that retains its upper-bound meaning and population caveat

#### Scenario: Secondary actions in the banner menu
- **WHEN** the player opens the banner menu on a tracked game's detail
- **THEN** it offers View on Steam, Add to collection, the game's Focus action, About these numbers, and Hide this game, with Hide this game last
- **AND** About these numbers opens the explanation of the detail figures
- **AND** it offers changing the cover only when the game has a saved cover choice
- **AND** it offers asking Jev again only while Jev is the chosen tag source and the game has a saved Jev answer
- **AND** the summary card shows no separate View on Steam or Hide this game buttons

#### Scenario: Menu identifies its game
- **WHEN** an accessibility service focuses the banner menu button
- **THEN** it is announced as a button for more actions that names the game

#### Scenario: Same menu in every presentation
- **WHEN** the same game is opened as a full screen from Library and as an overlay from a collection
- **THEN** both presentations show the banner menu in the same place with the same items

#### Scenario: Placeholder banner
- **WHEN** the game's header art is unavailable and the banner shows a placeholder
- **THEN** the banner menu remains available and the placeholder keeps its labelled cover chooser

#### Scenario: Play on Desktop is the single emphasized action
- **WHEN** Play on Desktop is offered
- **THEN** it appears directly after the playtime and achievement progress figures, together with the installation line and request status, and is the only emphasized action on the summary

#### Scenario: No desktop action available
- **WHEN** Play on Desktop is not offered
- **THEN** no other action takes an emphasized place on the summary, and any installation or check status the desktop rules require appears in the same position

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
The tag picker SHALL list the tags found in the visible library with the number of games that have each, most common first. It SHALL offer text search that keeps choices outside the current results. Each tag SHALL show whether it is included, excluded or unused without relying on color alone, and accessibility services SHALL announce that state. Near its title, the picker SHALL say in small text whether the tags come from Steam's players or from an AI.

#### Scenario: Search tags
- **WHEN** the player types into the tag picker's search field
- **THEN** matching tags are shown, and tags already included or excluded stay chosen even when they are outside the results

#### Scenario: Where the tags come from
- **WHEN** the player activates the line that names the source
- **THEN** the filters close and the Game tags page opens, and the chosen tags stay active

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
- **THEN** the tag filters say that tags are being looked up, or that the lookup has not finished and the Game tags page says why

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

### Requirement: Game detail offers to ask Jev again
While Jev is the chosen source, the banner menu SHALL offer to ask Jev again about a game with a saved Jev answer, even when the game shows no tags. The action SHALL open a confirmation for that one game. While a request for the game is waiting, the menu SHALL say so and SHALL NOT start another.

#### Scenario: Game without tags
- **WHEN** Jev has answered for a game without any tag that the app uses
- **THEN** the game shows no tag group, and its menu still offers to ask Jev again

#### Scenario: New answer arrives
- **WHEN** a new answer is saved while the game's detail is open
- **THEN** its tags are updated in place, the page says that Jev has answered again, and About these numbers gives the new date

#### Scenario: Not offered
- **WHEN** game tags are off, Steam is the chosen source, or the game has no saved Jev answer yet
- **THEN** the menu does not offer to ask Jev again

#### Scenario: Lookups have stopped
- **WHEN** the player chooses the action while Jev lookups have stopped until the player acts
- **THEN** nothing is sent, and the app opens the Game tags page, which says why

### Requirement: Analytics compares tags owned with tags played
While game tags are on, Analytics SHALL offer one section, collapsed at first, that compares each tag's share of the player's owned games with its share of their playtime in the selected period. A supported comparison SHALL name the tag source both collapsed and expanded. Expanding it SHALL show the largest supported differences and give access to every supported tag. Shares and differences SHALL be available as text.

#### Scenario: Collapsed
- **WHEN** the comparison is supported and the section is collapsed
- **THEN** one line states the leading difference with both shares, and a smaller one says whether the tags come from Steam's players or from an AI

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
