---
name: run-on-device
description: Build and install the debug app, prepare its completion-times dataset, and launch it on the selected device. Use for debug runs from the current repo or a worktree.
allowed-tools: Bash(git:*, gradlew:*, adb:*)
license: MIT
metadata:
  author: cline
  version: "1.0"
---

# Run On Device

Rebuild and install the debug APK, prepare its completion times, and launch it over ADB.

## Usage

- `$run-on-device` — install from the **current** repo, prepare completion times, and launch.
- `$run-on-device <worktree>` — run the same workflow from the named worktree.

Package id used for launch: `com.example.backlogium.debug` (the debug build applies an
`applicationIdSuffix`, so it installs side by side with the signed release app rather
than replacing it).

One-time cleanup of legacy debug installs: debug builds installed before this change
used the release package id `com.example.backlogium` (debug-signed). If such an install
is present on a device, export anything valuable from it first, then remove it with
`adb -s "$serial" uninstall com.example.backlogium` before installing or restoring the signed
release build at that id.

## Workflow

### Local emulator target

For local emulator runs, first follow [AGENTS.md](../../../AGENTS.md) and use
`scripts/test-emulator.sh start` (macOS/Linux) or `scripts/test-emulator.ps1 start`
(Windows). Check its GPU verification succeeds. Set `ANDROID_SERIAL` to its
reported serial, add `-Pandroid.injected.device.serial=<serial>` to `installDebug`,
and use `adb -s <serial>` for every ADB command below. For
`connectedDebugAndroidTest`, keep `ANDROID_SERIAL` set and pass
`-Pandroid.testInstrumentationRunnerArguments.serial=<serial>`; the runner
argument alone does not select a device. Avoid the task's `--serial` option with
AGP 9.3.0 (see the launcher guide for the reproduced plugin failure). Never use
an untargeted emulator install or test with a wireless phone attached. See
[the launcher guide](../../../docs/test-emulator.md) for overrides and Windows
benchmark limits. This does not change an explicitly requested phone deployment.

For a phone deployment, use `adb devices -l` to identify the requested device.
Set `ANDROID_SERIAL` and `-Pandroid.injected.device.serial=<serial>` to that serial as
well. Use the same serial for dataset preparation and launch.

### 1. Resolve the build directory

- If a `<worktree>` argument is given, resolve it with `git worktree list`.
  Verify its Gradle wrapper and confirm its branch with `git -C <path> rev-parse --abbrev-ref HEAD`.
- If no argument, use the current working directory.
- Report which directory and branch you are building from.
- Set `$serial` to the selected device ID in the build and ADB commands below.

### 2. Build + Install (single blocking call — no background process)

Run the build in the foreground with an extended tool timeout. Do NOT use
`Start-Process` + log polling: that two-step pattern is the recurring hang source —
the run starts the build, ends the turn, and the install result never gets checked.
One blocking call reaches a terminal state in the same tool result, so there is no
second half to drop.

On macOS or Linux, run this from the selected directory and wait for Gradle's result.

```sh
ANDROID_SERIAL="$serial" ./gradlew :app:installDebug "-Pandroid.injected.device.serial=$serial"
```

On Windows:

```powershell
$env:ANDROID_SERIAL = $serial
.\gradlew.bat :app:installDebug "-Pandroid.injected.device.serial=$serial"
```

Pass an explicit long timeout to the shell tool (at least 600000ms / 10 minutes;
observed builds range from ~10s warm to ~95s cold, and a cold Gradle daemon plus
`packageDebug` can exceed the default). Wait for the single result:

- Success terminal state: `> Task :app:installDebug` … `Installed on 1 device.` and `BUILD SUCCESSFUL`.
- Failure terminal state: `BUILD FAILED`.

Only proceed once one of those two states appears in the result. If `BUILD FAILED`,
report the error output — do not proceed to launch.

Fallback, only if the foreground call itself times out at the tool level: rerun the
build writing to `build_install.log` / `build_install_err.log` and poll that file
with `Start-Sleep` in a loop *without ending your turn* until one of the two
terminal states above appears. An ended turn with a build still running looks like
a hang to the user.

### 3. Prepare completion times

After a successful install, run this command on the same device and wait for
its result. Use the selected device serial as `$serial`.

```sh
adb -s "$serial" shell am instrument -w -r com.example.backlogium.debug/com.example.backlogium.debug.PrepareCompletionTimes
```

- `completion_times=applied` means the debug app downloaded, verified, and applied the published dataset.
- `completion_times=already_installed` means the debug app reused its existing dataset.
- In both cases, confirm `INSTRUMENTATION_CODE: -1` and report the returned `dataset_version`.
- If preparation fails, report its message and continue to launch. If an older checkout lacks the command, report that preparation was unavailable for that build.

### 4. Launch on device

```powershell
adb -s "$serial" shell am start -W -n com.example.backlogium.debug/com.example.backlogium.MainActivity
```

Confirm `Status: ok` in the output.

Do not launch with `adb shell monkey`, even for a single event: it turns the
device's rotation lock off when it exits (issue #164).

### 5. Report

Report the build directory, branch, install result, dataset outcome and version, and launch confirmation.

## Guardrails

- **Run everything inside the target worktree.** Never switch branches in the original repo.
- **Do not launch if the build failed.** Stop and report the error.
- **Only commit log files if intended.** `build_install*.log` are build artifacts; prefer to leave them untracked.
- **Verify before reporting success.** Confirm the `installDebug` task and the launch `Status: ok` line actually appear in the output.
