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

### Requirement: Game detail offers collection and Focus actions
Every tracked-game detail presentation SHALL offer Add to collection and a Focus action from its banner menu. Add to collection SHALL use the same picker as Library, identifying existing membership and preventing duplicates. The Focus action SHALL read Add to Focus or Remove from Focus by the game's current state and apply it through the existing goal tagging. A Focus game SHALL show a visible, accessible Focus marker in its title block.

#### Scenario: Adding to a collection from detail
- **WHEN** the player chooses Add to collection from the banner menu
- **THEN** the picker lists the editable custom collections, identifies those that already contain the game, and does not add a duplicate membership
- **AND** closing or completing the picker returns to the same detail visit without resetting its scroll position, filter, or sort

#### Scenario: Adding a game to Focus
- **WHEN** the player chooses Add to Focus for a game that is not a Focus game
- **THEN** the game becomes a Focus game, the Focus marker appears in the title block, and no separate success message is shown
- **AND** the existing goal-tagging completion-time lookup applies, and its failure does not undo the tag

#### Scenario: Removing a game from Focus
- **WHEN** the player chooses Remove from Focus for a Focus game
- **THEN** the game stops being a Focus game and the Focus marker disappears

#### Scenario: Focus change fails
- **WHEN** applying a Focus change fails
- **THEN** detail keeps showing the previous Focus state and presents feedback that offers a retry

#### Scenario: Offline
- **WHEN** the device has no network connection
- **THEN** Add to collection and the Focus action remain available and apply locally

### Requirement: Missing completion estimates offer a lookup
When Game Detail has no completion estimates for a game, its Time to beat group SHALL offer a labelled Find completion time action. The action SHALL run the existing single-game lookup, show its progress in the group, and show lengths from a confident match in place. When the result needs the player's choice or has no match, it SHALL open the HowLongToBeat Match Center for that game.

#### Scenario: Confident match
- **WHEN** the player chooses Find completion time and the lookup resolves a confident match
- **THEN** the group shows the resolved lengths without leaving detail and no longer offers the lookup

#### Scenario: Result needs the player
- **WHEN** the lookup returns candidates that need review, or finds no match
- **THEN** the Match Center opens for that game
- **AND** returning restores the same detail visit, showing any lengths resolved there or, if none were, the lookup again

#### Scenario: Game already awaiting review
- **WHEN** the game already has a stored lookup result that needs review or has no match
- **THEN** Find completion time opens the Match Center for that game without running a new lookup

#### Scenario: Lookup in progress
- **WHEN** a lookup for the game is running
- **THEN** the group states that it is looking up the completion time and does not start a second lookup

#### Scenario: Lookup cannot complete
- **WHEN** the lookup fails, including because the device is offline
- **THEN** the group states that the completion time could not be looked up, claims no result, and offers to try again

#### Scenario: Game with estimates
- **WHEN** the game has completion estimates
- **THEN** the group shows them and does not offer the lookup
