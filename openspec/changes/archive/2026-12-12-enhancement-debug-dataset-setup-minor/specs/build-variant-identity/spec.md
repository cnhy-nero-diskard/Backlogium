## ADDED Requirements

### Requirement: Run-on-device prepares completion times for debug installs
After a successful installation, run-on-device SHALL prepare the published completion-times dataset in the target debug application before launching it. The workflow invocation SHALL authorize this preparation. Downloads SHALL use the existing checksum, version, and atomic application checks. The preparation command SHALL be available only in debug builds.

#### Scenario: Fresh debug installation
- **WHEN** run-on-device installs a debug build with an empty dataset
- **THEN** the workflow requests download and application of the published dataset and reports the applied version

#### Scenario: Debug installation with a dataset
- **WHEN** the target debug application already has an applied dataset
- **THEN** the workflow reports that version and proceeds to launch without downloading a dataset

#### Scenario: Dataset preparation fails
- **WHEN** the workflow cannot prepare the dataset after a successful debug install
- **THEN** it reports the dataset failure and still attempts to launch the debug application
