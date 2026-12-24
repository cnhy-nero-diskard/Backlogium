# Spec Delta

## ADDED Requirements

### Requirement: Game tags page
Library & games SHALL lead to one focused Game tags page, the sole destination for choosing Off, Steam or Jev and for connecting Jev. Before a source is chosen, the page SHALL explain what tags add and, for each source, who judges the tags, what is sent to whom, what the player needs and what it costs. It SHALL also say that tags are saved on this device.

#### Scenario: Before choosing a source
- **WHEN** the player opens the Game tags page while game tags are off
- **THEN** both sources are explained next to their choice, Steam is marked as the standard one, and nothing has been sent

#### Scenario: Jev is not connected
- **WHEN** the player selects Jev before connecting it
- **THEN** the page leads to connecting it, and the current choice stays in effect until Jev is connected and its lookup is confirmed

#### Scenario: Finding the page
- **WHEN** the player searches Settings for tags, Jev or TypeSafe, or opens Privacy & permissions
- **THEN** each leads to this page, and Privacy & permissions summarizes what is sent to Steam and to TypeSafe

### Requirement: Connecting Jev checks the key first
The player SHALL connect Jev by entering their own TypeSafe key. The app SHALL check the key with TypeSafe through a request that is free and contains no library data, and SHALL save the key only when it is accepted. A rejected key and a failed connection SHALL be reported differently.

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

### Requirement: Game tags page shows the lookup's state
While a source is chosen, the page SHALL state how many library games it has answers for and when the last lookup finished. It SHALL also state when a lookup is running, will be tried again, or has stopped until the player acts.

#### Scenario: Tags are ready
- **WHEN** a lookup has finished
- **THEN** the page shows how many library games were answered out of how many, and the date of the last lookup

#### Scenario: Lookup in progress
- **WHEN** a lookup is running
- **THEN** the page says so and shows its progress, and the player can still turn game tags off or switch source

#### Scenario: The source cannot be reached
- **WHEN** the latest lookup failed for a temporary reason
- **THEN** the page names the source that could not be reached, and says that saved tags are still used and that the app will try again

#### Scenario: Jev has stopped
- **WHEN** TypeSafe has refused the key or a request
- **THEN** the page says which of the two it was, that saved tags are still used, and offers to replace the key or try again
