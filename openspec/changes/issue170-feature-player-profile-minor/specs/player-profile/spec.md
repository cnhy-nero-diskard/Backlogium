# Spec Delta

## Purpose

A local, screenshot-friendly player profile, opened from the shell identity header. It brings
together the player's Backlogium progression, recent play, and achievement highlights. The profile
shows units, periods, and freshness, with one action for explanations about its stats.

## ADDED Requirements

### Requirement: Player profile is a pushed destination
The player profile SHALL be a pushed destination shown above the screen it was opened from. System Back SHALL return to that screen with its state intact. The app bottom navigation and the shell profile header SHALL be absent while the profile is shown. The back stack SHALL hold at most one player profile.

#### Scenario: Back returns to the origin
- **WHEN** the player opens the profile from Library and then presses system Back
- **THEN** Library is shown again with its previous scroll position and filters

#### Scenario: Bottom navigation absent
- **WHEN** the profile is shown
- **THEN** the app bottom navigation is not rendered, as on other pushed destinations

#### Scenario: Shell header absent
- **WHEN** the profile is shown
- **THEN** the shell profile header is not rendered above it, and the profile's own hero carries the identity

#### Scenario: Profile not stacked twice
- **WHEN** the player opens a game from the profile and then activates the shell profile header on that game's detail
- **THEN** the app returns to the existing profile instead of adding a second one to the back stack

### Requirement: Profile hero presents identity and Backlogium progression
The profile SHALL open with a hero showing the Steam avatar and persona name, subject to the identity visibility preference. It SHALL also show the Backlogium level with XP progress toward the next level, and the current and longest streak. Any level on the profile SHALL be labelled as the Backlogium level. The profile SHALL NOT show live presence.

#### Scenario: Populated hero
- **WHEN** the profile is shown for a synced, configured account
- **THEN** the hero shows the avatar, persona name, Backlogium level, XP into and needed for the next level, current streak, and longest streak

#### Scenario: No unqualified level
- **WHEN** any part of the profile is shown
- **THEN** every level number is identified as the Backlogium level, and no unlabelled level number appears in visible text or accessibility semantics

#### Scenario: Today not yet counted toward the streak
- **WHEN** today's quest is not yet met
- **THEN** the current streak is worded as an intact streak that today has not yet extended, consistent with Home

#### Scenario: No live presence
- **WHEN** the player is in a game while the profile is shown
- **THEN** the profile does not show an online, away, or in-game state

### Requirement: The first viewport is a self-contained summary
At default font scale on a compact phone-sized window, the profile's first viewport SHALL hold the whole hero and the data-freshness statement without scrolling. One screenshot of it then shows whose progress it is (when identity is shown), what each figure covers, and when the data was last synced.

#### Scenario: Compact phone screenshot
- **WHEN** the profile opens at default font scale on a compact phone-sized window
- **THEN** the hero and the freshness statement are fully visible before any scrolling

#### Scenario: Large font scale
- **WHEN** the profile is shown at the largest supported font scale
- **THEN** content reflows and scrolls, and no label, unit, period, or qualifier is truncated

### Requirement: The profile presents no Steam account figures or identifiers
The profile SHALL NOT show the Steam level, owned-game count, Steam lifetime playtime, SteamID, Steam Community profile URL, API key, or any other credential or account identifier. These Steam account figures remain in Settings. The profile SHALL offer one action that opens the active account's Steam Community profile, in the Steam app when it is installed and claims the link and in a browser otherwise; the action SHALL be labelled without the SteamID or URL.

#### Scenario: Steam account figures absent
- **WHEN** the profile is shown for an account with a synced Steam level and library
- **THEN** no Steam level, owned-game count, or Steam lifetime playtime appears on it

#### Scenario: Identifiers absent in every state
- **WHEN** the profile is shown in any state, including with identity visible
- **THEN** no SteamID, profile URL, or credential appears in its visible text or accessibility semantics

#### Scenario: Opening the Steam profile
- **WHEN** the player activates the Steam profile action on a connected profile
- **THEN** the active account's Steam Community profile opens in the Steam app, or in a browser when the Steam app does not handle the link

#### Scenario: No Steam profile action without an account
- **WHEN** the profile shows the not-connected state
- **THEN** no Steam profile action is offered

### Requirement: Identity visibility preference
The profile SHALL offer a persisted preference that controls whether the Steam persona name and avatar appear on it. The preference SHALL be enabled by default. When it is disabled, the profile SHALL show a neutral name and the neutral avatar fallback. The preference SHALL affect only the profile.

#### Scenario: Shown by default
- **WHEN** the player opens the profile for the first time on an install
- **THEN** the Steam persona name and avatar are shown

#### Scenario: Identity hidden
- **WHEN** the player turns the preference off
- **THEN** the profile shows the neutral name and neutral avatar in both visible content and accessibility semantics, and every other profile figure is unchanged

#### Scenario: Preference persists
- **WHEN** the player turns the preference off and later relaunches the app
- **THEN** the profile still hides the persona name and avatar

#### Scenario: Other surfaces unaffected
- **WHEN** identity is hidden on the profile and the player returns to another destination
- **THEN** the shell profile header still shows the persona name and avatar

### Requirement: Every profile figure declares its scope
Each profile figure SHALL state its unit and its period (today, last 30 days, or all time) beside it or in the heading of its section. A synced profile SHALL offer one accessible “About stats” action containing grouped explanations of how it gets its values. Individual figures SHALL have no source badges or explanation actions.

#### Scenario: Cropped section
- **WHEN** one profile section is cropped from a screenshot on its own
- **THEN** the crop still shows the period of every figure in it

#### Scenario: All-time progression
- **WHEN** the level, XP, and streaks are shown
- **THEN** the progression heading identifies their period as all time

#### Scenario: Player wants to know how stats are calculated
- **WHEN** the player activates “About stats”
- **THEN** one scrollable panel explains progression, quests, playtime, and achievement highlights

#### Scenario: Imported history contributes to XP
- **WHEN** imported Steam history contributes to the player's XP
- **THEN** “About stats” states that XP includes imported Steam history

#### Scenario: Shared-game play in the window
- **WHEN** the 30-day play total includes shared-game presence activity
- **THEN** “About stats” states that recent playtime includes shared-game activity and names the amount assigned with estimated timing when present

#### Scenario: Screen reader
- **WHEN** a screen reader focuses a profile figure
- **THEN** its value, unit, and period are announced together, and “About stats” is reachable as a separate named action

### Requirement: Profile figures reconcile with their other surfaces
A profile figure that another surface also shows for the same account and scope SHALL have the same value and provenance class there. Today's quest SHALL match Home. The 30-day play activity SHALL match Analytics' 30-day window ending today. Level, XP, and streaks SHALL match Home.

#### Scenario: Quest matches Home
- **WHEN** today's quest progress is shown on the profile and on Home
- **THEN** both show the same tracked minutes, goal, and completion state

#### Scenario: Activity matches Analytics
- **WHEN** Analytics shows its 30-day window ending today
- **THEN** its tracked minutes, active days, and quest-met days equal the profile's play activity figures

### Requirement: Today's quest on the profile
The profile SHALL show today's quest as tracked minutes against the daily goal with its completion state, using the same daily goal calculation as Home. When today's quest credit cannot be determined, the profile SHALL say so instead of showing it as in progress.

#### Scenario: Quest in progress
- **WHEN** today's tracked minutes are below the daily goal
- **THEN** the profile shows minutes played today against the goal, and the quest as in progress

#### Scenario: Credit unavailable
- **WHEN** today's quest credit is unavailable
- **THEN** the profile shows the same unavailable state as Home instead of a met or in-progress state

### Requirement: Play activity covers a fixed 30-day window
The profile SHALL show tracked play minutes, active days, and quest-met days for the 30 local calendar days ending today, today included. It SHALL offer no window selector. The figures SHALL state the window and its dates.

#### Scenario: Window identified
- **WHEN** play activity is shown
- **THEN** it is labelled as the last 30 days, with that range's start and end dates

#### Scenario: Partial today
- **WHEN** the profile is viewed partway through a day
- **THEN** the window includes today's tracked activity so far

#### Scenario: Tracking began inside the window
- **WHEN** the account's earliest tracked activity is later than the window's first day
- **THEN** the figures cover only the days since that date, and the stated range starts there, as in Analytics

#### Scenario: Undated credited play
- **WHEN** credited play has no known date
- **THEN** it is not counted in the 30-day figures, though it still counts toward XP

#### Scenario: Hidden game excluded
- **WHEN** a hidden game was played within the window
- **THEN** its minutes are not included in the profile's play activity

### Requirement: Achievement highlights use confirmed unlock evidence
The profile SHALL highlight the player's rarest unlocked achievement and most recent dated unlocks, using locally stored, confirmed unlock evidence. A rarity percent SHALL be the one recorded for that unlock, with its source described in “About stats”. Unlocks without a supported date SHALL NOT appear as recent. A highlighted game SHALL open its game detail.

#### Scenario: Rarest unlock
- **WHEN** the player has unlocked achievements with recorded rarity
- **THEN** the profile names the rarest one, its game, its recorded percent, and its rarity tier. “About stats” explains that the rate is recorded at sync and Backlogium assigns the tier using that rate.

#### Scenario: Achievement artwork and rarity glow
- **WHEN** the profile shows the rarest or a recent unlock
- **THEN** the row shows its locally available achievement icon or a trophy fallback, with the same tier-colored glow used in Game Detail when the unlock has a rarity tier

#### Scenario: Undated unlocks
- **WHEN** some unlocks have no supported unlock date
- **THEN** none of them appears among recent unlocks

#### Scenario: Hidden game excluded
- **WHEN** a hidden game holds the player's rarest or most recent unlock
- **THEN** that unlock is not highlighted

#### Scenario: Opening a highlight
- **WHEN** the player activates a highlighted achievement
- **THEN** that game's detail opens as a pushed destination above the profile

### Requirement: Profile states data freshness
The profile SHALL state when the active account's data was last synced, using the stored sync time, and SHALL say when no sync has completed yet. When the most recent sync attempt failed, the profile SHALL say its figures come from the last successful sync.

#### Scenario: Synced data
- **WHEN** the profile is shown after a successful sync
- **THEN** it states the date and time of that sync

#### Scenario: Offline
- **WHEN** the profile is opened without network access after at least one sync
- **THEN** every figure is shown from local data, and the freshness statement gives the last sync time

#### Scenario: Last sync failed
- **WHEN** the most recent sync attempt failed
- **THEN** the freshness statement says the figures come from the last successful sync

#### Scenario: Never synced
- **WHEN** no sync has completed for the active account
- **THEN** the profile says its figures appear after the first sync

### Requirement: Profile handles missing and sparse data
The profile SHALL show a complete layout when identity, activity, or achievement data is missing. A section without data SHALL say why it is empty or when it will fill in, instead of showing zero-valued figures as results. A long persona name SHALL wrap to at most two lines before truncating.

#### Scenario: Identity not synced
- **WHEN** no persona name or avatar is stored yet
- **THEN** the hero shows the neutral name and neutral avatar instead of a blank or broken image

#### Scenario: Avatar unavailable
- **WHEN** the avatar image fails to load
- **THEN** the hero shows the themed avatar fallback and stays legible

#### Scenario: No tracked activity in the window
- **WHEN** the player has no tracked activity in the last 30 days
- **THEN** the play activity section says so instead of showing zero minutes and zero days as a result

#### Scenario: No unlocks
- **WHEN** the player has no confirmed unlocks
- **THEN** the achievement highlights section says so without inventing a highlight

#### Scenario: Long persona name
- **WHEN** the persona name is longer than one line
- **THEN** it wraps to at most two lines and then truncates, and the level and streak stay fully visible

### Requirement: The profile reflects only the active account
The profile SHALL show data only for the currently configured Steam account. If credentials become unconfigured while the profile is on the back stack, the profile SHALL show a not-connected state with no account figures.

#### Scenario: Account changed
- **WHEN** the configured account changes and the profile is shown
- **THEN** it shows only the new account's data, or that account's never-synced state

#### Scenario: Credentials removed
- **WHEN** credentials become unconfigured and the player returns to the profile
- **THEN** the profile shows a not-connected state, and none of the previous account's identity or figures

### Requirement: Opening the profile triggers no work
Opening or viewing the profile SHALL NOT start a sync, recompute, network request, or data write. Changing the identity visibility preference SHALL write only that preference. Only the player's own activation of the Steam profile action leaves the app.

#### Scenario: Viewing the profile
- **WHEN** the player opens the profile and scrolls through it
- **THEN** no sync, recompute, Steam request, or cloud read is started

#### Scenario: Changing the preference
- **WHEN** the player changes the identity visibility preference
- **THEN** only that preference is stored, and no other data changes
