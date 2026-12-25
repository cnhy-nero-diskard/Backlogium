# Spec Delta

## MODIFIED Requirements

### Requirement: Game tags page offers to ask Jev again
While Jev is the chosen source, the page SHALL offer to ask Jev again about every library game with a saved Jev answer that the player has not checked. The action SHALL open a confirmation with the number of games and the estimated cost. It SHALL be unavailable while a lookup is running or has stopped until the player acts.

#### Scenario: Asking again about all games
- **WHEN** the player confirms asking again about 273 games
- **THEN** the page shows how many new answers have arrived, and earlier tags stay in use until they are replaced

#### Scenario: Nothing to ask again
- **WHEN** another source is chosen, no game has a saved Jev answer yet, or the player has checked every game that has one
- **THEN** the page does not offer the action

## ADDED Requirements

### Requirement: Game tags page leads to checking Jev's tags
While Jev is the chosen source and has answered for at least one library game, the page SHALL lead to the list for checking its tags. It SHALL state how many games the player has checked and how many answered games are left. Checking SHALL need neither a connection nor a TypeSafe key.

#### Scenario: Some games are checked
- **WHEN** Jev has answered for 351 games and the player has checked 39 of them
- **THEN** the page states 39 checked games and 312 games left, and leads to the list

#### Scenario: Lookups have stopped
- **WHEN** TypeSafe no longer accepts the key, the device can no longer read it, or there is no connection
- **THEN** the page still leads to the list, and checked tags can be saved

#### Scenario: Not offered
- **WHEN** Steam is the chosen source, game tags are off, or Jev has not answered for any game
- **THEN** the page does not offer to check tags

#### Scenario: Finding it
- **WHEN** the player searches Settings for checking or correcting tags
- **THEN** the search leads to the Game tags page
