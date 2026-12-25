# Spec Delta

## MODIFIED Requirements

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
- **AND** it offers checking the game's tags only while Jev is the chosen tag source
- **AND** it offers asking Jev again only while Jev is the chosen tag source, the game has a saved Jev answer and the player has not checked its tags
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

### Requirement: Game detail tag summary
While game tags are on, game detail SHALL show the game's tags, strongest first, as a compact group that is separate from genres and says whether Steam's players or an AI judged them, or that the player has checked them. An action SHALL show the tags that do not fit the compact form. While Jev is the chosen source, another SHALL open the check of the game's tags. Tags SHALL be informational only. The group SHALL be omitted when the game has no tags or its tags are unknown.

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
- **WHEN** the player opens About these numbers on a game that shows Jev's tags and is not checked
- **THEN** it says that Jev, an AI model, judged them from the game's name and Store description, that they can be wrong, and when it was asked

#### Scenario: Checked tags
- **WHEN** a game that the player has checked shows tags
- **THEN** the group says that the player has checked them, and About these numbers says so with the date of the check

#### Scenario: Screen reader
- **WHEN** a screen reader reaches the group
- **THEN** it reads the group's name and each tag as text, and announces whether the full list is shown

### Requirement: Game detail offers to ask Jev again
While Jev is the chosen source, the banner menu SHALL offer to ask Jev again about a game with a saved Jev answer that the player has not checked, even when the game shows no tags. The action SHALL open a confirmation for that one game. While a request for the game is waiting, the menu SHALL say so and SHALL NOT start another.

#### Scenario: Game without tags
- **WHEN** Jev has answered for a game without any tag that the app uses
- **THEN** the game shows no tag group, and its menu still offers to ask Jev again

#### Scenario: New answer arrives
- **WHEN** a new answer is saved while the game's detail is open
- **THEN** its tags are updated in place, the page says that Jev has answered again, and About these numbers gives the new date

#### Scenario: Not offered
- **WHEN** game tags are off, Steam is the chosen source, the game has no saved Jev answer yet, or the player has checked its tags
- **THEN** the menu does not offer to ask Jev again

#### Scenario: Lookups have stopped
- **WHEN** the player chooses the action while Jev lookups have stopped until the player acts
- **THEN** nothing is sent, and the app opens the Game tags page, which says why

## ADDED Requirements

### Requirement: List for checking Jev's tags
While Jev is the chosen source, the app SHALL offer a list for checking its tags in two parts: visible library games that Jev has answered for and the player has not checked, and checked games. It SHALL state the number of games in each part and offer a search by name. Each game that is not checked SHALL show its tags and the tags that Jev left out although it gave them at least 30%, each with its probability.

#### Scenario: What the player is told
- **WHEN** the player opens the list or the check of a game
- **THEN** it says that a checked game keeps its tags whatever Jev answers later, and that Jev is no longer asked about it

#### Scenario: Least certain first
- **WHEN** the player opens the list
- **THEN** it starts with the games that are not checked: first those without any tag, then the others by the probability of their least certain tag, from low to high

#### Scenario: Tags that Jev left out
- **WHEN** Jev gave a game Survival 91%, Top-Down 74%, Shooter 64% and Horror 12%
- **THEN** the list shows Survival and Top-Down as the game's tags and Shooter as left out, each with its probability, and does not mention Horror

#### Scenario: Confirmed in one step
- **WHEN** the player confirms a game in the list
- **THEN** the tags shown for it are saved, the game moves to the checked part, and the app offers to undo this

#### Scenario: Corrected
- **WHEN** the player opens a game in the list, changes its tags and saves
- **THEN** the game moves to the checked part, and the list is still at the same place

#### Scenario: New answers while the list is open
- **WHEN** Jev answers for games in the list while it is open
- **THEN** the games keep their order, and confirming a game saves the tags that were shown for it

#### Scenario: Checked games
- **WHEN** the player opens the checked part
- **THEN** it shows each checked game with the tags the player saved, the most recently checked first, and each can be opened again

#### Scenario: Search
- **WHEN** the player types part of a name
- **THEN** only the matching games in the open part are shown, and the list says so when there are none

#### Scenario: Nothing left to check
- **WHEN** every game that Jev has answered for is checked
- **THEN** the list says so instead of showing an empty page

#### Scenario: Screen reader
- **WHEN** a screen reader reaches a game that is not checked
- **THEN** it reads the game's name, its tags and the left-out tags with their probabilities as text, and offers named actions to confirm and to open the game

### Requirement: Check of one game's tags
The check of a game SHALL list every tag that Jev can judge and let the player choose which ones the game has. It SHALL start with the game's tags, followed by those it does not have although Jev gave them at least 30%, both with Jev's probabilities, and then the others in alphabetical order. The order SHALL NOT change while the check is open. The check SHALL offer to save and to open the game's Steam page and, for a checked game, to go back to Jev's tags.

#### Scenario: Opened from game detail
- **WHEN** the player opens the check from the banner menu or beside the game's tags, and saves
- **THEN** game detail shows the saved tags in place and says that the player has checked them

#### Scenario: Game without visible tags
- **WHEN** a game shows no tag group because it has no tags or its tags are unknown
- **THEN** its banner menu still offers the check

#### Scenario: Game that is already checked
- **WHEN** the player opens the check of a checked game
- **THEN** the saved tags are chosen, and a tag that the player removed although Jev gave it 90% is among those that follow, with its probability

#### Scenario: Game that Jev has no answer for
- **WHEN** the player opens the check of a game without a Jev answer
- **THEN** every tag is listed in alphabetical order without a probability, and none is chosen

#### Scenario: Screen reader and enlarged text
- **WHEN** the check is used with a screen reader or enlarged text
- **THEN** each tag is announced with its probability and whether it is chosen, and saving and closing stay reachable
