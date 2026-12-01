# Spec Delta

## ADDED Requirements

### Requirement: Game Detail condenses the summary and actions
Game Detail SHALL put the formatted Steam concurrent player count and a person icon in a legible capsule at the bottom-right of the banner when a count is available. It SHALL group View on Steam and Hide this game in a visually emphasized shared action row and present game information and genre tags with compact spacing.

#### Scenario: Player count and artwork availability
- **WHEN** Steam returns a count, including a valid zero
- **THEN** the capsule displays that count and has an accessible label identifying what it measures, even with missing art
- **AND** an unavailable count has no numeric value and does not appear as a separate player-count row

#### Scenario: Summary actions at enlarged text
- **WHEN** the player opens either detail presentation and uses enlarged text
- **THEN** both Steam and hide actions remain visible, legible, and tappable, with the existing hide confirmation and safeguards reachable

#### Scenario: Imported play and rarity standing
- **WHEN** the game has imported playtime or a supported rarity standing
- **THEN** redundant import status is absent below Steam lifetime and the tracked/imported distinction remains accessible from the summary
- **AND** rarity placement uses short wording that retains its upper-bound meaning and population caveat

### Requirement: Home identifies the player's personal-best streak
Home SHALL present the longest streak at the trailing side of the current streak row when space permits, and emphasize a positive current streak that equals the longest streak.

#### Scenario: Current streak is the positive personal best
- **WHEN** the player's current streak is greater than zero and equals their longest streak
- **THEN** the card identifies the personal best in text or equivalent accessible semantics

#### Scenario: Streak values differ or text needs room
- **WHEN** current and longest differ, neither is positive, or large text requires wrapping
- **THEN** both values remain legible and the personal-best treatment only appears when its condition holds

### Requirement: History shows a concise day and game summary
History SHALL put Total Gametime under each date, with the stored Focus amount in plain language and the authoritative quest outcome. The day and game summaries SHALL use visible canonical dated activity and expose exact amounts, unavailable values, and meaningful differences via an accessible details action.

#### Scenario: A collapsed day has stored and visible activity
- **WHEN** History shows a collapsed day with visible play and a stored outcome
- **THEN** it shows the visible total once as Total Gametime and the stored Focus amount once, and keeps stored daily credit and reconciliation in day details

#### Scenario: A progress-only or empty date
- **WHEN** the selected date has stored progress without visible game allocations, or has no recorded activity
- **THEN** History distinguishes available credit from unavailable allocation and describes an empty date without inventing a game, measured time, or quest outcome

#### Scenario: Games contributed known portions of the daily total
- **WHEN** a day has a positive visible total and a game is displayed within it
- **THEN** a bar above the game card spans the game content area outside the timeline gutter and represents that game's visible dated share of the day
- **AND** the bar has an accessible equivalent, unknown or zero totals omit misleading proportions, and the timeline gutter does not imply elapsed time

#### Scenario: A long game name or measured session
- **WHEN** an expanded day contains a long game title and a mix of sessions and estimates
- **THEN** the game title is visually constrained with its full name available to assistive technology, duration appears directly below it, and Game details opens the correct eligible game
- **AND** compact breakdown rows retain separately readable approximate starts, recorded durations, open state, and accessible estimate or cloud actions beside their amounts

#### Scenario: A funded timed share has a known host session
- **WHEN** a timed share and its host session belong to the same displayed date
- **THEN** the breakdown presents the credited share with that session and counts it once
- **AND** a share credited to another date retains its credited date and does not fabricate a local start or change that day's total

### Requirement: History can find an exact local date
History SHALL label earlier activity Previous days and offer a dedicated, accessible date finder using local calendar dates. Finding a date SHALL preserve the bounded History view and its valid expansion state.

#### Scenario: Selected date is already loaded
- **WHEN** the player selects an existing date from the current History window
- **THEN** History jumps to that day and makes its details reachable

#### Scenario: Selected date is outside the loaded window
- **WHEN** the player selects an older date outside the loaded window
- **THEN** History presents that date using a bounded local read, preserving the previous History position for return

#### Scenario: Selected date has no activity
- **WHEN** the exact date has no recorded activity
- **THEN** History identifies the selected date and shows an empty result

### Requirement: Top-level destinations use an inset floating navigation bar
The five top-level destinations SHALL use a floating capsule with a translucent glass treatment, backdrop blur where supported within practical rendering cost, and a legible tonal fallback. The bar SHALL communicate the selected destination, provide accessible actions, and let content pass beneath it while leaving the last interactive item fully reachable.

#### Scenario: Rendering and navigation modes vary
- **WHEN** the player uses either theme, gesture or three-button navigation, a narrow display, or large text
- **THEN** the bar and system navigation remain visually separate, labels and touch targets are accessible, and the final content can scroll fully clear of the bar

#### Scenario: Going into a pushed destination and returning
- **WHEN** a player opens or closes a pushed route from any tab
- **THEN** existing route visibility and tab restoration behavior are applied without stale or doubled bottom padding

## MODIFIED Requirements

### Requirement: Achievement sorting
The game detail screen SHALL let the user sort achievements by date achieved or by rarity independently of its All, Unlocked, or Locked filter. All SHALL render one sorted list without an unlocked-first partition. Date order SHALL default to newest first. Rarity order SHALL use the current global unlock percentage, default to rarest first, and SHALL NOT use the earned snapshot as a substitute sorting key. The sort icon SHALL act as a direction control aligned with Date Achieved and Current Rarity and expose the current direction and the reverse action accessibly. Unknown keys SHALL come last in either direction. Equal or unknown keys SHALL have deterministic display-name and achievement-identity ties. Sort key, direction, and filter SHALL survive recreation within the same visit and reset on a new detail visit.

#### Scenario: Default order
- **WHEN** the game detail screen is opened for a new visit
- **THEN** All is selected and achievements are ordered by date achieved, most recent first, with unknown dates last

#### Scenario: Sorting by rarity
- **WHEN** the user selects rarity as a new sort key or restores its default direction
- **THEN** visible achievements are ordered by current global percentage from rarest to most common, with unknown percentages last

#### Scenario: Locked achievements participate in the mixed order
- **WHEN** All is selected and a locked achievement has a lower current global percentage than an unlocked achievement
- **THEN** the locked achievement appears first under rarity sorting without a separate unlocked partition

#### Scenario: Locked achievements grouped last
- **WHEN** date sorting encounters locked achievements without known unlock dates
- **THEN** those rows follow dated rows because unknown dates sort last, not because unlock state defines a partition
- **AND** the former unlocked-first behavior in rarity sorting is superseded by the single mixed current-percentage order

#### Scenario: Sort not persisted
- **WHEN** the user leaves the detail visit and returns for a new visit
- **THEN** Date Achieved, newest first, and the All filter are applied again

#### Scenario: Filter does not alter sort
- **WHEN** the user changes between All, Unlocked, and Locked
- **THEN** the selected key and direction are preserved and applied to the filtered rows

#### Scenario: Reversing sort direction
- **WHEN** the player activates the sort direction control on either sort key
- **THEN** the list reverses the order of known values for that key and announces the resulting direction
- **AND** the filter, order of ties, and placement of unknown values are preserved

### Requirement: Game detail exposes a favorite heart
Every tracked-game detail entry point SHALL offer an icon-only favorite heart at the trailing edge of the game-title row. The heart SHALL be outlined for an unfavorited game and colored and filled for a committed favorite. It SHALL identify the action as Add to favorites or Remove from favorites, prevent conflicting repeated writes while pending, and preserve the prior state with visible retry feedback on failure. It SHALL remain usable offline and at large font scale.

#### Scenario: Detail opened from different surfaces
- **WHEN** the same game is opened from Library, Home, or a collection
- **THEN** each detail presentation shows the same favorite state and toggle behavior

#### Scenario: Preference write fails
- **WHEN** toggling a favorite fails
- **THEN** the heart retains the last committed state and an inline message or snackbar offers a retry

#### Scenario: Commit succeeds
- **WHEN** the favorite preference changes successfully
- **THEN** the heart shows and announces the committed state immediately without a separate success row
- **AND** a brief pop plays when motion is enabled, with the same final state available without animation

### Requirement: Derived collections in the Home collections section
The Home screen SHALL present derived collections as a group beneath the custom collections,
separated by a horizontal dashed rule and always last in the section. Each SHALL show its name and a compact membership caption and SHALL expose the full membership count and rule through the Smart Collection card and member list. They SHALL carry no accent, no mode banner, and no reordering gesture,
and the custom collections' existing drag-to-reorder behaviour SHALL be unchanged.

#### Scenario: Grouped below the custom cards
- **WHEN** Home is shown with both kinds present
- **THEN** the derived group appears below the custom cards, after a dashed rule, and which is which
  is unambiguous

#### Scenario: No reordering affordance
- **WHEN** the player presses and holds a derived collection card on Home
- **THEN** it is not picked up, and the custom cards' reordering is unaffected

#### Scenario: Opening one from Home
- **WHEN** the player taps a derived collection card on Home
- **THEN** the same read-only list the Collections screen opens is shown

### Requirement: Derived collection presentation
Each Smart Collection SHALL present its name, count, and membership criteria, including thresholds. Its compact card SHALL expose the count accessibly and follow the overflow and read-only treatment in smart-collections. Full membership rules SHALL be obtainable directly from the collection. Smart Collections SHALL NOT present a deadline countdown, queue sequencing, or a collection-level goal banner.

#### Scenario: Rule readable alongside the list
- **WHEN** a derived collection is presented
- **THEN** its full rule and thresholds are readable from the card or its member view

#### Scenario: Member count shown
- **WHEN** a derived collection has members
- **THEN** the full count is available in card semantics and the member view, and the card shows visual overflow only when members do not fit

#### Scenario: Completion basis disclosed
- **WHEN** the completed-games collection is viewed
- **THEN** each member indicates whether achievements or playtime determined it

#### Scenario: Missing data explained
- **WHEN** a derived collection depends on HowLongToBeat lengths and games are absent for want of
  them
- **THEN** the screen conveys that games without a length cannot appear, rather than implying none
  qualify

### Requirement: History explains session measurement
History SHALL provide concise contextual help through a labeled question-mark button at the trailing edge of the History title. The help SHALL explain that session starts are approximate and tracked session minutes can differ from Steam lifetime-counter changes.

#### Scenario: Requesting measurement help
- **WHEN** the player opens the History measurement explanation
- **THEN** the app explains the poll-quantized start time and tracked-minute semantics without implying data loss or an exact start-end interval

#### Scenario: Scanning the screen heading
- **WHEN** History opens
- **THEN** the help button takes the place of the persistent explanation below the title and opens the explanation on activation

### Requirement: History offers a focused Cloud activity explanation when relevant

While the cloud reader is configured, History SHALL offer a compact Cloud activity entry even if the loaded History window contains no play or no cloud contribution. The detail SHALL label its scope as the currently loaded History window, not all past activity. It SHALL explain reader success, observation freshness where known, and any partial or unknown coverage at or directly from the top of that screen. It SHALL list sessions actually recovered or timed using cloud evidence, omit empty contribution groups, and explain when the entire window has no cloud-assisted sessions. A session with both facts MAY appear in both groups; localized group counts SHALL correctly distinguish singular from plural contribution facts and SHALL NOT imply that the groups are disjoint session sets. Each item SHALL offer a visible, labeled Show session action. Activating it SHALL expand and visibly reveal and highlight its specific day, game, and session in History, including an earlier day after Today has expanded; if the item is no longer in the loaded window, History SHALL give a clear non-silent fallback rather than appear to jump to an unrelated row. The detail SHALL use local stored contribution evidence to render offline, avoid presenting missing observations as proof of no play, and leave raw per-interval comparison in Diagnostics. Hidden games SHALL be excluded from its counts, names, and links.

#### Scenario: Relevant history has contributions
- **WHEN** the visible History period contains one or more visible sessions with proven cloud contributions
- **THEN** a quiet Cloud activity entry and a detail explaining those contributions are available

#### Scenario: No contribution in the visible period
- **WHEN** the reader is configured and the loaded History window has no eligible session with a recorded cloud contribution, including an otherwise empty History
- **THEN** the Cloud activity entry remains reachable and the detail explains that no cloud-assisted session is present in the loaded window while still showing stored reader status and its limits

#### Scenario: Loaded window is widened
- **WHEN** the player loads older History days and opens Cloud activity
- **THEN** its scope and contribution groups reflect the currently loaded window without implying that older, unloaded play has been checked

#### Scenario: Open an older contributed session
- **WHEN** the player selects an activity item for an earlier day while Today or other earlier days are expanded
- **THEN** History reveals the exact session visibly rather than stopping on a section heading or a preceding day

#### Scenario: Selected session no longer appears
- **WHEN** an activity item becomes unavailable in the loaded History window before its target is revealed
- **THEN** History gives an understandable fallback and does not silently clear the requested jump

#### Scenario: One contribution fact in a group
- **WHEN** a group contains exactly one contribution fact
- **THEN** its localized count uses singular wording and still explains any overlap between groups

#### Scenario: Detail has no network
- **WHEN** the player opens Cloud activity offline
- **THEN** the affected sessions and stored read status remain readable without waiting for a network request

#### Scenario: Detail is loading or uses larger text
- **WHEN** the detail is loading or the player uses larger system text or a screen reader
- **THEN** a Back action remains available, progress is presented in context, and group labels and session actions remain legible and operable

#### Scenario: Partial evidence
- **WHEN** the available observation window is incomplete or its coverage is unknown
- **THEN** the detail describes that limit rather than claiming continuous coverage or zero play

#### Scenario: Hidden game contributes
- **WHEN** a hidden game's session has cloud contribution provenance
- **THEN** the game's identity and contribution are omitted from Cloud activity and its visible counts

#### Scenario: Reader has failed since its last success
- **WHEN** a recent reader attempt failed after a prior success
- **THEN** the detail preserves the last known contributions, distinguishes the failed attempt from the prior success, and does not present either as a live poller-health guarantee

#### Scenario: Observation ages while detail stays open
- **WHEN** the newest known observation becomes stale while Cloud activity remains on screen or the app resumes
- **THEN** its freshness warning reflects the current time without requiring another reader request

#### Scenario: Many contributions of one kind
- **WHEN** the loaded window has many timing contributions and no recovery contributions
- **THEN** reader status is reachable near the top, the empty recovery group is absent, and each timing item offers a visible Show session action
- **AND** the destination highlights the exact row with an understandable static treatment when reduced motion applies

### Requirement: Estimated activity is visible and accessible wherever dated totals are inspected
Every positive multi-day estimated allocation SHALL carry a visible ! indicator in History activity, day summaries, Analytics calendar/chart inspection and relevant game breakdowns. Aggregates mixing timed and estimated play SHALL indicate that they contain estimates. Activating the indicator SHALL explain: "Estimated playtime - X minutes recovered from a cumulative Steam total between [dates] and distributed evenly. Exact session times are unavailable." The explanation SHALL distinguish the window's recovered residual total from the selected day's share, state its allocation zone when relevant, and remain available after restart and backup import. The symbol SHALL have an accessible label and activation target, and copy SHALL be localized with locale-aware dates and amounts. Single-day unknown-time activity SHALL also disclose its derivation, actual credited date, and absent clock boundaries without claiming multi-day distribution. The shared explanation SHALL scroll when necessary and keep its dismissal action reachable. The compact History game header SHALL omit its redundant leading estimate marker while the day total and affected breakdown amounts retain their accessible indicators.

#### Scenario: Mixed day summary
- **WHEN** a day contains timestamped sessions and estimated allocations
- **THEN** its combined total and game breakdown reconcile and expose an accessible estimate explanation

#### Scenario: Inspecting a chart day
- **WHEN** a user selects an estimated date by touch or an accessible alternative
- **THEN** the date's minutes, estimated share and explanation are available without precise chart touch

#### Scenario: Single-day fallback
- **WHEN** 70 minutes were recovered onto one credited date from observations spanning two dates
- **THEN** the explanation names the credited date, describes the unavailable session times, and preserves the separate observation window when relevant

#### Scenario: Multiple explanations at large text
- **WHEN** a player opens an estimate explanation with more entries than fit at enlarged text size
- **THEN** all entries and the dismissal action are reachable by touch and assistive technology

### Requirement: Today's quest expands into an evidence-aware game breakdown
Home SHALL offer an initially collapsed per-game minute breakdown inside Today's quest while preserving the compact collapsed card. The expanded content SHALL lead with a human-readable total, number of games, and compact game rows, with the date secondary. Game rows SHALL use cached artwork or a stable placeholder. An accessible details action SHALL expose exact visible, stored daily, and stored Focus totals when available, plus the reconciliation, inclusion, and unavailable-allocation explanations required by daily-activity-breakdown. It SHALL not change the quest result or imply that recorded session minutes are exact elapsed play.

#### Scenario: Breakdown expanded
- **WHEN** the player expands Today's quest on a multi-game day
- **THEN** each visible game's title and aligned duration appear, with applicable accessible provenance beside its duration
- **AND** the player can open the details action to relate those rows to authoritative quest credit

#### Scenario: No recorded activity
- **WHEN** today's breakdown contains neither visible sessions nor stored credit
- **THEN** Home shows a compact no-recorded-activity state rather than fabricating games

#### Scenario: Per-game allocation unavailable
- **WHEN** stored progress exists without visible dated game activity
- **THEN** the expanded card explains the unavailable allocation and retains the authoritative quest total

#### Scenario: Three games and missing artwork
- **WHEN** the expanded breakdown contains 182, 126, and 7 visible minutes for three games, including one long title and one missing cover
- **THEN** it shows 5h 15m and three games in locale-appropriate form, with stable title and duration placement
- **AND** a row with a valid target is tappable without a repeated game-name action, and the estimate control remains independently operable

#### Scenario: The totals differ
- **WHEN** the visible total and stored daily credit differ or stored Focus credit is positive
- **THEN** the default summary offers a concise indication of relevant details and the details show the exact available values and what they cover

### Requirement: Essential actions have clear feedback
The app SHALL present action feedback near the affected surface or through the existing snackbar host. It SHALL use persistent inline feedback for errors requiring attention and keep active work visible near its action. A committed visible state SHALL provide feedback by itself when it fully explains the outcome. Other completed actions SHALL use concise transient feedback with retry or undo when supported.

#### Scenario: One action reaches multiple observers
- **WHEN** an operation changes both its screen and a global status indicator
- **THEN** the operation has one action-result message, with readable localized copy and no raw endpoint URL

#### Scenario: User returns to an interrupted action
- **WHEN** an actionable persistent error still applies
- **THEN** the affected surface exposes the result and recovery action without relying on a prior transient message

#### Scenario: A committed state is self-explanatory
- **WHEN** a favorite changes successfully and the heart reflects that change
- **THEN** the visible and accessible heart state communicates the result without a dedicated status or a duplicate transient message
