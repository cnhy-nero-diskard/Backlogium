# app-updates

## Purpose

Defines how the app discovers, verifies, and installs updates to itself from the project's
GitHub Releases: discovery cadence and channel rules, notification and decline semantics,
readable release-note presentation, download visibility and cleanup, two-stage verification
before install, the install and relaunch flow, and the requirement that the whole path
degrade silently offline and stay entirely absent from builds it cannot upgrade.

## Requirements

### Requirement: Release discovery

The system SHALL discover newer versions from the project's GitHub Releases on cold app launch, through the existing daily schedule, and on manual request. It SHALL compare the newest published app release tagged with a valid `vX.Y.Z`. Drafts, prereleases, and other tag series SHALL be excluded. Concurrent triggers SHALL share a check in progress.

#### Scenario: Automatic check
- **WHEN** the existing daily check is due, the device has a network, and there has been no recent attempt
- **THEN** the published releases are checked and the newest stable app release is compared with the running version

#### Scenario: Manual check
- **WHEN** the user requests an immediate check
- **THEN** the user joins a check in progress or starts one regardless of the last attempt time, and its outcome is reported

#### Scenario: Manual and automatic checks share one cadence
- **WHEN** scheduled work becomes due shortly after a manual check
- **THEN** the recent attempt satisfies the scheduled check

#### Scenario: A manual check defers the next automatic one
- **WHEN** a cold-launch or manual check records an attempt
- **THEN** the scheduled check uses the same last-attempt time for its due guard

#### Scenario: Pre-release published
- **WHEN** a draft or prerelease appears in the catalog
- **THEN** official stable app releases are still considered and the draft or prerelease is excluded

#### Scenario: Tag is not a valid version
- **WHEN** the catalog includes a dataset release or another tag outside the supported version format
- **THEN** app update discovery proceeds using only valid app releases

#### Scenario: Check is not part of app startup
- **WHEN** the app first renders its local screens
- **THEN** their readiness is independent of whether a discovery request has been attempted or completed

#### Scenario: Cold launch triggers one check
- **WHEN** the user cold-launches a build eligible for updates
- **THEN** discovery starts asynchronously, independently of the daily due guard
- **AND** rotation, recomposition, and navigation during that launch do not trigger another startup check

#### Scenario: Discovery triggers overlap
- **WHEN** startup, scheduled work, or a manual request overlaps a check in progress
- **THEN** the triggers use the same request and outcome

### Requirement: Version comparison uses the installed package version
The system SHALL decide whether a release is newer by comparing the version encoded in its tag
against the running build's own package version, using the same ordering the platform uses to
decide whether an install is an upgrade. A release SHALL be offered only when the platform would
accept it as an upgrade.

#### Scenario: Newer release
- **WHEN** the latest release's version orders above the running build's
- **THEN** it is treated as an available update

#### Scenario: Same version
- **WHEN** the latest release's version equals the running build's
- **THEN** no update is offered

#### Scenario: Older release
- **WHEN** the latest release's version orders below the running build's
- **THEN** no update is offered, and no downgrade is attempted

#### Scenario: Offer implies installability
- **WHEN** an update is offered
- **THEN** the platform would accept the corresponding artifact as an upgrade rather than rejecting
  it as a downgrade

### Requirement: An available update is announced without transferring it

The system SHALL announce an eligible update found at startup or by the daily check through the shared foreground preview or an app-update notification, at most once per version. Manual checks SHALL report their result and use the same preview for review. The pending offer SHALL remain reachable while its version is eligible. APK transfer SHALL begin only after the user chooses Update now.

#### Scenario: Update found
- **WHEN** a startup check discovers a newer eligible version that has yet to be announced or deferred
- **THEN** one preview opens automatically at a suitable foreground moment with Update now and Later
- **AND** onboarding and any eligible What's New presentation take priority

#### Scenario: Scheduled check finds a new version
- **WHEN** scheduled discovery finds a newer eligible version with no foreground announcement pending and the system allows app-update notifications
- **THEN** one app-update notification offers to open its preview

#### Scenario: Nothing is downloaded on discovery
- **WHEN** a check finds a newer release
- **THEN** discovery retrieves release metadata and notes only, leaving the APK available for an explicit update request

#### Scenario: Release notes presented
- **WHEN** the user opens an available update from any entry point
- **THEN** the same native preview presents the running and target versions, their applicable release history, and the available actions

#### Scenario: Notification permission absent
- **WHEN** a background check finds a newer release and the system prevents posting the notification
- **THEN** the pending offer stays reachable in Settings and the version remains eligible to be announced

#### Scenario: Automatic announcements overlap
- **WHEN** a foreground preview and scheduled notification compete for the same version
- **THEN** only one automatic announcement is delivered for that version across checks, navigation, and later launches

#### Scenario: The pending offer is no longer eligible
- **WHEN** Android reports that the pending version is installed or superseded by the running package, or a completed release check confirms there is no eligible newer release
- **THEN** the obsolete offer and its pending indicator are cleared
- **AND** a still-eligible newer offer remains reachable if one is known

### Requirement: A declined version is not re-announced

The system SHALL remember a deferral for the version shown. Choosing Later or dismissing the preview while it awaits an update decision SHALL defer that version. A newer eligible version SHALL have its own announcement eligibility.

#### Scenario: Declining
- **WHEN** the user defers the available version
- **THEN** further checks leave that version available without reopening the preview automatically or posting another update notification

#### Scenario: A newer version after declining
- **WHEN** a version newer than the deferred version is published and found
- **THEN** it follows the normal announcement rules

#### Scenario: Declined update remains reachable
- **WHEN** the deferred update is still eligible
- **THEN** Settings still shows it and lets the user deliberately reopen the same preview and install it

### Requirement: The artifact is verified before installation
The system SHALL verify a downloaded release artifact before offering it to the installer, checking
both that the file matches the digest published alongside it and that it was signed by the same key
as the running build. An artifact failing either check SHALL NOT be installed and SHALL be deleted.

#### Scenario: Artifact verified
- **WHEN** a downloaded artifact matches its published digest and its signing certificate matches
  the running build's
- **THEN** it is passed to the installer

#### Scenario: Digest mismatch
- **WHEN** a downloaded artifact's digest does not match the published one
- **THEN** it is not installed, it is deleted, and the failure is reported as a failed download

#### Scenario: Signer mismatch
- **WHEN** a downloaded artifact's signing certificate does not match the running build's
- **THEN** it is not installed, it is deleted, and the failure is reported

#### Scenario: No published digest
- **WHEN** a release publishes no digest for its artifact
- **THEN** no update is offered for that release, rather than one being offered unverified

#### Scenario: Artifact absent from the release
- **WHEN** a release publishes no installable artifact
- **THEN** no update is offered for that release

### Requirement: Download is visible, cancellable, and leaves nothing behind

The system SHALL show download progress and a Cancel action while transferring the chosen release. The transfer and Android installation SHALL stay tied to that release while checks run. The system SHALL clean up artifacts when the operation completes, fails, or is abandoned.

#### Scenario: Progress shown
- **WHEN** the selected release artifact is downloading
- **THEN** the preview shows a progress indicator and the percentage when the total size is known

#### Scenario: Download abandoned
- **WHEN** the user cancels a download in progress
- **THEN** the transfer stops, its partial artifact is removed, and an eligible update remains available to retry

#### Scenario: Download fails
- **WHEN** a download fails
- **THEN** the preview reports the failure and offers retry for an eligible release after the partial artifact is removed

#### Scenario: Artifact removed after installation
- **WHEN** an update is installed
- **THEN** the downloaded artifact is removed

#### Scenario: Orphaned artifact swept
- **WHEN** discovery finds a staged artifact that belongs to neither a current offer nor an active operation
- **THEN** it removes that artifact

#### Scenario: Discovery overlaps a download or installation
- **WHEN** a check refreshes or changes the available version while a download or Android installation is active
- **THEN** the active artifact, progress, and installation status continue to refer to the release the user selected

### Requirement: Installation and relaunch
On the user's request and after verification, the system SHALL install the update and, on success,
relaunch the app. Any other outcome SHALL leave the installed app unchanged.

#### Scenario: Update applied
- **WHEN** a verified artifact is installed successfully
- **THEN** the app is relaunched on the new version

#### Scenario: Install succeeds while the app is backgrounded
- **WHEN** a verified artifact is installed successfully and the app has no visible activity at that
  moment
- **THEN** the app is not relaunched automatically, and a tap-to-open notification announcing the new
  version is posted instead, so the platform's background-activity-launch restriction is never
  attempted against

#### Scenario: Install declined at the system prompt
- **WHEN** the user cancels the system installation prompt
- **THEN** the app remains on its current version, is not relaunched, and the artifact is removed

#### Scenario: Install fails
- **WHEN** installation fails for any reason
- **THEN** the app remains on its current version and the failure is reported

#### Scenario: Permission to install not granted
- **WHEN** the user has not permitted this app to install applications
- **THEN** the requirement is explained and the user is directed to grant it, rather than the
  attempt failing without explanation

### Requirement: Updating never becomes a dependency

The app SHALL render and remain usable independently of release discovery. Automatic discovery failures SHALL be quiet and preserve last confirmed release information and any still-eligible offer. A failed attempt SHALL be distinguishable from a completed check that finds no update.

#### Scenario: Device offline
- **WHEN** a scheduled or startup check has no usable network
- **THEN** startup and local navigation proceed, and the user's last known update information remains available

#### Scenario: Service unreachable or rate-limited
- **WHEN** the service refuses or fails to complete a check
- **THEN** the attempt is recorded separately from the last successful check and keeps any still-eligible known offer

#### Scenario: Never checked
- **WHEN** no check has ever completed, including after a failed automatic attempt
- **THEN** About & updates shows the running version and indicates that no check has completed

#### Scenario: No feature reads update state
- **WHEN** the user navigates an ordinary destination while an offer is pending or deferred
- **THEN** the destination's data and actions remain available from local state and the shared update host owns any presentation

### Requirement: Structured release notes enhance but do not gate updates

The system SHALL prefer supported structured notes for each exact release tag. It SHALL accept structured content only when bounded, valid, and tagged for that release. Installation eligibility SHALL be independent of note availability.

#### Scenario: Supported structured notes are available
- **WHEN** a release in a preview carries valid structured notes for its tag
- **THEN** the preview uses the categorized user-facing notes and the notification uses the target release's concise summary when it is posted

#### Scenario: Structured notes are absent
- **WHEN** a release has only a legacy body
- **THEN** notes are presented using a bounded, sanitized rendering of that body and the release remains eligible under the usual update rules

#### Scenario: Structured notes cannot be retrieved
- **WHEN** a structured-notes request fails, is refused, or exceeds its allowed size
- **THEN** any matching legacy or cached notes remain usable and the target is still offered if eligible

#### Scenario: Structured notes are malformed or mismatched
- **WHEN** an asset is malformed, uses an unsupported schema, or names another tag
- **THEN** release presentation falls back to matching legacy or cached notes and version and installation decisions use the ordinary release checks

#### Scenario: Discovered notes are reviewed offline
- **WHEN** a pending update is reviewed after connectivity is lost
- **THEN** previously retained notes are readable and any remaining history gaps are identified

### Requirement: Update review presents readable product changes

The shared native preview SHALL show the installed and target versions together in an outlined capsule. Note sections SHALL be visually grouped by release and scroll within the available viewport. A separate footer SHALL show the applicable progress, consent, and recovery actions while essential controls remain reachable at compact widths and larger text sizes.

#### Scenario: Update has user-facing sections
- **WHEN** the user reviews a release with structured feature, fix, or performance sections
- **THEN** its version heading, readable section headings, and bullet items are available in the notes area

#### Scenario: Update is maintenance-only
- **WHEN** the release notes identify the release as maintenance
- **THEN** the preview shows the maintenance message under that version

#### Scenario: Notes are missing
- **WHEN** a published release has no readable notes
- **THEN** its version remains listed with an honest no-notes or unavailable message, and a recoverable fetch failure offers retry

#### Scenario: Legacy body contains generated Markdown
- **WHEN** fallback notes contain GitHub headings, emphasis markers, author suffixes, or a standalone changelog URL
- **THEN** the preview shows a bounded native summary with clean text and readable formatting

#### Scenario: Download is in progress
- **WHEN** the user starts an update with long release notes on a compact display
- **THEN** the notes continue to scroll above the fixed footer, which shows relevant progress, cancel, verification, installer consent, failure, and retry controls

#### Scenario: Full changelog is opened
- **WHEN** the user taps an available changelog action validated for the release and this repository over HTTPS
- **THEN** the validated destination opens externally

### Requirement: Update notifications use a concise release summary

An update notification SHALL identify its Backlogium release and carry a bounded plain-text product summary. Tapping it SHALL open the shared preview for that pending release.

#### Scenario: User-facing release item exists
- **WHEN** the notification's release has at least one user-facing item
- **THEN** the version and a clean summary of the first item are shown

#### Scenario: Maintenance release is announced
- **WHEN** a notification's release has only maintenance notes
- **THEN** it shows the maintenance message and an action to review the release

#### Scenario: Notification notes are unavailable
- **WHEN** the notification's release has no usable notes
- **THEN** the version and an action to review the release are still available

#### Scenario: Notification is opened
- **WHEN** the user selects an update notification while its release is still pending
- **THEN** one shared preview opens on either a cold or warm launch once the foreground is suitable

#### Scenario: Stale notification is opened
- **WHEN** the notified release is no longer the pending offer
- **THEN** About & updates shows the current status

### Requirement: Updating is offered only where it can work
The update capability SHALL be present only in builds that a published release could upgrade, and
SHALL be entirely absent otherwise.

#### Scenario: Release build
- **WHEN** the app is a release build
- **THEN** checks run, and the update surfaces are present

#### Scenario: Development build
- **WHEN** the app is a development build, which a published release cannot upgrade
- **THEN** no check runs and the update surfaces are absent, rather than offering an action that
  cannot succeed

### Requirement: Update previews include skipped published releases

The preview SHALL include each distinct stable app release newer than the installed version and at or below the target, ordered numerically newest first. Each version SHALL have its own heading. The highest version component changed since its immediate published predecessor SHALL determine a Major, Minor, or Patch capsule with consistent color and text.

#### Scenario: Several releases were skipped
- **WHEN** the published sequence is `v1.21.0`, `v1.21.1`, `v1.22.0`, `v2.0.0`, and `v2.1.0`, and the user upgrades from the first to the last
- **THEN** the preview shows `v2.1.0` Minor, `v2.0.0` Major, `v1.22.0` Minor, and `v1.21.1` Patch in that order, with the target prominent
- **AND** each heading and capsule label can be understood by a screen reader without relying on the capsule color

#### Scenario: History includes a release without install assets
- **WHEN** a stable app release within the range lacks an APK or checksum or appears more than once across release pages
- **THEN** it appears once in the preview with its own notes, if available, while only the eligible target is offered for installation

#### Scenario: Only one newer release exists
- **WHEN** the target directly follows the installed version in the published app series
- **THEN** the same preview shows just the target with its label and notes

#### Scenario: History is loading
- **WHEN** a preview opens while its release history is still being retrieved
- **THEN** it shows the target, any available notes, and a loading state while essential actions remain reachable

#### Scenario: The catalog is incomplete
- **WHEN** a release page needed for the preview cannot be retrieved
- **THEN** the preview keeps available notes, identifies the incomplete history, and offers retry

#### Scenario: A predecessor is unknown
- **WHEN** a displayed version has no known preceding published app release
- **THEN** the version stays in the preview and its classification is shown as unavailable

### Requirement: Installed release highlights are shown once

After an official release upgrade, the app SHALL show a distinct What's New presentation for the installed version on the first suitable foreground session after onboarding. This applies to upgrades through Backlogium and official APKs installed through Android. The acknowledged version SHALL be recorded on the device.

#### Scenario: Verified upgrade completed
- **WHEN** the running package version is higher than its saved installed baseline
- **THEN** What's New shows the installed release's highlights and detailed product notes
- **AND** the same version remains acknowledged after rotation, process death, and relaunch once the user dismisses it

#### Scenario: First rollout on an existing installation
- **WHEN** an existing installation first runs an official release supporting What's New and Android's install metadata shows a replacement with prior local app state and no saved version baseline
- **THEN** the installed release is eligible for What's New after onboarding

#### Scenario: A fresh installation finishes setup
- **WHEN** the user completes or skips first-run setup on a fresh installation
- **THEN** the installed version becomes the baseline without an upgrade presentation

#### Scenario: Package version stays the same
- **WHEN** an APK is only downloaded, installation is cancelled or fails, or the installed version equals its saved baseline
- **THEN** the saved version remains current and there is no new What's New presentation

#### Scenario: Installed notes are viewed offline
- **WHEN** an eligible upgraded release first opens without a network
- **THEN** What's New uses validated notes embedded for its installed tag, or the matching retained structured or sanitized legacy notes when available

#### Scenario: Both foreground presentations are eligible
- **WHEN** an eligible What's New presentation and a newer update preview are both pending
- **THEN** What's New appears first and the still-eligible preview follows only after dismissal
- **AND** navigation or recreation leaves at most one update-related modal on screen
