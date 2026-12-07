# Spec Delta

## MODIFIED Requirements

### Requirement: Dataset discovery and verification

The system SHALL discover the dataset using its published `hltb-dataset-vN` release contract. It SHALL compare the positive integer dataset version with the applied dataset version. Download and application SHALL require an explicit user request, and the downloaded contents SHALL pass the existing checksum, format, and version checks before application.

#### Scenario: A newer dataset is published
- **WHEN** a check finds an eligible published dataset newer than the applied dataset, or the first eligible dataset when none has been applied
- **THEN** the version is offered for download independently of the installed app version

#### Scenario: Verification fails
- **WHEN** a downloaded dataset fails verification
- **THEN** the previously applied dataset remains in effect and the verification failure is reported

#### Scenario: Download fails
- **WHEN** a requested dataset download cannot complete
- **THEN** the previously applied dataset remains in effect, the failure is reported, and the app remains usable

#### Scenario: Dataset check is not part of app startup
- **WHEN** the app starts
- **THEN** completion lengths are served from local state and automatic discovery runs only on its opted-in schedule

#### Scenario: Already current
- **WHEN** a manual check confirms there is no newer dataset
- **THEN** the outcome is reported as up to date and no download is offered

#### Scenario: Explicit dataset application
- **WHEN** the user chooses to download and apply an offered dataset or explicitly runs the dataset stage in setup
- **THEN** the existing verified application flow downloads and applies the eligible dataset and retains manually chosen match IDs

## ADDED Requirements

### Requirement: Daily dataset availability discovery is opt-in

Daily availability discovery SHALL default to off. When enabled, the system SHALL perform a best-effort daily metadata check when connected and notify at most once per newer dataset version. The scheduled work and its notification action SHALL leave downloading and applying the dataset to user choice.

#### Scenario: Daily discovery is enabled
- **WHEN** the user enables the daily availability preference
- **THEN** there is one network-constrained daily schedule, with execution subject to device scheduling
- **AND** restarting the app preserves the preference and reconciles that schedule without creating duplicate work

#### Scenario: Daily discovery is disabled
- **WHEN** the preference is off by default or the user turns it off
- **THEN** there is no scheduled dataset metadata request or resulting availability notification
- **AND** manual checking is available

#### Scenario: A new dataset is found on a daily check
- **WHEN** a scheduled check finds a version newer than the applied dataset and the system permits notifications
- **THEN** it posts a dataset availability notification naming that version and records its successful announcement across subsequent checks and process restarts

#### Scenario: The check has nothing to announce
- **WHEN** the device is offline, discovery fails, no newer dataset exists, the version was already announced, or the system suppresses dataset notifications
- **THEN** the scheduled check stays quiet and any applied completion data stays available

#### Scenario: Scheduled discovery or a notification tap completes
- **WHEN** a daily check detects availability or the user taps its notification
- **THEN** the dataset is available to inspect in Settings → Completion times, with a separate explicit action to begin download and application
