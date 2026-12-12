# Design

## Context

The debug APK has its own app data. The completion-times repository already discovers, verifies, and applies a published dataset independently of Steam setup.

## Decisions

- Run-on-device invokes a command declared in the debug manifest after installation and before launching the main activity. The command returns its outcome and dataset version to ADB.
- If a dataset is already applied, return its version immediately. Otherwise use the same download, checksum, and atomic apply flow as first-run setup.
- Launch the app when the dataset command reports a failure and include that failure in the workflow result. A later run can retry an empty installation.

## Verification

Exercise a fresh install, a reinstall with an applied dataset, and the failure result on the targeted test emulator. Check the release manifest for debug command isolation.
