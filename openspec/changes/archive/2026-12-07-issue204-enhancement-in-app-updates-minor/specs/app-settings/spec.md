# Spec Delta

## MODIFIED Requirements

### Requirement: Completion times section

Completion times SHALL show the applied HowLongToBeat dataset's version, gathering date, and library coverage. It SHALL offer a manual availability check, an explicit download and apply action when a newer dataset is available, an off-by-default daily availability preference, and the contribution export. Individual game matching remains reachable through Match Center.

#### Scenario: Viewing the section
- **WHEN** a dataset has been applied
- **THEN** the section shows the installed dataset version, when its data was gathered, and how many of the user's games it covers, including offline and before any check

#### Scenario: No dataset applied
- **WHEN** no dataset has ever been applied
- **THEN** the section says so and offers a way to obtain one

#### Scenario: Checking for a newer dataset
- **WHEN** the user activates the check control
- **THEN** the section runs an immediate availability check and reports a newer version, a confirmed up-to-date result, or a check failure
- **AND** availability is confirmed briefly beside the download action, which keeps the target version visible after the confirmation clears

#### Scenario: Control while a check runs
- **WHEN** a check, download, or apply operation is already in flight
- **THEN** the section shows the current stage and prevents a duplicate operation until it settles

#### Scenario: Check fails
- **WHEN** a manual check cannot reach the release service
- **THEN** the section reports that the check did not complete, remains usable, and shows any previously applied dataset as in effect

#### Scenario: Producing a contribution file
- **WHEN** the user activates the contribution control
- **THEN** the section states what the file reveals before it is written, and the user chooses where it is written

#### Scenario: No library-wide lookup offered
- **WHEN** the player looks for matching in Completion times
- **THEN** the section offers the existing Match Center for targeted matching and the dataset controls operate on published completion data only

#### Scenario: Each status sits with its own action
- **WHEN** the section presents more than one operation
- **THEN** each operation's status appears with its own control

#### Scenario: Daily availability preference
- **WHEN** the user opens Completion times
- **THEN** the section shows the current daily check preference, initially off, and describes that it checks availability and can send a notification
- **AND** changing it sets the preference without downloading a dataset

#### Scenario: Dataset notification opens Completion times
- **WHEN** the user taps a dataset availability notification
- **THEN** Settings opens Completion times and shows the actionable dataset status
- **AND** download and apply requires the user's explicit action there

### Requirement: Updates section

About & updates SHALL show the installed version and project information in every build. Eligible builds SHALL show the last completed check, an immediate check, the current offer and any associated status, and a direct action to review it. A pending update SHALL have a temporary entry point in the Settings overview.

#### Scenario: Project information
- **WHEN** the player opens About & updates in any build
- **THEN** it identifies the project and its maintainer and links to the repository, maintainer profile, issue tracker, public release archive, and license

#### Scenario: Viewing the section
- **WHEN** the player opens About & updates in an eligible build
- **THEN** it shows the installed version, the time of the last successful check when known, and the pending offer or last confirmed result

#### Scenario: No check has completed
- **WHEN** there is no successful check on record, including after an offline startup attempt
- **THEN** the section shows that a check has yet to complete

#### Scenario: Update available
- **WHEN** a newer update is pending
- **THEN** the section identifies its version and provides a direct action to open the shared preview

#### Scenario: Declined update still reachable
- **WHEN** the player chooses Later or dismisses the preview while the offer is pending
- **THEN** the Settings overview shows a compact, solid-background Update available row labeled with the target version
- **AND** the same release remains reviewable in About & updates

#### Scenario: Opening the banner
- **WHEN** the player taps the banner
- **THEN** Settings opens the Updates section of About & updates and automatically opens the shared preview once for the still-eligible release

#### Scenario: The pending offer is cleared
- **WHEN** an install makes the offered release current, or a completed check confirms there is no eligible newer release
- **THEN** the overview removes the temporary banner for that offer

#### Scenario: Checking manually
- **WHEN** the player activates the check control
- **THEN** an immediate check starts or joins discovery in progress and the section reflects its result, including a confirmed no-update result

#### Scenario: Check fails
- **WHEN** a manual check fails
- **THEN** the section reports that it did not complete, with retry available and any still-eligible offer visible
- **AND** the date of the last successful check continues to identify the last confirmed result

#### Scenario: Development build
- **WHEN** the player opens Settings in a build a published release cannot upgrade
- **THEN** the installed version and project information are visible and the update check, preview, and banner are absent
