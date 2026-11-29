# local-library-state Specification

## Purpose

Defines how Backlogium reads Steam installation records from a paired desktop and uses dated
reports to show installation state for tracked games.

## Requirements

### Requirement: Installed state is reported from the host
The agent SHALL report installed Steam applications from every configured library location.
Each entry SHALL include the Steam app ID and the on-disk size recorded by Steam.

#### Scenario: Games across several library folders
- **WHEN** the host has Steam libraries on more than one drive
- **THEN** games installed in every configured library are reported

#### Scenario: Size reported alongside identity
- **WHEN** an installed game is reported
- **THEN** the report carries the space it occupies on disk

#### Scenario: A game removed since the last report
- **WHEN** a game has been uninstalled on the host and a new report is received
- **THEN** it is no longer reported as installed

### Requirement: An unreadable report is not an empty one
The agent SHALL publish a report only after reading all configured library locations and their
installation records successfully. A failed refresh SHALL retain the previous report and its date.

#### Scenario: Records in an unrecognised format
- **WHEN** the host's installation records cannot be parsed
- **THEN** no installed state is overwritten, and the condition is distinguishable from a genuinely
  empty library

#### Scenario: Records unreadable
- **WHEN** a configured library or its installation records cannot be read
- **THEN** the previously reported state is retained with its original date, and is not replaced by
  a partial or empty set

#### Scenario: A genuinely empty library
- **WHEN** the host has Steam installed with no games installed
- **THEN** an empty installed set is reported, and it is distinguishable from a failure to read

### Requirement: Installed state is always dated
The app SHALL retain the most recent report so that installed state remains available while the
host is unreachable, and SHALL present when that state was last confirmed wherever it is shown.
The app SHALL present retained state as of the last successful report.

#### Scenario: Host asleep
- **WHEN** the host is unreachable and the player views their library
- **THEN** the last reported installed state is shown, together with when it was reported

#### Scenario: Freshly reported
- **WHEN** a report has just been received
- **THEN** installed state is shown with the new confirmation time

#### Scenario: State never reported
- **WHEN** no report has ever been received for a paired agent
- **THEN** no installed state is claimed for any game

### Requirement: Ownership and installation are independent facts
The app SHALL match installation records to tracked games by Steam app ID, including owned and
Family Shared games. An installation report SHALL leave the tracked library and game sources
unchanged.

#### Scenario: Owned but not installed
- **WHEN** a game is owned and absent from the installed report
- **THEN** it is shown as owned and not installed

#### Scenario: A tracked Family Shared game is installed
- **WHEN** the host reports an installed game already tracked as Family Shared
- **THEN** the app shows the game as installed and preserves its Family Shared source

#### Scenario: Installed but not tracked
- **WHEN** the host reports an installed app ID the app does not track
- **THEN** the report does not add it to the Library

#### Scenario: Ownership unaffected by an unreachable host
- **WHEN** the host has never been reachable
- **THEN** every owned game is presented exactly as it is today, with no installation claim either
  way
