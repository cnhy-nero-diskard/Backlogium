# Spec Delta

## MODIFIED Requirements

### Requirement: Settings uses task-oriented groups
Settings SHALL present a compact Steam account entry followed by Preferences, Connectivity & data, and Application sections. Each destination SHALL open inside the Settings graph. Settings SHALL occupy one top-level navigation item.

#### Scenario: Opening Settings
- **WHEN** the player selects the Settings top-level destination
- **THEN** Steam account appears first, followed by compact navigable preference rows with consistent icons, titles, relevant context, and trailing navigation affordances

#### Scenario: Task groups are predictable
- **WHEN** the player scans Settings for a task
- **THEN** Preferences groups Library & games, Game tags, Gameplay & tracking, and Notifications
- **AND** Connectivity & data groups Synchronization, Desktop companion, Storage & backups, and Completion times
- **AND** Application groups Privacy & permissions, Advanced & diagnostics, and About & updates

#### Scenario: Opening a Settings group
- **WHEN** the player activates a group
- **THEN** its detail destination opens with a clear title, reachable Back action, and the operations and subpages assigned to that destination

#### Scenario: Returning to Settings
- **WHEN** the player returns from a Settings detail destination
- **THEN** the Settings overview restores its previous scroll position and current statuses

#### Scenario: Scrolling a long destination
- **WHEN** the player scrolls a Settings detail or focused operation page
- **THEN** its title and Back affordance remain reachable and system Back returns to the expected origin

## ADDED Requirements

### Requirement: Game tags page
Settings SHALL offer one Game tags page directly in its overview, the sole destination for choosing Off, Steam or Jev and for connecting Jev. Before a source is chosen, the page SHALL explain what tags add and, for each source, who judges the tags, what is sent to whom, what the player needs and what it costs. It SHALL also say that tags are saved on this device.

#### Scenario: Before choosing a source
- **WHEN** the player opens the Game tags page while game tags are off
- **THEN** both sources are explained next to their choice, Steam is marked as the standard one, and nothing has been sent

#### Scenario: Jev is not connected
- **WHEN** the player selects Jev before connecting it
- **THEN** the page leads to connecting it, and the current choice stays in effect until Jev is connected and its lookup is confirmed

#### Scenario: Finding the page
- **WHEN** the player searches Settings for tags, tokens, Jev or TypeSafe, or opens Privacy & permissions
- **THEN** each leads to this page, and Privacy & permissions summarizes what is sent to Steam and to TypeSafe

### Requirement: Connecting Jev checks the key first
The player SHALL connect Jev by entering their own TypeSafe key. The app SHALL check the key with TypeSafe through a request that is free and contains no library data, and SHALL save the key only when it is accepted. A rejected key, a failed connection and a key that the device cannot save SHALL be reported differently.

#### Scenario: Key accepted
- **WHEN** TypeSafe accepts the key
- **THEN** it is saved, and the page shows it in masked form with actions to replace it and to disconnect Jev
- **AND** no game has been sent yet

#### Scenario: Key rejected
- **WHEN** TypeSafe rejects the key
- **THEN** it is not saved, any earlier key stays in place, and the page says that TypeSafe did not accept it

#### Scenario: TypeSafe cannot be reached
- **WHEN** the check cannot be completed
- **THEN** the key is not saved, and the page says that TypeSafe could not be reached without calling the key wrong

#### Scenario: Key cannot be saved
- **WHEN** TypeSafe accepts the key, but the device fails to encrypt or store it
- **THEN** the page says that the key was accepted but not saved, any earlier key stays in place, and the player can try again

### Requirement: Game tags page shows the lookup's state
While a source is chosen, the page SHALL state how many library games it has answers for and when the last lookup finished. It SHALL also state when a lookup is running, will be tried again, or has stopped until the player acts.

#### Scenario: Tags are ready
- **WHEN** a lookup has finished
- **THEN** the page shows how many library games were answered out of how many, and the date of the last lookup
- **AND** if Jev is chosen and some games have no answer, it says that Jev is not asked about games without a Store description

#### Scenario: Lookup in progress
- **WHEN** a lookup is running
- **THEN** the page says so and shows its progress, and the player can still turn game tags off or switch source

#### Scenario: The source cannot be reached
- **WHEN** the latest lookup failed for a temporary reason
- **THEN** the page names the source that could not be reached, and says that saved tags are still used and that the app will try again

#### Scenario: Jev has stopped
- **WHEN** TypeSafe has refused the key or a request
- **THEN** the page says which of the two it was, that saved tags are still used, and offers to replace the key or try again

#### Scenario: Key can no longer be read
- **WHEN** Jev is chosen and the device can no longer read the saved key
- **THEN** the page says so and that saved tags are still used, and offers to enter a key or disconnect Jev
- **AND** it does not offer to try again, to look up waiting games or to ask Jev again until a key is saved

#### Scenario: Games are waiting after a restore
- **WHEN** a restored backup has left games without a Jev answer while Jev is the chosen source
- **THEN** the page states how many games are waiting and the estimated cost, and looks them up only after the player confirms

### Requirement: Game tags page offers to ask Jev again
While Jev is the chosen source, the page SHALL offer to ask Jev again about every library game with a saved Jev answer. The action SHALL open a confirmation with the number of games and the estimated cost. It SHALL be unavailable while a lookup is running or has stopped until the player acts.

#### Scenario: Asking again about all games
- **WHEN** the player confirms asking again about 273 games
- **THEN** the page shows how many new answers have arrived, and earlier tags stay in use until they are replaced

#### Scenario: Nothing to ask again
- **WHEN** another source is chosen, or no game has a saved Jev answer yet
- **THEN** the page does not offer the action

### Requirement: Game tags page shows the tokens Jev has used
While a TypeSafe key is saved, or once any tokens have been counted, the page SHALL show how many input and output tokens Jev has used on this device and what they are estimated to have cost. It SHALL show this for the saved key and for all keys together, each with the date since which it was counted. It SHALL say that the cost is an estimate and that TypeSafe shows the actual charge.

#### Scenario: Tokens used with one key and in total
- **WHEN** the player has replaced a key after 1,000,000 input tokens and the new key has used 400,000
- **THEN** the page shows 400,000 input tokens for the current key and 1,400,000 in total, each with its date and estimated cost

#### Scenario: Nothing counted yet
- **WHEN** a key is saved and no reply has been counted, even if Jev's answers came from a backup
- **THEN** the page says that no tokens have been counted on this device yet

#### Scenario: Jev is disconnected
- **WHEN** the player disconnects Jev after using it
- **THEN** the page still shows the total, without a count for a current key
