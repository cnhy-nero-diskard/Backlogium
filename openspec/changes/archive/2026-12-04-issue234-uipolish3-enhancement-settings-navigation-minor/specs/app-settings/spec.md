# Spec Delta

## ADDED Requirements

### Requirement: Library settings show the connected Steam profile
Library & games SHALL offer a link to the connected account's Steam Community profile and show the locally saved owned-game count and Steam playtime from that account's library. It SHALL show the saved Steam persona name and Steam level alongside the stats when available.

#### Scenario: Viewing a synced Steam account
- **WHEN** the player opens Library & games after a successful library sync, including offline
- **THEN** the card shows stats for the connected account from the saved Steam-owned games, including hidden owned games
- **AND** tapping the profile header opens that account's Steam Community page

#### Scenario: No synced library for the connected account
- **WHEN** the connected account has yet to complete its first library sync
- **THEN** the profile link is available and the card indicates that stats appear after syncing

#### Scenario: No Steam account connected
- **WHEN** Steam is unconfigured
- **THEN** the Steam profile card and its Settings search result are absent

### Requirement: Settings search opens the canonical destination
Settings SHALL offer an accessible local search indexed by localized labels and synonyms. An available result SHALL open the current canonical destination and identify the matching control. Search SHALL observe build and runtime availability and SHALL index only public setting metadata.

#### Scenario: Search from a configured or unconfigured install
- **WHEN** the player searches for a settings label or a supported synonym
- **THEN** results show readable destinations that reflect the current install and link to the actual control
- **AND** matching is usable offline and entering a result never executes an operation by itself

#### Scenario: Search has no eligible results
- **WHEN** a term matches nothing available in that build or app state
- **THEN** search presents a clear no-results state or an available prerequisite entry with an explanation

#### Scenario: Search shares or restores app state
- **WHEN** settings state contains a credential, private account value, token, address, or backup filename
- **THEN** search metadata, suggestions and results do not disclose that value

### Requirement: Settings navigation preserves operation and return context
Settings SHALL preserve valid routes, return context, and recoverable operation state across navigation, recreation and restart according to each operation's existing contract. Discovery, loading, errors, retries, validation, permissions, consent and confirmations SHALL remain reachable at the applicable control.

#### Scenario: Search opens a detail screen
- **WHEN** the player opens a search result, navigates to a valid nested action, and goes Back
- **THEN** the detail stack and search query or overview position are restored to the expected origin

#### Scenario: Complex operations have focused pages
- **WHEN** a player opens cloud connection, historical-range acquisition or re-filing, or backup and snapshot management
- **THEN** a focused page presents the current status, required disclosures and active operation actions with readable labels and reachable Back navigation

#### Scenario: Dirty rule draft or sensitive action
- **WHEN** navigation would leave an unsaved rule draft, or the player initiates a destructive operation or different-account restore
- **THEN** the existing validation and save/discard, confirmation, or account mismatch safeguards remain available before the operation proceeds

#### Scenario: Returning to a durable operation
- **WHEN** Settings is reopened or recreated while an operation remains active or awaits a decision
- **THEN** the current progress, pending choice, safe cancellation, or recovery action is shown according to that operation's persisted contract

## MODIFIED Requirements

### Requirement: Settings uses task-oriented groups
Settings SHALL present a compact Steam account entry followed by Preferences, Connectivity & data, and Application sections. Each destination SHALL open inside the Settings graph. Settings SHALL occupy one top-level navigation item.

#### Scenario: Opening Settings
- **WHEN** the player selects the Settings top-level destination
- **THEN** Steam account appears first, followed by compact navigable preference rows with consistent icons, titles, relevant context, and trailing navigation affordances

#### Scenario: Task groups are predictable
- **WHEN** the player scans Settings for a task
- **THEN** Preferences groups Library & games, Gameplay & tracking, and Notifications
- **AND** Connectivity & data groups Synchronization, Desktop companion, Storage & backups, and Completion times
- **AND** Application groups Privacy & permissions, Advanced & diagnostics, and About & updates

#### Scenario: Opening a Settings group
- **WHEN** the player activates a group
- **THEN** its detail destination opens with a clear title, reachable Back action, and the operations and subpages assigned to that destination

#### Scenario: Returning to Settings
- **WHEN** the player returns from a Settings detail destination
- **THEN** the Settings overview restores its previous scroll position and current statuses

#### Scenario: Scrolling a long destination
- **WHEN** the player scrolls a Settings detail or focused operation page
- **THEN** its title and Back affordance remain reachable and system Back returns to the expected origin

### Requirement: Existing settings operations remain reachable by intent
Every existing Settings control SHALL remain reachable at one canonical destination. Direct links, prerequisite prompts, and search results SHALL lead to that destination or its existing registered action. The before-and-after inventory SHALL cover conditional availability, actions, permissions, safeguards, and operation state as well as each destination.

#### Scenario: Routine account maintenance
- **WHEN** the player needs to connect Steam, rerun setup, sync, or inspect an update
- **THEN** credentials and setup are reachable through Steam account, manual sync and reconciliation through Synchronization, and eligible update actions through About & updates

#### Scenario: Data and privacy maintenance
- **WHEN** the player needs to import, export, back up, restore, download offline assets, contribute completion data, or configure cloud history
- **THEN** history and cloud operations are reachable through Synchronization, offline assets and backups through Storage & backups, and dataset management and contribution through Completion times, with their disclosures and confirmations

#### Scenario: Advanced operations remain secondary
- **WHEN** the player opens ordinary Settings
- **THEN** diagnostics and editable rule constants are reachable through Advanced & diagnostics, including any required rule-change review
- **AND** the diagnostics link describes the available logs, and the rule editors show review and discard actions only for a draft that needs attention

#### Scenario: Preferences and pairing
- **WHEN** the player looks for library, tracking, notification, or desktop controls
- **THEN** Library & games owns shared and hidden games, Gameplay & tracking owns the Live Monitor, daily quests and player-facing tracking rules, Notifications owns watch and alert controls, and Desktop companion owns the existing pairing and connection controls

#### Scenario: Wishlist storefront in the task-based layout
- **WHEN** the task-based Settings layout is active and the wishlist storefront control is available
- **THEN** Library & games is its sole destination for changing the country override or returning to Auto
- **AND** search and direct links open that destination and the saved selection carries into the new layout

#### Scenario: Permissions and shared prerequisites
- **WHEN** the player uses Privacy & permissions or encounters a prerequisite in another destination
- **THEN** existing data-sharing disclosures and system permission or credential actions are discoverable through direct links to their canonical control
- **AND** the same preference, credential, or operation is not independently editable in multiple places
- **AND** Privacy & permissions summarizes the credential, delivery controls, data source, or sharing consequence alongside each shortcut

#### Scenario: Completion review is available
- **WHEN** the player looks for game matching
- **THEN** Completion times offers a direct Match Center entry whether or not matching requires attention

#### Scenario: Adjusting routine cloud catch-up
- **WHEN** the player adjusts routine catch-up on a configured reader
- **THEN** the stepped slider labels the selected policy, offers all five existing choices, and saves the selected policy when the interaction finishes

### Requirement: Settings summaries communicate state and next action
Settings rows SHALL use concise contextual status indicators when the player can act on the state or needs to know about active work or an available update. Settings SHALL retain meaningful progress and actionable errors near their operations and keep healthy states quiet. Overview and search SHALL exclude credentials, tokens, endpoint details, and diagnostic internals.

#### Scenario: Account requires attention
- **WHEN** Steam credentials are missing or the latest manual sync failed
- **THEN** the Steam account or Synchronization entry identifies the problem and leads to the appropriate connect or retry action

#### Scenario: Data operations are healthy
- **WHEN** no data or privacy operation requires attention
- **THEN** the relevant rows are quiet and omit routine success and next-action boilerplate

#### Scenario: Advanced status
- **WHEN** no advanced rule draft or diagnostic failure needs attention
- **THEN** Advanced & diagnostics remains easy to find with routine noise suppressed

#### Scenario: Work is running or waiting for a constraint
- **WHEN** an operation is active, background work is waiting, or a result requires action
- **THEN** its destination shows its actual state, including measured progress where available, and exposes any enabled cancel, review, or retry action
- **AND** returning to the destination still shows a pending operation or actionable error

#### Scenario: Verifying a cloud reader
- **WHEN** the player submits a new or replacement reader
- **THEN** the connection page keeps the endpoint and masked draft in view while showing verification progress and preventing duplicate submission
- **AND** when verification finishes, it shows an explicit result beside the action
- **AND** a failed check keeps the current form available for correction and retry, while a successful check clears the typed credential

### Requirement: Settings loading preserves a stable shell
Settings SHALL keep its account entry, preference sections, and search entry identifiable while locally stored state is loading. Resolved values and statuses SHALL appear in place.

#### Scenario: Initial Settings load
- **WHEN** Settings has not yet resolved its local state
- **THEN** the structure is identifiable, and controls whose availability has yet to resolve do not claim a resolved state

### Requirement: Settings copy is externalized with locale-aware formatting
Settings overview, search, and detail destinations SHALL use Android string/plural resources for labels, search synonyms, descriptions, quantities, and formatted dates. This change adds no locale-qualified resources or translations; under a non-default locale copy SHALL fall back to the default English text while dates and quantities follow the device locale. First-level summaries SHALL use player-facing language; necessary technical identifiers SHALL appear only in the relevant detail context.

#### Scenario: Technical cloud configuration
- **WHEN** the player opens the cloud connection or history controls via Synchronization
- **THEN** endpoint and credential details remain available there, while the Settings overview describes the feature in plain language

#### Scenario: Non-default locale falls back to English copy
- **WHEN** Settings is shown under a non-default locale
- **THEN** overview and detail copy show the default English text with locale-aware date/quantity formatting without changing persisted settings or validation behavior

### Requirement: Updates section
About & updates SHALL show the installed version and project information in every build. In builds eligible for a published update, it SHALL offer update status, when a check last completed, an immediate check, and a direct path to update preview and release notes when present. In-app update controls and status SHALL be absent in builds that a published release cannot upgrade.

#### Scenario: Project information
- **WHEN** the player opens About & updates in any build
- **THEN** it identifies the project and its maintainer and links to the repository, maintainer profile, issue tracker, public release archive, and license

#### Scenario: Viewing the section
- **WHEN** the Settings screen is shown in a release build
- **THEN** it presents the running version and when a check last completed

#### Scenario: No check has completed
- **WHEN** no check has ever completed
- **THEN** the section says so, rather than presenting an error or an empty value

#### Scenario: Update available
- **WHEN** an update is available
- **THEN** the section identifies the available version and offers to apply it

#### Scenario: Declined update still reachable
- **WHEN** the user has declined the available update
- **THEN** the section still shows it and still offers to apply it

#### Scenario: Checking manually
- **WHEN** the user activates the check control
- **THEN** a check runs immediately and the section reflects its outcome, including when the
  outcome is that no update exists

#### Scenario: Check fails
- **WHEN** a manual check cannot reach the release service
- **THEN** the section reports that the check did not complete and remains fully usable

#### Scenario: Development build
- **WHEN** the Settings screen is shown in a development build
- **THEN** the installed version is visible without an update check or update prompt

### Requirement: Data & Backup section
Storage & backups SHALL offer a focused backup and snapshot destination separate from history import. It SHALL provide the automatic-snapshot toggle, adjustable retention and interval, currently retained snapshots with their actions, and manual Export backup and Import backup.

#### Scenario: Data & Backup section shown
- **WHEN** the backup and snapshot destination is opened
- **THEN** it presents the automatic-snapshot toggle, retention count, interval, snapshot list, and manual export and import actions

#### Scenario: Manual actions independent of the toggle
- **WHEN** the auto-snapshot toggle is off
- **THEN** the manual "Export Backup" and "Import Backup" actions remain visible and usable

#### Scenario: Adjusting retention count
- **WHEN** the user changes the snapshot retention count and confirms
- **THEN** the new count is persisted and used the next time a snapshot would be retained or
  discarded

#### Scenario: Adjusting snapshot interval
- **WHEN** the user changes the snapshot interval and confirms
- **THEN** the new interval is persisted and used the next time a successful sync evaluates
  whether a snapshot is due

### Requirement: Paired desktop section
Desktop companion SHALL show the current pairing state and offer discovery, manual address entry, and unpairing. The pairing input and its text and cursor SHALL remain visible when the software keyboard is open.

#### Scenario: Nothing paired
- **WHEN** no agent is paired and the player opens the section
- **THEN** it offers to search the local network and to enter an address directly

#### Scenario: Pairing in progress
- **WHEN** the player selects an agent
- **THEN** the section asks the player to verify the certificate fingerprint against the
  desktop display before submitting the pairing code

#### Scenario: Paired and reachable
- **WHEN** an agent is paired and reachable
- **THEN** the section shows the paired machine, its address and whether the agent supports Play on Desktop, when known
- **AND** it presents connection status separately from installation freshness and offers an icon-labeled refresh
- **AND** the page itself lists visible installations by game name with icons and reported sizes
- **AND** the player can sort the list by name or by reported size, largest first
- **AND** names and icons use the local library first, with batched public Steam lookups for missing details and an app-ID fallback for unresolved entries

#### Scenario: Paired and unreachable
- **WHEN** a paired agent cannot be reached
- **THEN** the section says so plainly, distinguishing it from not being paired at all
- **AND** an available report is identified as saved data with the time of the last check

#### Scenario: Unpairing
- **WHEN** the player removes the pairing, including while the desktop is unreachable
- **THEN** the app deletes its pairing credentials, clears its cached report and active
  installation filter, and returns Settings to its unpaired state without waiting for the desktop

#### Scenario: A previous pairing's request completes after unpairing
- **WHEN** an in-flight request from a removed pairing completes
- **THEN** it cannot restore the removed pairing's installed state or replace a new pairing's report

#### Scenario: Section reflects a failed pairing attempt
- **WHEN** an entered code is rejected
- **THEN** the section reports the failure and allows another attempt without restarting discovery

#### Scenario: Editing a desktop address with the keyboard visible
- **WHEN** the player edits the address on a narrow screen or with enlarged text
- **THEN** the focused field scrolls into the visible area and the text, cursor, and available actions remain reachable
- **AND** closing the keyboard restores the layout and retains the draft address
