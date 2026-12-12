# Proposal

## Why

A fresh Backlogium Debug install starts with an empty completion-times dataset. Preparing it during run-on-device makes estimates available for covered games without repeating the Settings steps.

## What Changes

- After installing the debug APK, run-on-device prepares the published dataset before launching the app.
- An existing applied dataset satisfies this step. The workflow reports the installed version or any preparation failure.

## Capabilities

### Modified Capabilities

- `build-variant-identity` gains dataset preparation in the debug device workflow.

## Impact

The debug APK and the repository's run-on-device skills gain a dataset preparation command. The command uses the existing verified download and atomic apply flow.
