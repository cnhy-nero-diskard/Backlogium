# Spec Delta

## ADDED Requirements

### Requirement: Game tags setting
Library & games SHALL be the sole destination for turning game tags on or off. The setting SHALL explain, before the player turns it on, what tags add, that the app sends the library's app ids to Steam without a key or account, that lookups are free, and that tags are saved on this device until they are turned off.

#### Scenario: Before turning tags on
- **WHEN** the player opens Library & games while game tags are off
- **THEN** the Game tags setting shows its explanation next to the control, and nothing has been sent

#### Scenario: Finding the setting
- **WHEN** the player searches Settings for tags or opens Privacy & permissions
- **THEN** both lead to this setting, and Privacy & permissions summarizes what is sent

### Requirement: Game tags setting shows the lookup's state
While game tags are on, the setting SHALL state how many library games have tags and when tags were last checked. It SHALL state when a lookup is running or has failed.

#### Scenario: Tags are ready
- **WHEN** a lookup has finished
- **THEN** the setting shows how many library games have tags out of how many, and the date of the last check

#### Scenario: Lookup in progress
- **WHEN** a lookup is running
- **THEN** the setting says so, and the player can still turn game tags off

#### Scenario: Steam cannot be reached
- **WHEN** the latest lookup failed
- **THEN** the setting says that Steam could not be reached, that saved tags are still used, and that the app will try again
