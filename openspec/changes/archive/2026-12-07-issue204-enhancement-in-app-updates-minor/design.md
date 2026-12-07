# Design

## Context

The updater already traverses the GitHub release catalog, compares Android version codes, checks APK digest and signer, and hands off to PackageInstaller. Discovery currently stores one release, posts from the repository, and uses one timestamp for both attempts and completed checks. The app shell hosts the preview, Settings initiates manual discovery, and install success clears the available release. The HLTB repository uses the catalog too, with one entry point that discovers, downloads, and applies. [Proposal](proposal.md)

## Goals / Non-Goals

Keep a single source of app-update availability and one foreground owner for the two update dialogs. Build on the existing Play-independent distribution, Android confirmation, and verified transactional dataset apply paths.

## Decisions

### Reuse one discovery path across triggers

Use the existing app-update repository and daily worker. Make the repository share a request already in progress so concurrent manual and startup checks receive the same result. Serializing forced checks by itself would still issue back-to-back requests. Scope the startup trigger to one cold UI launch and keep it independent of composition and navigation.

| Trigger | Start condition | Result handling |
| --- | --- | --- |
| Cold launch | Start asynchronously in an eligible build, joining any check in progress | Queue a first foreground preview for an unannounced offer |
| Manual check | Start on demand regardless of the last attempt, or join a check in progress | Report the result in About & updates and let the user review the offer |
| Daily app worker | Use the existing unique 24-hour network-constrained work and its 20-hour recent-attempt guard | Post through the existing app-update channel when there is a new offer and no foreground claim |

Retain the last attempt for cadence and store the last successful check and its outcome separately. Consult the real installed package before showing a retained offer, including offline. A complete catalog can establish that an offer no longer qualifies. A partial response keeps the last confirmed information. Keep the current stable-tag selection and APK-plus-matching-checksum rules for the target.

### Build history from the existing catalog

Normalize supported stable app releases using `ReleaseVersion`, collapse duplicate versions, and use the sorted catalog to find the immediately lower published version for each row. Apply the installed-to-target range when projecting rows. Historical rows need only release identity and notes. The artifact requirements apply to the one offered target. A latest-release response supplies only one release body.

Make the version list and bounded legacy text available from the catalog. Reuse the validated structured-notes reader for historical entries and enrich with bounded requests as the preview needs them. Reuse retained notes on a temporary asset failure, track whether the catalog covered the full range, and expose per-release missing notes and history retry through the preview. Keep notes keyed to their version and store the active history for offline review. Maintain one installable-offer model so history or note failures cannot choose a different APK.

### Coordinate announcements and navigation at the app shell

Let the existing activity-scoped update state own pending destinations, the current dialog, and the active update operation. Drive it with versioned requests from startup, the Settings banner, manual review, and notification taps. Give pending What's New priority. Consume the preview request once when the app is foregrounded, onboarding has exited, the destination is ready where required, and the offer still qualifies. Retain navigation and modal state across activity recreation.

Claim an automatic announcement for the version in one place. Store delivery after the preview is presented or the system notification posts successfully. Notification denial keeps a pending offer available and leaves its delivery unrecorded. A user-requested review can reopen an announced or deferred offer. Treat Later and ordinary dismissal while awaiting a decision as deferral of that tag, carrying forward the saved decline. A download cancel leaves the applicable offer available for retry.

Use the registered Updates section under About & updates for the solid-background banner, then open the shared preview on arrival. Route update notification taps through the same host on cold launch and `onNewIntent`. Resolve old unversioned intents against the current eligible offer and show current status for a stale versioned tap. Continue to honor Settings navigation safeguards. Within the existing styled sheet, give notes a bounded scrolling area and keep status and the accessible action footer outside it.

### Tie transfer and callbacks to the selected release

Keep the selected release and its staged files owned by the active transfer through download, verification, and Android handoff. A catalog refresh can advertise another target while the active view still represents the original selection. Protect both its final and partial files from sweeping until the active operation releases them. Use the install result and actual package version to clear just the completed or obsolete offer and leave a still-newer offer available. This also lets the app reconcile after a process restart or a manually installed APK. Reuse the current digest, signer, permission, and PackageInstaller confirmation paths.

### Recognize installed releases on the first suitable foreground session

Read Android's installed version code through the existing package-info provider. Keep locally observed installed versions, a pending installed release, and its acknowledgement in device-local update state. Initialize a fresh install's baseline when onboarding finishes or is skipped. A later higher official version qualifies even when Android installed the APK from outside Backlogium. An in-app handoff may retain the verified target's notes before committing the installer session. Presentation eligibility is established by the running version after installation.

For installs already in use at rollout, evaluate Android's install and update timestamps together with prior local setup state before initializing the baseline. This gives the first supporting release a way to recognize a legacy in-place replacement. A completed onboarding exit makes presentation eligible even if user-selected setup stages are still running in the background. Acknowledge on dismissal and persist that write before advancing to a newer update preview. An interrupted unacknowledged presentation stays pending for the next suitable foreground session. [Android package metadata](https://developer.android.com/reference/android/content/pm/PackageInfo#lastUpdateTime)

### Package notes with their own release

Pass the already validated release JSON into the release build as a generated asset before signing. The release workflow can compare the embedded bytes with its upload asset before publishing and compute the digest over the final APK. Use the same tag and bounds checks for both packaged and remote notes.

What's New prefers the embedded exact-tag notes, then uses matching retained structured or sanitized legacy notes. When those sources are unavailable and the network is usable, resolve only the installed release's tag with the existing notes parsing and fallback. Show an honest unavailable state while notes are missing. A network-only lookup would leave manual upgrades without notes when opened offline. [Release workflow](../../../.github/workflows/release.yml)

### Keep dataset checking available without starting a transfer

Extract the existing `hltb-dataset-vN` selection and applied-version comparison into an availability operation that checks for the dataset and checksum assets in the catalog. Completion times can show the resulting version and call the existing verified apply path on explicit Download and apply. The explicitly selected setup stage can keep composing lookup and application under the current operation contract. Preserve checksum and payload validation and the transactional manual-match precedence.

The saved switch controls one separate network-constrained daily HLTB job. Recheck the opt-in and applied version before notifying, including when a manual apply overlaps the worker. After a successful notification, record the dataset version so worker retries or process restarts do not repost it. Use a dataset-specific channel and navigation target. Cold and warm taps open Completion times, where the known offer is reconciled against the applied version. Reopening the app reconciles the saved schedule, while the worker's due run controls automatic discovery.

## Risks / Trade-offs

- First rollout has no saved previous version code → Treat replacement timestamps and prior setup state as migration evidence only. A same-version replacement before any version observation is ambiguous. Later upgrades use the stored code.
- Long histories can exceed a small viewport and span many asset requests → Render a bounded notes region, use the existing per-asset limits, and verify that the footer stays usable at large text sizes.
- A stale notification can be tapped after a newer install or dataset apply → Resolve it against the installed or applied version on arrival before presenting an action.

## Migration Plan

Read the old update timestamp as an attempt, preserve valid saved offers and deferrals, and let the next successful check establish the first confirmed timestamp. Put the embedded notes in the first APK that ships What's New so upgrading directly from an older build works offline. The existing release asset and APK naming and checksum contracts keep older clients compatible. Introduce the dataset preference with its disabled default and reconcile scheduling from that saved state.
