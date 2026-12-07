# app-settings

## Purpose

Defines the Settings destination: the Steam account section, sync section, editable
gamification rule configuration (and the retroactive-recompute behavior those edits
trigger), and the data-management (history import) controls.

## Requirements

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

### Requirement: Settings destination
The system SHALL provide a dedicated Settings destination reachable as a top-level navigation
destination, grouping the app's account, sync, data, and rule-configuration controls in one
place so the Home screen carries only progress content.

#### Scenario: Opening Settings
- **WHEN** the user selects the Settings destination from the app's navigation
- **THEN** the Settings screen is shown

#### Scenario: Settings renders offline
- **WHEN** the Settings screen is opened without network
- **THEN** it displays all current values from locally stored state and never blocks on a
  network call

#### Scenario: Settings while unconfigured
- **WHEN** Steam credentials are not configured
- **THEN** the Settings screen does not present a dead end, and the user is able to reach the
  onboarding flow to configure credentials

### Requirement: Steam account section
The Settings screen SHALL present the active SteamID and a masked form of the API key, with an
action that opens the onboarding flow so credentials can be changed. The raw API key SHALL NOT
be displayed.

#### Scenario: Viewing the account
- **WHEN** the Settings screen is shown while credentials are configured
- **THEN** it displays the active SteamID and a masked API key

#### Scenario: Editing credentials
- **WHEN** the user activates the account section's edit action
- **THEN** the onboarding flow opens so the user can change and re-save credentials

#### Scenario: Raw key never shown
- **WHEN** the account section is displayed
- **THEN** the API key appears only in masked form

### Requirement: Run setup section
Settings SHALL open the registered setup checklist, with each stage's latest reconciled state and support for deliberate reruns. A fresh rerun selection SHALL start empty.

#### Scenario: Opening setup from Settings
- **WHEN** the user activates the setup entry
- **THEN** the staged checklist is presented, listing every registered stage

#### Scenario: Last outcome shown per stage
- **WHEN** the checklist is presented from Settings
- **THEN** each stage shows its latest state, including pending work, cancellation, or recovery required

#### Scenario: Nothing selected by default
- **WHEN** the checklist is presented from Settings
- **THEN** no stage is selected until the user selects one

#### Scenario: Running selected stages
- **WHEN** the user selects one or more stages and starts them
- **THEN** those stages run and their outcomes replace the previously recorded ones

#### Scenario: Setup never run
- **WHEN** setup has never been run
- **THEN** the entry is still present and every stage shows as never run

#### Scenario: Credentials not configured
- **WHEN** no credentials are configured
- **THEN** the entry explains that credentials are required rather than starting stages that cannot
  succeed

#### Scenario: Return while work remains pending
- **WHEN** the user opens setup in Settings after continuing from onboarding with pending stages
- **THEN** Settings shows each pending stage's latest observable state and any actions available for that stage

### Requirement: Sync section
The Settings screen SHALL present the time of the last successful sync and a control that
triggers an immediate manual sync.

The section SHALL present each operation it offers as its own row carrying that operation's name,
its own status, and its own action, so that every status shown in the section is adjacent to the
control it describes. A status the user cannot act on SHALL be presented as a row with no control
rather than sharing a control with an unrelated operation.

#### Scenario: Viewing last sync
- **WHEN** the Settings screen is shown
- **THEN** it displays when the last sync completed

#### Scenario: Triggering a manual sync
- **WHEN** the user activates the manual sync control
- **THEN** a one-time poll is enqueued and the app reflects the updated state when it completes

#### Scenario: Sync control while a sync runs
- **WHEN** a manual sync is already in flight
- **THEN** the control cannot be triggered again until that sync completes

#### Scenario: Each status sits with its own action
- **WHEN** the Sync section presents more than one operation
- **THEN** each operation's status is presented in the same row as the control that triggers it

#### Scenario: Status with no action
- **WHEN** the section reports the state of work the user cannot trigger
- **THEN** that state is presented as its own row without a control, rather than beside a control
  belonging to a different operation

#### Scenario: Rearrangement preserves control behaviour
- **WHEN** the section is presented in its rearranged form
- **THEN** every control's enabled and disabled conditions are unchanged from before the
  rearrangement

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

### Requirement: Opt-in live monitor setting
The Settings screen SHALL provide an off-by-default Live monitor control. When enabled, it SHALL
keep the app's user-started foreground presence monitor active while no game is running, so a
subsequently started game can be detected without reopening the app or waiting for periodic sync.

#### Scenario: Enabling live monitor
- **WHEN** the user enables Live monitor from Settings
- **THEN** the preference is persisted and the foreground monitor begins while the app is visible

#### Scenario: Disclosing ongoing monitoring
- **WHEN** the Live monitor control is presented
- **THEN** it discloses its 30-second network checks, ongoing notification, battery/data use, and
  Android's approximate six-hour background-service limit

#### Scenario: Disabling live monitor
- **WHEN** the user disables Live monitor while no game is running
- **THEN** idle monitoring stops and its ongoing notification is removed

### Requirement: Editable gamification rules
The Settings screen SHALL allow the user to change the gamification rule configuration the
engine already consumes. The daily quest goal, quest mode, and streak grace allowance SHALL be
presented as primary controls. The XP rate, level curve base, and per-rarity achievement XP
awards SHALL be presented separately as advanced controls that are not shown by default.

#### Scenario: Changing the daily quest goal
- **WHEN** the user changes the daily quest goal and confirms
- **THEN** the new value is persisted and subsequent quest evaluation uses it

#### Scenario: Changing the quest mode
- **WHEN** the user changes the quest mode between counting any game and counting goal games only
- **THEN** the new mode is persisted and subsequent quest evaluation uses it

#### Scenario: Advanced controls hidden by default
- **WHEN** the Settings screen is first shown
- **THEN** the XP rate, level base, and per-tier achievement XP controls are not visible until
  the user expands the advanced section

#### Scenario: Rejecting a degenerate value
- **WHEN** the user enters a rule value the engine cannot meaningfully use, such as a
  non-positive level base
- **THEN** the value is not persisted and the screen indicates why

### Requirement: Rule changes disclose their retroactive effect
Because derived gamification values are recomputed from raw inputs under the current
configuration, changing any rule re-evaluates the player's entire recorded history. The system
SHALL therefore require explicit confirmation before persisting a rule change, and the
confirmation SHALL state the concrete effect on the player's existing progress rather than a
generic warning.

#### Scenario: Confirming a primary rule change
- **WHEN** the user changes the daily quest goal, quest mode, or streak grace and attempts to save
- **THEN** a confirmation is presented stating that past days will be re-evaluated, including
  the resulting change to the player's current and longest streaks, and the change is persisted
  only if the user confirms

#### Scenario: Confirming an advanced rule change
- **WHEN** the user changes the XP rate, level base, or a per-tier achievement XP award and
  attempts to save
- **THEN** a confirmation is presented stating that the player's total XP and level will be
  recalculated, including the resulting level, and the change is persisted only if the user
  confirms

#### Scenario: Declining a rule change
- **WHEN** the user declines the confirmation
- **THEN** no value is persisted and no recompute occurs

### Requirement: Rule changes take effect immediately
When a rule change is persisted, the system SHALL recompute and persist the derived
gamification values without waiting for the next scheduled sync, so no screen displays a level,
quest status, or streak derived from the superseded configuration.

#### Scenario: Progress reflects a saved rule change
- **WHEN** a rule change is confirmed and persisted
- **THEN** the player's XP, level, per-day quest results, and streaks are recomputed under the
  new configuration before the user next views them

#### Scenario: No stale progress pending a sync
- **WHEN** a rule change has been persisted and no sync has run since
- **THEN** the Home screen reflects the recomputed values rather than values derived from the
  previous configuration

### Requirement: Longest streak is never lowered by a recompute
The persisted longest streak SHALL be a high-water mark: once a streak length has been
achieved, no subsequent recompute SHALL reduce the stored value, regardless of the
configuration that recompute runs under. "Longest streak" therefore means the longest ever
achieved, not the longest achievable under the current rules.

#### Scenario: Stricter rules do not erase a record
- **WHEN** the user raises the daily quest goal so that past days no longer qualify, and a
  recompute runs
- **THEN** the stored longest streak retains its previous value rather than dropping to the
  length recomputed under the stricter rule

#### Scenario: A genuinely longer streak still raises the record
- **WHEN** a recompute produces a streak longer than the stored longest streak
- **THEN** the stored longest streak is raised to the new value

#### Scenario: Current streak still reflects current rules
- **WHEN** a rule change causes the current streak to be recomputed to a lower value
- **THEN** the current streak reflects that lower value, and only the longest streak is
  protected from being lowered

### Requirement: Data section
Settings SHALL present history import and reset separately from rule configuration. Its import control SHALL reflect the shared operation's baseline readiness, pending work, and completion state.

#### Scenario: Import presented in Settings
- **WHEN** the Settings screen is shown
- **THEN** the Steam history import control is presented there, retaining the confirmation and
  one-time behavior already specified for that control

#### Scenario: Import not presented on Home
- **WHEN** the Home screen is shown
- **THEN** it does not present the Steam history import or its reset

#### Scenario: Confirmed baseline needed
- **WHEN** the user opens Settings without a confirmed baseline for an unimported account
- **THEN** Settings explains the prerequisite and offers access to library-sync recovery

#### Scenario: Import or recomputation pending
- **WHEN** an admitted request is pending or a committed import still needs recomputation
- **THEN** Settings shows the pending state and available recovery without offering a second crediting import

### Requirement: Diagnostics section
The Settings screen SHALL provide access to a diagnostics view listing recent sync runs, with each
run inspectable to see what it did and how it ended, and SHALL present request counters for the
last 24 hours, 30 days, and 365 days, split into successful and unsuccessful requests with a
per-API-route breakdown. The view SHALL render from stored records without a network call, and
SHALL NOT display credential values in any form.

#### Scenario: Opening diagnostics
- **WHEN** the user activates the diagnostics control in Settings
- **THEN** a view listing recent sync runs is shown, most recent first

#### Scenario: Inspecting a run
- **WHEN** the user selects a recorded run
- **THEN** its trigger, duration, request count, work performed, and outcome are shown

#### Scenario: Diagnostics render offline
- **WHEN** the diagnostics view is opened without network
- **THEN** it displays stored records and never blocks on a network call

#### Scenario: No records yet
- **WHEN** the diagnostics view is opened before any run has been recorded
- **THEN** it presents an empty state rather than an error or a blank screen

#### Scenario: Credentials absent from diagnostics
- **WHEN** any diagnostics view or record detail is displayed
- **THEN** no Steam API key or credential value appears, in masked form or otherwise

#### Scenario: Request counters shown
- **WHEN** the diagnostics view is opened
- **THEN** it presents the total requests for the last 24 hours, 30 days, and 365 days, each
  split into successful and unsuccessful counts

#### Scenario: Endpoint breakdown shown
- **WHEN** the user views the request counters
- **THEN** the requests of the selected window are broken down per API route, with successful and
  unsuccessful counts per route

#### Scenario: Counter window selection
- **WHEN** the user changes the counter window selector
- **THEN** the endpoint breakdown recomputes for the chosen window — 24 hours, 30 days, or 365
  days

#### Scenario: Counters empty state
- **WHEN** the diagnostics view is opened before any request has been counted
- **THEN** the counters section presents a neutral empty state rather than an error or a blank
  area

### Requirement: Data & Backup section

Storage & backups SHALL offer a focused Backups & snapshots page separate from history import. The page SHALL provide destination controls and backup status, the automatic-backup toggle, adjustable retention and interval, available backups with their actions, and manual Export backup and Import backup.

#### Scenario: Data & Backup section shown

- **WHEN** the player opens Settings → Storage & backups → Backups & snapshots
- **THEN** the page shows the selected folder's display name when configured, the automatic-backup toggle, retention count, interval, backup list, and manual export and import actions
- **AND** the page offers the appropriate action to choose, change, or reconnect the backup folder

#### Scenario: Manual actions independent of the toggle

- **WHEN** automatic backups are disabled, paused, or have no authorized folder
- **THEN** the manual Export backup and Import backup actions remain visible and usable
- **AND** readable backups already available to the app retain their actions

#### Scenario: Adjusting retention count

- **WHEN** the player changes the backup retention count and confirms
- **THEN** the new count is persisted and used the next time retention runs after a verified automatic write

#### Scenario: Adjusting snapshot interval

- **WHEN** the player changes the automatic backup interval and confirms
- **THEN** the new interval is persisted and used the next time a successful Steam library sync evaluates whether a backup is due

#### Scenario: Automatic backups need a folder

- **WHEN** automatic backups are enabled but folder access is missing or has been revoked
- **THEN** the page explains that automatic writes are paused and offers the relevant folder picker action
- **AND** the page distinguishes available private snapshots from shared backup files

#### Scenario: Background backup result is visible

- **WHEN** the player views or returns to Backups & snapshots after automatic backup work
- **THEN** the page reflects newly available backups and shows the active folder's last verified write time when known
- **AND** it displays any current storage or cleanup problem with an actionable next step, even after process restart

#### Scenario: Migration is in progress or interrupted

- **WHEN** private snapshots are being copied or a migration still needs attention
- **THEN** the page shows the copy state and any action needed to resume it
- **AND** the player's remaining readable private snapshots stay accessible

#### Scenario: Sharing or deleting a backup requires a selection

- **WHEN** the page shows one or more available backups
- **THEN** it offers Share backup for the newest available backup and Share backup, Restore, and confirmed Delete for each available entry
- **AND** beginning a share presents the selected file and the personal-data disclosure before opening the Sharesheet
- **AND** an unavailable file or destination results in an actionable message

#### Scenario: Finding backup settings with search

- **WHEN** the player searches Settings for the backup folder or backup sharing controls
- **THEN** results reflect the controls' availability and open the matching control on Backups & snapshots
- **AND** search uses localized control labels and synonyms without revealing saved folder paths or backup filenames

### Requirement: Offline Steam assets settings section
The Settings screen SHALL provide an "Offline Steam assets" section separate from the Steam sync
controls. It SHALL describe the manual offline-storage behavior, show the currently stored asset
count and bytes, and provide an action to start a download when the local library has assets to
inventory.

#### Scenario: Offline assets section is shown
- **WHEN** the user opens Settings
- **THEN** a dedicated Offline Steam assets section is shown separately from `Sync now` and full achievement refresh

#### Scenario: No local asset inventory exists
- **WHEN** no locally synced profile, game, artwork, or achievement image can be inventoried
- **THEN** the download action is unavailable
- **AND** the section explains that the user must sync a Steam library first

#### Scenario: Stored assets exist
- **WHEN** one or more valid durable Steam assets are stored
- **THEN** the section shows their item count and total storage size

### Requirement: Asset download mode choice
Activating the offline asset action SHALL present a choice between downloading missing assets and
refreshing all assets, with concise copy explaining that refresh-all re-downloads existing files.

#### Scenario: User opens the download choice
- **WHEN** the user activates the asset download action
- **THEN** the UI offers `Download missing assets` and `Refresh all assets` before enqueueing work

#### Scenario: User chooses missing assets
- **WHEN** the user confirms `Download missing assets`
- **THEN** the dedicated worker is enqueued in `DOWNLOAD_MISSING` mode

#### Scenario: User chooses refresh all
- **WHEN** the user confirms `Refresh all assets`
- **THEN** the dedicated worker is enqueued in `REFRESH_ALL` mode

#### Scenario: User dismisses the choice
- **WHEN** the user dismisses the mode choice without confirming
- **THEN** no asset work is enqueued

### Requirement: Dedicated asset progress presentation
While the asset job is active, the Offline Steam assets section SHALL show its own state and
progress bar without replacing, disabling, or visually merging with Steam sync state. The active
presentation SHALL also offer a stop action.

#### Scenario: Asset job is queued
- **WHEN** the asset job is waiting for constraints or preparing its inventory
- **THEN** the section shows a queued or preparing state independently of Steam sync

#### Scenario: Asset job reports determinate progress
- **WHEN** the worker reports a positive total
- **THEN** the section shows a dedicated progress bar and processed-versus-total counts

#### Scenario: Asset download and Steam sync overlap
- **WHEN** Steam sync and asset download are active at the same time
- **THEN** each operation shows its own state and remains independently controlled

#### Scenario: User stops the asset download
- **WHEN** the user activates the stop control while asset work is enqueued or running
- **THEN** only the asset download is cancelled
- **AND** Steam sync state is unaffected

#### Scenario: Asset download reaches a terminal state
- **WHEN** the job completes, is cancelled, or fails before processing its inventory
- **THEN** the progress presentation resolves and the download action becomes available again
- **AND** any available completion or failure summary remains visible

### Requirement: Removed shared games section
Settings SHALL list the family-shared games the player has removed and SHALL allow a removal to be
reversed. The section SHALL be absent when nothing has been removed.

#### Scenario: Viewing removed games
- **WHEN** the player has removed one or more family-shared games and opens Settings
- **THEN** those games are listed by name

#### Scenario: Reversing a removal
- **WHEN** the player reverses a removal
- **THEN** the game is restored as a Family Shared tracked game, appears in Library and collection
  add-game choices, and leaves the list

#### Scenario: Nothing removed
- **WHEN** no family-shared game has been removed
- **THEN** the section is not shown

#### Scenario: Removals survive a restart
- **WHEN** the app is restarted after a removal
- **THEN** the removal is still in effect and the game remains listed

### Requirement: Manual Family Shared import and Steam-data probe
Settings SHALL accept a Steam Store URL or numeric app id, safely determine whether the configured
account owns the title, import an eligible unowned game as Family Shared, and report whether Steam
returns per-player achievement data. The result SHALL distinguish unavailable data from returned
data and SHALL NOT claim that Steam supplied borrowed-game playtime.

#### Scenario: Importing an eligible borrowed game
- **WHEN** the player submits a valid Store URL or app id, `GetOwnedGames` does not contain it, and
  the Steam Store identifies it as a game
- **THEN** it is imported as Family Shared and Settings reports whether player achievements were
  returned

#### Scenario: The title is owned
- **WHEN** `GetOwnedGames` contains the submitted app id
- **THEN** Settings reports that it is owned and does not import a Family Shared row

#### Scenario: Invalid or unsafe input
- **WHEN** the input is invalid, the title is excluded, the Store does not identify it as a game,
  or a required Steam request is unavailable
- **THEN** no game is imported and Settings explains the applicable reason

#### Scenario: Steam has no player data
- **WHEN** the game is imported but `GetPlayerAchievements` returns no usable player data
- **THEN** Settings reports that result without treating it as a failure or inventing playtime

#### Scenario: Import result is prominent
- **WHEN** a manual import check completes
- **THEN** Settings presents an icon-led tonal result card with an explicit outcome headline such
  as game found or game not found, and does not rely on color alone

### Requirement: Hidden games section
Settings SHALL provide a section listing every hidden game, from which any can be unhidden
individually or all together, and from which non-game library items can be reviewed and hidden in
bulk.

#### Scenario: Listing hidden games
- **WHEN** games are hidden and the player opens the section
- **THEN** each is named, with when it was hidden

#### Scenario: Unhiding from Settings
- **WHEN** the player unhides a game from the section
- **THEN** it returns to every surface, and the resulting XP and level change is disclosed as for
  any other change with a retroactive effect

#### Scenario: Nothing hidden
- **WHEN** no game is hidden
- **THEN** the section says so rather than presenting an empty list without explanation

#### Scenario: Reviewing non-game items
- **WHEN** the library contains items the store reports as non-games and none are hidden yet
- **THEN** the section offers to review them, naming each

#### Scenario: Bulk hide confirmed from Settings
- **WHEN** the player confirms the reviewed non-game items
- **THEN** they are hidden together and appear in the hidden list

#### Scenario: Section is always reachable
- **WHEN** every game in the library has been hidden
- **THEN** the section is still reachable and still lists them

### Requirement: Cloud presence section
The Settings destination SHALL present a cloud presence section that lets the user configure an
endpoint and credential, shows whether the configuration is active and when it was last read
successfully, and lets the user remove it.

The section SHALL disclose that cloud presence adds a record of when play happened and that the
app functions fully without it, so enabling it reads as an addition rather than a repair of
something broken.

#### Scenario: Not configured
- **WHEN** the section is shown with nothing configured
- **THEN** it offers configuration and states what the feature adds
- **AND** it presents no error and no failed state

#### Scenario: Configuration is verified before it is accepted
- **WHEN** the user submits an endpoint and credential
- **THEN** the values are checked against the endpoint before being stored
- **AND** values that fail verification are not stored

#### Scenario: Account mismatch is refused with a stated cause
- **WHEN** verification succeeds but the endpoint reports a different Steam account than the one
  configured
- **THEN** the configuration is not stored
- **AND** the section states that the endpoint is polling a different account and which one the app
  expects

#### Scenario: Configured and healthy
- **WHEN** the section is shown while configured and a read has succeeded
- **THEN** it shows the active endpoint, a masked credential, and when the last successful read
  occurred

#### Scenario: Configured but failing
- **WHEN** reads have been failing
- **THEN** the section states that, and when the last successful read occurred, rather than
  presenting the configuration as healthy

#### Scenario: Removing the configuration
- **WHEN** the user removes the configuration
- **THEN** the stored credential is destroyed and the section returns to its unconfigured state
- **AND** no recorded play is removed, because this phase records none

### Requirement: Re-file history action

The cloud presence section SHALL offer a one-time action to re-file already-recorded play against a user-confirmed historical range and, separately within that confirmation, offer to date eligible pre-Backlogium owned-game play already counted by the opt-in Steam-history import. It SHALL offer exact reversal once completed. Before starting, it SHALL show the earliest retained observation or clearly say none is available, let the user explicitly choose a valid start date up to the present, and show the effective range that will be acquired. A recent-31-days default SHALL match the existing re-file's start when the user accepts it without choosing a different date. A custom start date SHALL be in the past, SHALL not precede the earliest retained observation's calendar date in the user's timezone, and SHALL not be after the current date. An unavailable or stale bound SHALL be refreshed or rejected before acquisition rather than silently clamped to an undisclosed date.

When the player opts to date pre-Backlogium imported play, Settings SHALL ask them to explicitly confirm a pre-data cutoff date/time, distinct from the selected cloud start date, with timezone and exact effective instant visible. The cutoff SHALL be after the effective start and no later than the fixed end; Settings SHALL not infer a first-sync timestamp from the first recorded session. The player MAY decline the imported-play transfer while still re-dating existing sessions. If the separate Steam-history import was never performed, Settings SHALL not claim that cloud presence can create owned-game minutes. The action SHALL state plainly what it changes and what it does not: dates, daily quests and streaks may change; an opted-in imported-play transfer moves *already-counted* minutes from imported to tracked/dated sessions, but experience, levels, the combined credited minutes, and each game's Steam total do not change. It SHALL say that the poller does not prove every minute of old Steam history or precise Steam accounting at each time. During acquisition, Settings SHALL show the selected range/cutoff, fixed end, completed pages/transitions, and whether a bounded batch needs explicit continuation. Completion SHALL show both the actual covered range and the counts of sessions/dates affected, minutes newly dated and minutes left imported; a completed zero-change re-file SHALL still show its range. While a completed re-file is applied, the section SHALL show its saved range/cutoff and require reversal before applying another or resetting the separate Steam-history import.

Stating the limit is load-bearing rather than polite. The natural expectation of an action that recovers a month of more accurate history is that progression improves, and it will not — only its placement in time and its tracked/imported classification do. An action that lets that expectation stand would read as broken when it worked correctly.

#### Scenario: Offered while configured

- **WHEN** the cloud section is shown while configured and the action has not been run
- **THEN** the action is offered, with its effect, limit, available beginning, selected range and optional imported-play transfer explained

#### Scenario: Not offered while unconfigured

- **WHEN** no cloud endpoint is configured
- **THEN** the action is not offered

#### Scenario: Default and custom start choices
- **WHEN** a user confirms the untouched recent-31-days choice
- **THEN** acquisition uses the same rolling recent-window beginning as today's re-file
- **WHEN** the user instead selects a valid earlier calendar date
- **THEN** the confirmation shows that date and the effective time boundary, including the earliest retained observation if it truncates the selected date

#### Scenario: Invalid or unavailable start
- **WHEN** the selected start is in the future, is not a past date for a custom choice, precedes the earliest retained observation's local date, or the available beginning is unknown
- **THEN** the action does not start and Settings explains the constraint or lookup failure

#### Scenario: Pre-data cutoff is explicitly chosen
- **WHEN** an imported Steam-history balance exists and the player chooses to date part of it
- **THEN** Settings requires confirmation of a cutoff within the chosen range and shows the exact time/zone before starting
- **AND** it explains that the cutoff is the player's estimate of when Backlogium began recording, not a detected first-sync timestamp

#### Scenario: Player only wants date correction
- **WHEN** the player does not choose pre-data dating, or has no Steam-history import
- **THEN** the selected range may still re-date existing sessions without creating new owned-game minutes from the poller

#### Scenario: Completed state

- **WHEN** the action has completed
- **THEN** the section reflects that it has run, shows its effective applied range and optional pre-data cutoff, and offers its reversal instead

#### Scenario: The limit is stated before it runs

- **WHEN** the action is presented
- **THEN** it states that experience, levels and total playtime are unchanged by it

#### Scenario: Outcome reported

- **WHEN** the action completes, even if no session changed
- **THEN** the section reports the selected and actually covered range, how many existing sessions were re-filed, how many imported minutes became dated tracked sessions, how many remain imported, and how many dates were affected

#### Scenario: Partial batch is not completion
- **WHEN** a batch reaches its page or time limit, goes offline, or fails before reaching the fixed end
- **THEN** Settings shows progress and offers an explicit retry or continue action without claiming that the re-file was applied

#### Scenario: Reversal returns the previous attribution

- **WHEN** the user reverses a completed re-filing
- **THEN** original session attribution and transferred imported balances return to their pre-action classification without erasing later ordinary play, and the action is offered again with a new start-date/cutoff choice

#### Scenario: Resetting the Steam-history import while a transfer is applied
- **WHEN** the player requests the separate Steam-history import reset before reversing a cloud pre-data transfer
- **THEN** Settings explains that they must undo the cloud re-file first instead of silently losing or double-counting transferred minutes

#### Scenario: Resuming does not silently select another operation
- **WHEN** an interrupted historical acquisition or apply is resumed
- **THEN** Settings presents the retained range and optional cutoff rather than silently starting a new range or changing the imported-play choice



### Requirement: Disclose original transition-only timing estimates

Historical re-file confirmation SHALL explain that original v1 transition-only logs estimate timing between a game start and the next recorded change without proving uninterrupted polling. Newer logs SHALL continue using their recorded coverage and gap checks.

#### Scenario: Reviewing a historical transfer
- **WHEN** the player reviews an imported-minute historical re-file
- **THEN** the confirmation distinguishes legacy game-change timing estimates from newer coverage checks and retains the per-game imported-balance ceiling

### Requirement: Cloud catch-up frequency can be understood and bounded

While the reader is configured, Settings SHALL offer Automatic as the initial routine cloud catch-up policy, selected when a reader is first verified and no policy has been persisted, a choice of 12-hour, daily, or 48-hour minimum gaps, and an explicit Off / Manual only choice. Automatic SHALL combine a daily background opportunity with play-end opportunities under a shared 12-hour minimum gap. A chosen cadence SHALL use its selected minimum gap across both routine triggers. Off / Manual only SHALL disable those routine triggers without removing the reader or disabling Read now and accuracy-driven placement reads. The section SHALL state the initial Automatic behavior and explain that its cadence choices limit routine phone reads, not the cloud poller's own minute-by-minute observation or the total number of all cloud requests. It SHALL show the last routine attempt and its outcome and the last successful read; a next eligible opportunity SHALL appear only for an enabled cadence when determinable and SHALL NOT be described as a guaranteed execution time.

#### Scenario: First verified reader
- **WHEN** a reader is first verified and no routine policy has been persisted
- **THEN** Automatic is selected and the meaning of its routine catch-up is available in Settings

#### Scenario: Existing reader upgraded without a policy
- **WHEN** an app starts or upgrades with an already verified reader that has no persisted routine policy
- **THEN** Automatic is initialized without requiring the player to verify the reader again
- **AND** the initial verification-order watermark is seeded for routine admission
- **AND** existing cloud read and ingest positions are preserved

#### Scenario: Replacing a verified reader
- **WHEN** the configured reader is replaced by an endpoint successfully verified for the active Steam account
- **THEN** the selected cadence and shared minimum-gap cooldown are preserved
- **AND** routine work is scheduled for the replacement only when that existing cooldown allows it

#### Scenario: Choosing a slower cadence
- **WHEN** the player selects daily or 48 hours
- **THEN** that minimum gap is persisted for routine background and play-end reads and the displayed eligibility reflects it

#### Scenario: Connected reader used manually only
- **WHEN** the player selects Off / Manual only for a configured reader
- **THEN** Settings keeps the reader connected and Read now available, indicates that routine background and play-end catch-up are off, and does not show a next routine eligibility time

#### Scenario: Manual-only choice survives restart and replacement
- **WHEN** the player restarts the app or successfully replaces the reader for the same Steam account after choosing Off / Manual only
- **THEN** that choice remains selected rather than being interpreted as a missing policy and reset to Automatic

#### Scenario: Re-enable a cadence
- **WHEN** the player switches from Off / Manual only to an enabled cadence
- **THEN** the chosen cadence is displayed without promising an immediate read or resetting the last admitted attempt

#### Scenario: Existing placement needs a read
- **WHEN** the player selects a slower routine cadence
- **THEN** Settings explains that a Steam sync may still read cloud evidence to place delayed play accurately

#### Scenario: Routine read is partial or failed
- **WHEN** an attempt stops before reaching the end of unread history or fails
- **THEN** Settings reports partial progress or failure without describing the reader as caught up

#### Scenario: Unconfigured or offline
- **WHEN** no cloud reader is configured
- **THEN** no routine frequency control or cloud error is shown
- **AND** Settings remains usable offline from local state

### Requirement: Achievement watching and unlock alerts are independently configurable
Settings SHALL expose watch enablement, a 60-second default/30-second alternative, and independent unlock-alert enablement. Watching SHALL require the separate opted-in live monitor. Disabling alerts SHALL retain achievement persistence; disabling watching SHALL cancel its traffic. Settings SHALL explain best-effort monitoring and slower failure backoff.

#### Scenario: Watch enabled without live monitor
- **WHEN** the watch preference is enabled but live monitoring is off
- **THEN** no watch requests are scheduled and the prerequisite is explained

#### Scenario: Alert opt-out
- **WHEN** the player disables unlock alerts while leaving watching enabled
- **THEN** new achievement observations persist without feedback

#### Scenario: Cadence selection
- **WHEN** the player selects thirty seconds
- **THEN** subsequent eligible ticks use that interval without immediate catch-up requests

### Requirement: Full achievement refresh explains its scope
Settings SHALL explain that full achievement refresh reconciles eligible played and family-shared games, while unplayed owned games load their achievement lists when opened. It SHALL NOT imply that refresh downloads every untouched library game's catalogue. Achievement browsing SHALL remain available with the live monitor, watch, or unlock alerts disabled.

#### Scenario: Large unplayed backlog
- **WHEN** Settings offers full achievement refresh to a player with unplayed owned games
- **THEN** its explanation makes the eligible-game scope and on-demand browsing clear

#### Scenario: Monitoring disabled
- **WHEN** the user disables Live monitor and opens an unplayed game's detail
- **THEN** catalogue browsing remains available without enabling monitoring or alerts

### Requirement: Progress alert preferences are independent
Settings SHALL provide independent preferences for new games, broken streaks, daily quota, completed games, and yesterday's recap. New categories SHALL default off. Existing shared-admission delivery SHALL retain its default and have a separate control alongside new owned-game alerts.

#### Scenario: Toggle a category
- **WHEN** the player disables the daily quota category
- **THEN** other progress categories and the existing achievement-watch settings keep their independent values

#### Scenario: Permission or vibration unavailable
- **WHEN** Android denies notifications or the selected channel has vibration disabled
- **THEN** Settings describes the current state and offers the applicable system settings action

#### Scenario: Upgrading with existing shared-admission alerts
- **WHEN** the player upgrades from a version with the Family Shared notification channel
- **THEN** the channel keeps its existing system settings and owned-game alerts start off

### Requirement: Sync cards show their own progress and results
Settings SHALL render Steam sync and achievement refresh progress in their respective operation rows or cards. In-flight and terminal summaries SHALL refer to the associated operation and provide relevant existing recovery actions.

#### Scenario: Steam and achievements overlap
- **WHEN** one Steam poll and one eligible achievement refresh are pending
- **THEN** each card shows its own phase and outcomes and only applicable actions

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
