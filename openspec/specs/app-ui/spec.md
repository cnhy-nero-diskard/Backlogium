# app-ui

## Purpose

Defines the Android app's UI behavior: the app shell and navigation, the Steam profile
header, the Home screen,
visual theming, typography, iconography, game art states, celebratory animations, the
Library screen, the History screen, and sync feedback in the app shell.

## Requirements

### Requirement: App shell and navigation
The system SHALL present a Compose UI with navigation between Home, Library, History, Analytics,
and Settings screens, and all screens SHALL render from locally stored state so the app
is fully usable offline.

#### Scenario: Offline launch
- **WHEN** the app is opened without network
- **THEN** all screens display the last synced state and never block on a network call

#### Scenario: Navigating between screens
- **WHEN** the user selects a destination from the app's navigation
- **THEN** the corresponding screen (Home, Library, History, Analytics, or Settings) is shown

### Requirement: Steam profile header
The system SHALL present a persistent profile header at the top of the app shell showing the
player's Steam avatar, persona name, and current presence state, and the header SHALL render
from locally stored identity so it is populated on an offline launch.

While the player is in a game, the header's presence line SHALL name the running game alongside the
in-game state, using the app's currently-playing accent. On the Home screen the header SHALL omit the
game's name, because Home's now-playing panel directly beneath it already carries that game's
identity; the header, its avatar, and its persona name SHALL otherwise remain present and unchanged
on Home. When the running game's name is unavailable, the header SHALL present the in-game state
without a name rather than a placeholder.

#### Scenario: Viewing the profile header
- **WHEN** any top-level screen is shown while credentials are configured
- **THEN** the header displays the player's Steam avatar and persona name

#### Scenario: Header persists across navigation
- **WHEN** the user navigates between top-level destinations
- **THEN** the header remains visible without re-loading

#### Scenario: Offline launch
- **WHEN** the app is launched without network after at least one successful sync
- **THEN** the header displays the last known persona name and avatar rather than a blank or
  loading state

#### Scenario: Identity not yet synced
- **WHEN** no persona name or avatar has been stored yet
- **THEN** the header displays a neutral fallback presentation instead of an empty or broken
  avatar

#### Scenario: Avatar image unavailable
- **WHEN** the avatar image fails to load
- **THEN** the header displays a themed fallback in place of the image and remains legible

#### Scenario: Presence reflected while in game
- **WHEN** the player is currently in a game and live status is being observed
- **THEN** the header reflects the in-game presence state

#### Scenario: Running game named in the header
- **WHEN** the player is in a game and a screen other than Home is shown
- **THEN** the header's presence line names that game alongside the in-game state, in the
  currently-playing accent

#### Scenario: Game name omitted on Home
- **WHEN** the player is in a game and the Home screen is shown
- **THEN** the header does not name the game, while the avatar, persona name, and header itself
  remain present, and Home's now-playing panel continues to carry the game's identity

#### Scenario: Running game name unavailable
- **WHEN** the player is in a game whose name has not resolved
- **THEN** the header presents the in-game state without a name, rather than a placeholder or an
  app id

#### Scenario: Presence line returns to normal after play
- **WHEN** the player stops playing
- **THEN** the header's presence line returns to its non-playing state with no game name and no
  currently-playing accent

#### Scenario: Hidden while unconfigured
- **WHEN** Steam credentials are not configured
- **THEN** no profile header is shown, and the onboarding takeover is presented as it is today

#### Scenario: App XP level not duplicated
- **WHEN** the header is shown
- **THEN** it does not present a level number, so the player's Steam level is never confused
  with the app's own XP level

### Requirement: Currently-playing game presentation
Where a surface identifies a specific game as currently being played, it SHALL render that game's
name in the app's currently-playing accent, distinguishing it from every other game named on the same
surface. The accent SHALL be the same one used for the existing currently-playing indicator, so one
colour carries this meaning throughout the app.

The currently-playing state SHALL NOT be conveyed by colour alone. Every surface applying the accent
SHALL also carry a non-colour signal for the same state — an indicator, a label, or an accessible
description — so the state remains perceivable without colour discrimination.

The accent SHALL apply only while the game is actually running, and SHALL be removed when play ends.

#### Scenario: Playing game named in the accent
- **WHEN** a surface lists games and one of them is currently being played
- **THEN** that game's name is rendered in the currently-playing accent and the others are not

#### Scenario: One accent for one meaning
- **WHEN** more than one surface identifies the currently-played game
- **THEN** each uses the same currently-playing accent, rather than a per-surface colour

#### Scenario: State perceivable without colour
- **WHEN** a surface marks a game as currently playing
- **THEN** the state is also carried by a non-colour signal, so it is perceivable without
  distinguishing the accent

#### Scenario: Accent removed when play ends
- **WHEN** the player stops playing a game
- **THEN** that game's name returns to its normal presentation on every surface that had accented it

#### Scenario: No game playing
- **WHEN** no game is currently being played
- **THEN** no game name carries the currently-playing accent

### Requirement: Live indicator on the running game in the Library
The Library SHALL mark the game the player is currently in with a live indicator, regardless of which
section that game appears in, and SHALL mark no game when the running game cannot be identified.

#### Scenario: Running game marked
- **WHEN** the player is in a game that is present in the stored library
- **THEN** that game's Library row displays a live indicator

#### Scenario: Marked in either section
- **WHEN** the running game belongs to the tracked set, or to the remaining games
- **THEN** it is marked in whichever section it appears in

#### Scenario: Ordering unaffected
- **WHEN** a game is marked as running
- **THEN** its position in the list is unchanged, so the user's chosen sort order is preserved

#### Scenario: Running game not identifiable
- **WHEN** the player is in a game whose identity cannot be resolved to a game in the stored library
- **THEN** no game is marked, rather than marking a game matched by name

#### Scenario: Not in a game
- **WHEN** the player is not in a game
- **THEN** no Library row displays a live indicator

#### Scenario: Indicator cleared when presence ends
- **WHEN** presence observation stops
- **THEN** no row continues to display a live indicator

### Requirement: Sync-in-progress feedback in the app shell
The system SHALL indicate an in-flight sync in the app shell's profile header, so the cue is
visible from every top-level destination rather than only from the screen carrying the sync
trigger. The indicator SHALL reflect both scheduled and manually triggered syncs. Because a
sync can complete in well under a second, the indicator SHALL remain visible long enough to be
perceptible rather than flickering. The indicator SHALL respect the platform's reduced-motion
preference and SHALL NOT rely on motion as its only cue.

#### Scenario: Manual sync reflected in the header
- **WHEN** the user triggers a manual sync from Settings
- **THEN** the profile header shows the sync indicator until that sync completes

#### Scenario: Scheduled sync reflected in the header
- **WHEN** a periodic background sync runs while the app is in the foreground
- **THEN** the profile header shows the sync indicator for that sync as well

#### Scenario: Indicator visible across destinations
- **WHEN** a sync is in flight and the user navigates between top-level destinations
- **THEN** the indicator remains visible, because it belongs to the shell rather than to a screen

#### Scenario: Very fast sync remains perceptible
- **WHEN** a sync completes almost immediately after being enqueued
- **THEN** the indicator is still displayed for a perceptible minimum duration rather than
  appearing and vanishing within a frame or two

#### Scenario: Idle state
- **WHEN** no sync is in flight
- **THEN** the header shows no sync indicator and the header's identity content is unaffected

#### Scenario: Reduced motion honored
- **WHEN** the platform reports a reduced-motion preference
- **THEN** the indicator conveys the in-flight state without continuous animation

### Requirement: Home screen
The system SHALL provide a Home screen showing the player's level and XP progress, today's daily
quest status, the current streak, and a "Now playing" indicator reflecting the player's current
in-game state. While the player is in a game, the "Now playing" indicator SHALL be the most
visually prominent element on Home, presenting enlarged game art, the game's name, and the elapsed
session time, in a color lane distinct from the accent reserved for milestone moments, and SHALL
convey its active state through motion as well as color. Home SHALL present progress content only: account, sync, and data-management
controls belong to the Settings screen and SHALL NOT appear on Home. When a sync has failed,
Home SHALL surface the error together with an action that retries the sync, so a failure is
recoverable without leaving the screen. When credentials are not configured, the Home screen
SHALL present the onboarding flow as a full-screen takeover rather than a static "Steam not
configured" message. The streak count SHALL reflect the streak through the last completed day,
extended only once today's quest is actually met, and SHALL NOT read as broken solely because
today's quest has not yet been met while the day is still in progress.

#### Scenario: Viewing progress
- **WHEN** the Home screen is shown while configured
- **THEN** it displays current level with progress toward the next level, whether today's quest is
  met, and the current streak count

#### Scenario: Administration controls absent from Home
- **WHEN** the Home screen is shown while configured
- **THEN** it does not display the Steam account card, the manual sync trigger, the last-sync
  time, or the Steam history import

#### Scenario: Retrying a failed sync from Home
- **WHEN** the last sync failed and the Home screen displays the resulting error
- **THEN** the error presentation offers a retry action that enqueues a new sync

#### Scenario: Error cleared after a successful retry
- **WHEN** a retry triggered from Home completes successfully
- **THEN** the error presentation is no longer shown

#### Scenario: Now playing shown while in-game
- **WHEN** the live status reports the player is in a game
- **THEN** the Home screen shows a "Now playing" indicator with the running game's name
  (and its icon when resolvable)

#### Scenario: Now playing hidden when not in-game
- **WHEN** the live status reports the player is not in a game
- **THEN** the Home screen does not show a "Now playing" indicator

#### Scenario: Onboarding takeover when not configured
- **WHEN** no credentials are configured
- **THEN** the Home screen presents the onboarding flow (API key entry, then SteamID entry) as a
  full-screen takeover instead of a dead-end "Steam not configured" message

#### Scenario: Streak shown before today's quest is met
- **WHEN** today's quest has not yet been met and today is still in progress
- **THEN** the Streak card shows the streak count carried in from the last completed day, not zero,
  and does not present today as already having extended it

#### Scenario: Streak extends once today's quest is met
- **WHEN** today's quest becomes met
- **THEN** the streak count increases to include today, the same way it would for any other met day

#### Scenario: Streak breaks only once a day has concluded unmet
- **WHEN** a day ends without its quest ever being met (beyond any configured grace)
- **THEN** the streak count resets to zero starting from the next day, not while that day was still
  in progress

#### Scenario: Prominent now-playing card
- **WHEN** the player is in a game and Home is shown
- **THEN** an enlarged card presents the game's art, its name, and the elapsed session time, and is
  visually distinct from the other cards on Home

#### Scenario: Elapsed time advances
- **WHEN** the now-playing card is displayed during a session
- **THEN** the elapsed time advances continuously without requiring a network response

#### Scenario: Milestone accent not diluted
- **WHEN** the now-playing card is displayed
- **THEN** it does not use the accent color reserved for level-up, streak-milestone, and
  completion moments

#### Scenario: Card conveys an active state through motion
- **WHEN** the now-playing card is displayed
- **THEN** it presents continuous, ambient motion that distinguishes an active session from a static
  card, without competing with the app's celebratory milestone animations

#### Scenario: Reduced motion respected
- **WHEN** the system indicates that animations should be reduced or disabled
- **THEN** the card is presented without motion, and the active state remains legible from its elapsed
  time and its presence alone

#### Scenario: No motion when not in a game
- **WHEN** the player is not in a game
- **THEN** no now-playing animation runs

#### Scenario: Elapsed time not presented as exact
- **WHEN** elapsed session time is shown
- **THEN** it is presented as time since the session was detected, not as an exact game-launch time

### Requirement: Home prioritizes the player's next action
Home SHALL present one concise next-action surface ahead of the level, quest, and streak summaries. While a game is currently running, the now-playing panel SHALL remain the first and most prominent Home surface. The next action SHALL be derived only from locally stored Focus and collection data and SHALL open the relevant game, collection, Library, or planning destination.

#### Scenario: Continue a Focus game
- **WHEN** Home has one or more incomplete Focus games and no game is currently running
- **THEN** Home leads with a next-action surface for the most recently played eligible Focus game

#### Scenario: Continue a collection mission
- **WHEN** no eligible Focus game exists and the first ordered-queue collection in the player's collection display order has an incomplete next game (skipping basic, completion-goal, deadline-goal, empty, and completed-queue collections, which expose no `nextUp`)
- **THEN** Home leads with a next-action surface that opens that collection or its next game

#### Scenario: No next action is derivable
- **WHEN** neither Focus nor collection data yields an incomplete game
- **THEN** Home presents a compact action to browse the Library or create a Focus choice rather than an empty recommendation card

#### Scenario: Now playing remains primary
- **WHEN** live status identifies a currently running game
- **THEN** the now-playing panel remains above the next-action surface and the next action does not duplicate the running game as a competing recommendation

### Requirement: Home collection actions are understandable and accessible
Home SHALL present one primary collection action and SHALL keep secondary collection and release-gap actions available without crowding the section heading. Reordering SHALL have a visible affordance and equivalent accessibility actions that do not require a long press or drag gesture.

#### Scenario: Collection section actions
- **WHEN** the Collections section is shown
- **THEN** its heading exposes one visually primary action and groups the remaining actions as clearly labeled secondary choices

#### Scenario: Reorder with touch
- **WHEN** the player drags a visible collection reorder affordance and releases it at a new position
- **THEN** the new order is persisted with the same cancellation and scroll-arbitration guarantees as the existing reorder behavior

#### Scenario: Reorder with accessibility actions
- **WHEN** assistive technology focuses a reorderable collection card
- **THEN** named move-up and move-down actions are available whenever that move is possible and announce the resulting position

### Requirement: Home loading never appears broken
Home SHALL retain locally available content during refresh. Before any locally renderable Home state exists, it SHALL show a stable loading presentation rather than an empty content area.

#### Scenario: First Home load
- **WHEN** Home state is still loading and no cached presentation is available
- **THEN** the screen shows a bounded progress or skeleton presentation in the normal Home layout

#### Scenario: Refresh with cached content
- **WHEN** Home refreshes while locally stored content is already available
- **THEN** the existing content remains visible and the updating state is communicated without replacing the screen with blank space

### Requirement: Home celebrations respect reduced motion
Level-up and streak-milestone presentations SHALL preserve the earned-event message while avoiding animated playback when the system requests reduced motion.

#### Scenario: Celebration with reduced motion
- **WHEN** a level-up or streak milestone is pending and reduced motion is requested
- **THEN** Home shows a static earned-state treatment, delivers the applicable non-visual feedback, and acknowledges the event exactly once without playing the Lottie motion

#### Scenario: Celebration with motion allowed
- **WHEN** a level-up or streak milestone is pending and reduced motion is not requested
- **THEN** the existing inline celebration behavior remains available

### Requirement: Home copy is externalized with locale-aware formatting
User-visible Home labels, quantities, and formatted dates SHALL come from default Android string/plural resources and locale-aware formatting rather than fixed English composition in the screen. This change adds no locale-qualified resources or translations; under a non-default locale labels SHALL fall back to the default English copy while dates and quantities follow the device locale.

#### Scenario: Non-default locale falls back to English copy with locale-aware formatting
- **WHEN** the device uses a non-default locale with non-US date order
- **THEN** Home shows the default English labels and pluralized day/minute copy with locale-aware date/quantity formatting, without changing stored values or navigation behavior

### Requirement: Ongoing now-playing notification
The system SHALL present an ongoing notification naming the currently played game and its elapsed
session time while the player is in a game, and SHALL remove it once the game ends.

#### Scenario: Notification shown while playing
- **WHEN** the player is in a game
- **THEN** an ongoing notification names the game and shows the elapsed session time

#### Scenario: Elapsed time kept current
- **WHEN** the session continues
- **THEN** the notification's elapsed time is updated without repeatedly alerting the user

#### Scenario: Notification removed when the game ends
- **WHEN** the player is no longer in a game
- **THEN** the notification is removed

#### Scenario: Notification permission not granted
- **WHEN** notification permission has never been granted
- **THEN** no notification is posted, no error is surfaced, and in-app now-playing presentation is
  unaffected

#### Scenario: Opening the app from the notification
- **WHEN** the user taps the notification
- **THEN** the app is opened

### Requirement: Collections section on the Home screen
The Home screen SHALL present a collections section showing one card per custom collection. Each card SHALL foreground the collection name, one concise mode-relevant status line, and a structured progress surface when applicable without rendering a separate uppercase mode label. The mode icon SHALL remain visually and accessibly identifiable. Cards SHALL use an elevated surface distinct from the Home background, remain visually separated, and use a stored accent to tint card and accent affordances. Tapping a card SHALL open its collection overview. The section SHALL render from locally stored state, present an empty state when no collections exist, and SHALL NOT displace or demote the existing level, XP, quest, streak, or now-playing surfaces.

Cards SHALL be presented in the collection's stored display order, and the user SHALL be able to
change that order by pressing and holding a card and dragging it to a new position. The reordering
gesture SHALL be distinguishable from the section's own scrolling, so neither gesture triggers the
other. A completed reorder - one the user commits by releasing the dragged card - SHALL be persisted
so the new order is present on the next visit, including after closing and reopening the screen. A
drag that is cancelled rather than released SHALL leave both the stored order and the in-memory
presentation unchanged, so a reorder the user saw started but did not commit does not appear to land
and then revert. The collection description SHALL NOT be rendered on the Home card, which stays
limited to the name, one status line, progress, and member thumbnails.

#### Scenario: Collections shown on Home
- **WHEN** the Home screen is shown and one or more collections exist
- **THEN** a card is shown for each collection with its name, mode icon, and concise mode-relevant state

#### Scenario: Cards shown in stored order
- **WHEN** the Home collections section is shown
- **THEN** the cards appear in the collection's stored display order

#### Scenario: Reordering a collection card
- **WHEN** the user presses and holds a collection card and drags it to another position
- **THEN** the card follows the drag, the other cards move aside, and on release the new order is
  persisted

#### Scenario: Reordered collections persist
- **WHEN** the user reorders collections and later returns to Home, including after closing and
  reopening the screen
- **THEN** the collections are presented in the order the user left them

#### Scenario: Drag distinguished from scrolling
- **WHEN** the user scrolls the Home screen with a swipe that begins on a collection card
- **THEN** the screen scrolls and no card is picked up for reordering

#### Scenario: Reorder abandoned
- **WHEN** the user picks up a card and releases it at its original position
- **THEN** the order is unchanged and no reorder is persisted

#### Scenario: Reorder cancelled mid-drag
- **WHEN** the user picks up a collection card to reorder and the drag is cancelled before a clean
  release
- **THEN** the stored order is unchanged and the in-memory presentation reverts to that stored order,
  leaving no stale reorder that would revert on the next visit

#### Scenario: Single collection
- **WHEN** only one collection exists
- **THEN** it presents no reordering affordance, since there is no other position to move it to

#### Scenario: Description absent from the Home card
- **WHEN** a collection has a stored description
- **THEN** its Home card does not render that description, keeping the card limited to name, status
  line, progress, and member thumbnails

#### Scenario: Cards visually separated
- **WHEN** two or more collection cards are shown
- **THEN** consecutive cards are separated by visible spacing

#### Scenario: Mode-specific card surfaces
- **WHEN** a collection's mode is completion goal, deadline goal, or ordered queue
- **THEN** its card presents compact structured information relevant to that mode without an uppercase
  mode heading or a multi-detail sentence

#### Scenario: Healthy deadline card stays quiet
- **WHEN** a reliable complete deadline plan is on track
- **THEN** its Home card shows concise countdown and progress information without buffer or corrective copy

#### Scenario: At-risk deadline card shows required pace
- **WHEN** a reliable complete deadline plan is at risk
- **THEN** its Home card replaces verbose estimate detail with one concise required-pace or attention state

#### Scenario: Incomplete forecast is not expanded on Home
- **WHEN** a collection forecast is incomplete because history or HLTB estimates are missing
- **THEN** Home uses at most a compact incomplete state and leaves the detailed explanation to the collection overview

#### Scenario: Completion-goal trophy summary
- **WHEN** a collection's mode is completion goal and achievement counts exist for one or more
  members
- **THEN** its Home card shows aggregate unlocked out of total trophies and the remaining count

#### Scenario: Accent tint applied
- **WHEN** a collection has a stored accent
- **THEN** its card surface and accent affordances use a low-opacity tint from that accent while
  its text remains legible

#### Scenario: Cards remain compact
- **WHEN** the Home screen shows multiple collection cards
- **THEN** each card uses compact internal padding and consecutive cards have visible spacing without
  excessive vertical gaps

#### Scenario: Collection member thumbnail preview
- **WHEN** a Home collection card has one or more members
- **THEN** the card shows up to three small member-game thumbnails in stored member order on the right

#### Scenario: Collection member thumbnail overflow
- **WHEN** a Home collection card has more than three members
- **THEN** the card shows three thumbnails followed by the number of remaining members using the existing `N+` convention, such as `8+` for an eleven-game collection

#### Scenario: Default styling without accent
- **WHEN** a collection has no stored accent
- **THEN** its card presents the default neutral styling

#### Scenario: Opening an existing collection
- **WHEN** the user taps a collection card on Home
- **THEN** a read-only overview of that collection is opened, with its selected games and local
  collection metrics visible before customization controls

#### Scenario: No collections
- **WHEN** the Home screen is shown and no collections exist
- **THEN** the collections section presents an empty state rather than an empty list

#### Scenario: Offline rendering
- **WHEN** the Home screen is shown without network
- **THEN** the collections section renders from the last stored state without blocking

#### Scenario: Existing Home surfaces preserved
- **WHEN** the collections section is shown on Home
- **THEN** the level, XP, daily-quest, streak, and now-playing surfaces remain present and unchanged

### Requirement: Active-play collection glow
Every visible Home collection card containing the currently played game's app id SHALL display a faint border glow while that game is active. The glow SHALL use the collection accent when available and the themed live-playing color otherwise, SHALL animate drawing without changing card dimensions, and SHALL fade after play ends. Motion SHALL NOT be the only indication when reduced motion is requested.

#### Scenario: Played game belongs to one collection
- **WHEN** live status identifies a game contained by a visible Home collection
- **THEN** that collection card displays a slow faint pulsating border glow

#### Scenario: Played game belongs to multiple collections
- **WHEN** the active game belongs to more than one visible collection
- **THEN** every matching collection card displays the glow concurrently

#### Scenario: Played game belongs to no collection
- **WHEN** the active game belongs to no visible collection
- **THEN** no collection card displays an active-play glow

#### Scenario: Play ends
- **WHEN** live status transitions from the matching game to not playing
- **THEN** the matching collection glow fades out rather than disappearing in a single frame

#### Scenario: Reduced motion
- **WHEN** the platform requests reduced motion while a matching game is active
- **THEN** the collection card uses a static faint outline or equivalent non-animated cue

### Requirement: Collection game-card surface treatments
Game cards inside collection overview and management surfaces SHALL use a surface treatment appropriate to their layout. Horizontal collection-list and management cards SHALL use the same right-aligned, low-opacity Steam `header.jpg` treatment and horizontal fade behavior as Library game cards. If `header.jpg` fails, the renderer SHALL try `library_hero.jpg`, `capsule_616x353.jpg`, `hero_capsule.jpg`, and `library_600x900.jpg` in that order. Library and collection overview grid tiles SHALL use Steam's portrait `hero_capsule.jpg` artwork derived from the app id as their primary image instead of a thumbnail-plus-faded-header composition. If the hero capsule fails, the renderer SHALL try `library_hero.jpg`, `library_600x900.jpg`, `header.jpg`, and `capsule_616x353.jpg` in that order. The collection accent, text, metrics, and controls SHALL remain legible, and exhaustion of every candidate SHALL leave a complete themed surface rather than a broken image state.

#### Scenario: Header art is available on a horizontal card
- **WHEN** a collection member with a Steam header-art URL is rendered in a horizontal collection or management card
- **THEN** its card shows the artwork aligned to the right and fading out before the primary text region

#### Scenario: Grid uses Steam hero capsule artwork
- **WHEN** a game is rendered in the Library or collection overview's grid density
- **THEN** its tile uses the game's portrait `hero_capsule.jpg` artwork as the primary image, with its name and density-appropriate metadata below, without a faded full-card header image

#### Scenario: Header art falls back on a horizontal card
- **WHEN** a collection member's `header.jpg` fails in a horizontal collection or management card
- **THEN** the loader tries `library_hero.jpg` first, followed by the remaining ordered wide, portrait, and library assets

#### Scenario: All horizontal artwork is unavailable
- **WHEN** every horizontal background candidate fails
- **THEN** the game card retains the normal themed surface without a broken-image placeholder

#### Scenario: Hero capsule artwork is unavailable
- **WHEN** a game has no usable `hero_capsule.jpg` artwork and is rendered in a grid
- **THEN** the loader tries `library_hero.jpg` first, then the remaining ordered Steam assets, while retaining the same tile geometry

#### Scenario: All grid artwork is unavailable
- **WHEN** every grid artwork candidate fails
- **THEN** the tile retains the same geometry and shows the generic game fallback without a broken-image placeholder

#### Scenario: Collection controls remain usable
- **WHEN** a management game card contains reorder, done, or remove controls over a bright header image
- **THEN** every control and its state remain visually legible and interactive

#### Scenario: Horizontal artwork treatment stays shared
- **WHEN** Library and horizontal Collection cards render game-header backdrops
- **THEN** both use the same shared fade and opacity treatment rather than independently tuned copies

### Requirement: Game detail artwork fallback
The full game-detail destination opened from Library and the game-detail overlay opened from Collection SHALL render the same wide banner treatment and resolved preferred artwork. Without a user selection, the chain SHALL try `header.jpg`, then `library_hero.jpg`, `capsule_616x353.jpg`, `hero_capsule.jpg`, and `library_600x900.jpg`. A selected supported Steam variant SHALL be tried first, followed by this deduplicated default chain. The detail surface SHALL remain intact if every candidate fails. The surrounding full-detail accent wash SHALL sample the first candidate that decodes successfully, and overlay wash containment SHALL remain unchanged.

#### Scenario: Library game detail uses fallback art
- **WHEN** a Library game detail screen with no user selection cannot load its `header.jpg`
- **THEN** it tries `library_hero.jpg` first, followed by the remaining ordered assets, without changing the banner geometry

#### Scenario: Collection game detail uses the same fallback art
- **WHEN** a Collection game-detail overlay cannot load its preferred artwork
- **THEN** it uses the same selected variant, ordered fallback chain, and banner treatment as the Library detail screen

#### Scenario: Detail artwork is entirely unavailable
- **WHEN** every game-detail artwork candidate fails
- **THEN** the detail card keeps its themed content and the full-detail accent wash remains unset rather than showing a broken-image placeholder

#### Scenario: Selected asset disappears
- **WHEN** a previously selected asset no longer decodes
- **THEN** the next default candidate is used without deleting the stored selection or altering the card geometry

### Requirement: Collection overview Personal Pace presentation
Collection overviews SHALL present Personal Pace detail only for modes that benefit from pacing. They SHALL distinguish reliable forecasts, learning history, and missing estimate data; use approximate human-readable durations; and SHALL show `Change deadline` only when the collection domain marks that action eligible.

#### Scenario: Reliable deadline detail
- **WHEN** a deadline overview has a reliable complete Personal Pace forecast
- **THEN** it shows approximate required pace, recent tracked pace, projected capacity, and on-track or at-risk state

#### Scenario: Learning state
- **WHEN** Personal Pace does not yet have sufficient history
- **THEN** the overview explains that Backlogium is learning from tracked activity and makes no definitive fit claim

#### Scenario: Missing estimate detail
- **WHEN** one or more members lack the applicable HLTB estimate
- **THEN** the overview identifies the incomplete estimate count and makes no definitive fit claim

#### Scenario: Conditional deadline action visible
- **WHEN** the collection domain marks deadline intervention eligible
- **THEN** the overview shows the direct `Change deadline` action

#### Scenario: Conditional deadline action hidden
- **WHEN** the collection domain marks deadline intervention ineligible
- **THEN** the overview does not show the direct `Change deadline` action

#### Scenario: Basic list overview
- **WHEN** the collection mode is basic list
- **THEN** the overview presents no Personal Pace section

### Requirement: Collection management screen
The system SHALL provide a collection management screen, reached as a pushed sub-destination from the
collection create entry point or an existing collection's explicit customization action, where the user
can create a collection, choose its mode and an accent from the app's
palette, name it, give it an optional description, add and remove games, filter the pool of addable games with a search, set a target
date for deadline-goal collections, reorder members and mark them done for ordered-queue collections,
and delete the collection. The save action SHALL remain reachable regardless of the form's scroll
position. Deleting a collection SHALL require an explicit confirmation that names the collection and
states that its game memberships are removed with it, and SHALL NOT delete anything until that
confirmation is given. The screen SHALL render from locally stored state.
The configuration controls SHALL be presented compactly, so that the collection's games are reachable
without scrolling past a full screen of settings. No configuration option SHALL be removed to achieve
this. The collection overview's member list SHALL offer a display density choice.

#### Scenario: Creating a collection
- **WHEN** the user creates a new collection with a name and a mode
- **THEN** the collection is persisted and appears on the Home collections section

#### Scenario: Customizing an existing collection
- **WHEN** the user chooses the collection actions control from an existing collection overview
- **THEN** the management form opens with the collection's current settings and members

#### Scenario: Configuration presented compactly
- **WHEN** the management form is shown for a collection
- **THEN** its configuration controls occupy materially less vertical space than a full screen before
  the collection's games are reachable

#### Scenario: No option removed for compactness
- **WHEN** the management form is shown
- **THEN** every configuration option remains available — name, description, mode, order, accent, and
  for deadline collections the target date and estimate basis — whether directly or through a
  disclosure the user can open

#### Scenario: Add games hidden from the overview
- **WHEN** an existing collection overview is shown
- **THEN** the name/mode/accent fields and add-games pool are not shown until the user opens
  customization

#### Scenario: Save reachable at any scroll position
- **WHEN** the management screen is shown
- **THEN** the save action is presented as a floating control that remains reachable while the form
  scrolls

#### Scenario: Save blocked without a name
- **WHEN** the collection name is blank
- **THEN** the save action is not usable

#### Scenario: Describing a collection
- **WHEN** the user enters a description on the management screen and saves
- **THEN** the description is persisted on the collection

#### Scenario: Description is optional
- **WHEN** the user saves a collection without entering a description
- **THEN** the collection is saved and no description is required or rendered for it

#### Scenario: Clearing a description
- **WHEN** the user clears a previously saved description and saves
- **THEN** the collection is stored with no description and none is rendered

#### Scenario: Description shown on the overview
- **WHEN** a collection with a stored description is opened
- **THEN** its overview presents that description

#### Scenario: Adding games to a collection
- **WHEN** the user adds games to a collection from the management screen
- **THEN** those games become members of the collection

#### Scenario: Filtering the add-games pool
- **WHEN** the user enters a search query on the management screen
- **THEN** only library games matching the query and not already members are offered for adding

#### Scenario: Search matches nothing
- **WHEN** the search query matches no addable game
- **THEN** the list presents a no-match state beneath the search field and the field remains available
  to clear

#### Scenario: Removing games from a collection
- **WHEN** the user removes a game from a collection
- **THEN** that game is no longer a member of the collection

#### Scenario: Choosing an accent
- **WHEN** the user selects an accent on the management screen
- **THEN** only palette-compatible tokens are offered and the selection is persisted on the collection

#### Scenario: Setting a deadline
- **WHEN** the user sets or changes a target date on a deadline-goal collection
- **THEN** the collection's banner reflects the updated countdown

#### Scenario: Choosing a deadline estimate basis
- **WHEN** the user edits a deadline-goal collection
- **THEN** the setup offers Main Story, Main + Extra, Completionist, and All Styles as the HLTB
  time-estimate basis choices

#### Scenario: Hindsight deadline guidance
- **WHEN** the user opens an existing deadline-goal collection overview
- **THEN** it shows the selected basis, time until or past the deadline, estimated time remaining,
  and a shortfall warning only when the differential is negative

#### Scenario: Shortcut to change an infeasible deadline
- **WHEN** the selected estimate has a negative differential
- **THEN** the overview recommends changing the deadline and provides a direct target-date picker

#### Scenario: Reordering an ordered queue
- **WHEN** the user reorders members of an ordered-queue collection
- **THEN** the sequence is persisted and the next-game surface updates

#### Scenario: Marking a queue member done
- **WHEN** the user marks a member of an ordered-queue collection as done
- **THEN** the member stays listed with its name struck through and its card greyed, and the next-game
  surface skips it

#### Scenario: Deleting a collection
- **WHEN** the user deletes a collection and confirms the deletion
- **THEN** the collection and its memberships are removed, and it no longer appears on Home

#### Scenario: Delete requires confirmation
- **WHEN** the user chooses the delete action for a collection
- **THEN** a confirmation is presented naming the collection and stating that its game memberships are
  removed with it, and nothing is deleted until the user confirms

#### Scenario: Cancelling a deletion
- **WHEN** the user dismisses or cancels the delete confirmation
- **THEN** the collection and all of its memberships remain unchanged

#### Scenario: Empty collection on the management screen
- **WHEN** a collection has no members
- **THEN** the management screen presents an empty state with a control to add games

#### Scenario: Collection overview highlights selected games
- **WHEN** an existing collection has one or more members
- **THEN** the overview presents those members as larger visually highlighted tiles, each showing
  cached playtime and session count and showing trophy progress when stored achievement data exists

#### Scenario: Collection overview at a denser setting
- **WHEN** the user chooses a denser setting for the collection overview's member list
- **THEN** more members are visible at once with less detail each, following the display density
  ladder, and no member is omitted

#### Scenario: Collection overview summary metrics
- **WHEN** an existing collection overview is shown
- **THEN** it summarizes member count, aggregate playtime, aggregate session count, and aggregate
  trophy progress when achievement data exists

#### Scenario: Target date only for deadline mode
- **WHEN** the user is editing a collection whose mode is not deadline goal
- **THEN** no target date field is offered

### Requirement: The collection save action is refused for a blank name
When a collection editor's name is empty or contains only whitespace, the save action SHALL be
unusable — not merely styled as unavailable. Activating it SHALL NOT persist a collection and
SHALL NOT navigate away as though a save had succeeded.

The refusal SHALL be enforced below the presentation layer as well as in it. A view model or
equivalent SHALL reject a blank name independently of any visual state, so a caller that does
not go through the screen — a test, or another entry point added later — cannot store a
nameless collection.

A dimmed or recoloured control that still invokes its action is specifically insufficient: it
communicates the constraint without applying it, which produces a stored collection the user
was told they could not create.

#### Scenario: Save is unusable while the name is blank
- **WHEN** the collection editor's name field is empty or whitespace-only
- **THEN** the save action cannot be activated

#### Scenario: Activating save with a blank name stores nothing
- **WHEN** the save action is invoked while the name is blank, by any route
- **THEN** no collection is created or updated, and the editor does not navigate away

#### Scenario: Whitespace-only names are treated as blank
- **WHEN** the name contains only spaces or other whitespace
- **THEN** it is refused exactly as an empty name is

#### Scenario: The invariant does not depend on the screen
- **WHEN** a save is requested with a blank name without going through the editor's controls
- **THEN** it is still refused

#### Scenario: A named collection saves normally
- **WHEN** the name is non-blank
- **THEN** the save action is usable and the collection is stored as before

### Requirement: Collection add-game genre filtering
The collection management screen SHALL provide a compact multi-select genre control for the Add games pool. With multiple genres selected, a non-member game SHALL remain addable when it has any selected genre. When both a text query and genre selections are active, the game SHALL satisfy the text query and at least one selected genre. Filtering SHALL never change collection membership by itself. The text query SHALL match a game's name or any known genre label, ignoring case, and offered games SHALL be presented in the same strongest-match-first order the Library search uses. The Add games search field and the games it offers SHALL be positioned so that results remain visible while the user is typing into the field. Adding an offered game SHALL NOT cause a disorienting scroll reset or viewport jump that displaces the Add games pool from view, and the search field SHALL retain focus across the add so the keyboard is not dismissed by the act of adding.

#### Scenario: No genre selected
- **WHEN** the user has selected no genre filter
- **THEN** every non-member game allowed by the text query remains in the Add games pool

#### Scenario: One genre selected
- **WHEN** the user selects one genre
- **THEN** only non-member games carrying that genre and satisfying any active text query are offered

#### Scenario: Additional genre selected additively
- **WHEN** the user selects another genre while one or more genres are already selected
- **THEN** the pool expands to include non-member games carrying any selected genre rather than requiring every selected genre

#### Scenario: Text and genre filters combine
- **WHEN** the user has both a text query and selected genres
- **THEN** a game is offered only when it matches the text through its name or a genre label,
  ignoring case, and it carries at least one selected genre

#### Scenario: Offered games ranked by match strength
- **WHEN** a text query is active and several non-member games match it in different ways
- **THEN** they are offered strongest-match first, by the same ranking the Library search applies

#### Scenario: Results visible while typing
- **WHEN** the user types into the Add games search field
- **THEN** the offered games remain visible without the user first dismissing the keyboard or
  scrolling away from the field

#### Scenario: Unknown genre under an active genre filter
- **WHEN** a non-member game has unknown or empty genres while a genre filter is active
- **THEN** that game is not offered until the genre filter is cleared or matching metadata becomes available

#### Scenario: Adding a filtered game preserves filters
- **WHEN** the user adds an offered game while text or genre filters are active
- **THEN** that game becomes a draft member and the active filters remain available for continued curation

#### Scenario: Adding a game does not reset the scroll position
- **WHEN** the user taps to add an offered game while the Add games search is in view
- **THEN** the form's scroll position does not jump to the top, the offered games remain visible, and
  the search field retains focus so the keyboard is not dismissed by the add

#### Scenario: Clearing selected genres
- **WHEN** the user clears all selected genres
- **THEN** genre filtering is removed without changing draft collection membership or the text query

#### Scenario: Filtering never bulk-adds games
- **WHEN** the user selects or clears a genre
- **THEN** no game is added to or removed from the draft collection automatically

### Requirement: Collection management form keyboard behavior
When the collection management form is shown and the software keyboard (IME) is raised, the form content SHALL be presented flush against the top of the keyboard with no blank band between the keyboard and the content, and the form's primary save action SHALL remain reachable without first dismissing the keyboard. The keyboard inset SHALL be owned at a single layer so it is not double-applied.

#### Scenario: No blank gap above the keyboard
- **WHEN** the user focuses a text field in the collection management form and the keyboard is raised
- **THEN** the form content sits flush against the top of the keyboard with no visible blank band between them

#### Scenario: Save reachable while typing
- **WHEN** the keyboard is raised over the collection management form
- **THEN** the save action remains reachable without the user first dismissing the keyboard

#### Scenario: Keyboard inset owned once
- **WHEN** the keyboard is raised and lowered over the collection management form
- **THEN** the content adjusts by exactly the keyboard height, with no double-reserved space

### Requirement: Custom dark visual theme
The system SHALL render all screens using a hand-authored dark color scheme (charcoal/
navy surfaces with a single gold/amber accent) and SHALL NOT use Android dynamic
(wallpaper-derived) color, so the app's appearance is identical across devices.

#### Scenario: Consistent appearance regardless of device wallpaper
- **WHEN** the app is launched on an Android 12+ device with dynamic color available
- **THEN** the app renders using the custom color scheme, not a wallpaper-derived one

#### Scenario: Consistent appearance across OS versions
- **WHEN** the app is launched on a device below Android 12
- **THEN** the app renders using the same custom color scheme used on newer devices

### Requirement: Display typography for numeral moments
The system SHALL render level number, streak count, and XP total text using a distinct
display font, and SHALL render all other text using a bundled brand body font. No text
SHALL fall back to the platform system default font.

#### Scenario: Level number uses display font
- **WHEN** the Home screen shows the player's level number
- **THEN** it is rendered in the display font, not the body font or the system default font

#### Scenario: Body text uses the brand body font
- **WHEN** any screen renders body, caption, title, or label text (e.g. section
  headers, list rows, dialog text, navigation labels)
- **THEN** it is rendered in the bundled brand body font, not the platform system default font

#### Scenario: Offline availability preserved
- **WHEN** the app runs with no network connectivity
- **THEN** both the display font and the brand body font render from bundled resources,
  with no downloadable-font dependency

### Requirement: App-wide icon set
The system SHALL represent navigation destinations and status indicators using icons
from a single icon library, and SHALL NOT use emoji characters for these purposes.

#### Scenario: Navigation bar icons
- **WHEN** the bottom navigation bar is shown
- **THEN** Home, Library, and History are each represented by an icon from the chosen
  icon library instead of an emoji character

#### Scenario: Status glyphs
- **WHEN** a status indicator is shown (streak, quest completion state)
- **THEN** it is represented by an icon from the chosen icon library instead of an
  emoji character

### Requirement: Game art loading and error states
The system SHALL display a themed placeholder while a game's icon image is loading,
and a themed fallback icon if the image fails to load, on both the Library screen's
goal and backlog game rows.

#### Scenario: Icon still loading
- **WHEN** a game row is displayed and its icon image has not finished loading
- **THEN** a themed placeholder is shown in place of the icon

#### Scenario: Icon fails to load
- **WHEN** a game row's icon image fails to load (network error or invalid URL)
- **THEN** a themed fallback icon is shown instead of a blank space

### Requirement: Celebratory inline animations
The system SHALL play an inline animation within the Home screen's Level card when the
player's level increments. The system SHALL play an inline animation within the Home screen's
Streak card when a durable streak-milestone progress event is pending, and SHALL acknowledge that
event only once the animation has actually been presented to completion, so the animation is
driven by the durable event rather than by the streak's current position. A pending
streak-milestone event SHALL remain deliverable across navigation away from and back to Home, and
across an app process death, until it has been acknowledged this way.

#### Scenario: Level increments
- **WHEN** the player's level increases from its previous value
- **THEN** an inline animation plays within the Level card

#### Scenario: Streak reaches a weekly milestone
- **WHEN** a streak-milestone progress event carrying a milestone not previously delivered is
  pending
- **THEN** an inline animation plays within the Streak card, and the event is acknowledged once
  the animation completes

#### Scenario: Streak not at a milestone
- **WHEN** no streak-milestone progress event is pending
- **THEN** no milestone animation plays within the Streak card

#### Scenario: Milestone earned while Home is not shown
- **WHEN** a background sync earns a streak-milestone event while Home is not composed
- **THEN** the milestone animation plays within the Streak card the next time Home is shown,
  rather than being missed

#### Scenario: Acknowledged milestone does not replay
- **WHEN** a streak-milestone event has been presented and acknowledged, and Home is recomposed or
  the app process is killed and relaunched
- **THEN** the milestone animation does not play again for that milestone

### Requirement: Game list display density
The system SHALL let the user choose the display density of a list of games, offering a full-detail
list and at least two grid densities showing progressively more games with progressively less detail
per game. Each surface offering a density choice SHALL remember its own choice between visits,
independently of any other surface's.

Density SHALL govern only how much of a game's information is shown, never which games are shown or
in what order. Detail SHALL be dropped in a fixed order as density increases, so a denser view is
always a strict subset of a less dense one:

1. the game's identity — its name and its icon — SHALL be shown at every density;
2. playtime SHALL be shown at every density except the densest;
3. completion progress against a HowLongToBeat length SHALL be shown in the list and the least dense
   grid;
4. the count of unlocked achievements out of a game's total SHALL be shown in the list and the least
   dense grid;
5. the contributed-XP badge SHALL be shown in the list only.

A game's currently-playing state SHALL remain visible at every density, since it is a live signal
rather than detail.

#### Scenario: Choosing a density
- **WHEN** the user chooses a display density for a game list
- **THEN** that list re-renders at the chosen density without changing which games it contains or
  their order

#### Scenario: Density remembered
- **WHEN** the user leaves a surface whose density they changed and returns to it
- **THEN** the list is still shown at the chosen density

#### Scenario: Densities remembered independently
- **WHEN** the user chooses different densities on two surfaces that each offer a density choice
- **THEN** each surface keeps its own choice and neither affects the other

#### Scenario: Identity always shown
- **WHEN** a game list is shown at any density
- **THEN** every game shows its name and its icon

#### Scenario: Denser views are strict subsets
- **WHEN** the user increases the density of a game list
- **THEN** the information shown per game is a subset of what the previous density showed, with
  nothing newly appearing

#### Scenario: Currently-playing survives every density
- **WHEN** a game is currently being played and its list is shown at the densest setting
- **THEN** that game is still distinguishable as currently playing

#### Scenario: Achievement count survives into the least dense grid
- **WHEN** a game with stored achievement data is shown in the least dense grid
- **THEN** its unlocked-of-total count is shown, and its contributed-XP badge is not

#### Scenario: Densest grid carries neither badge
- **WHEN** a game with stored achievement data is shown at the densest setting
- **THEN** neither its achievement count nor its contributed-XP badge is shown

#### Scenario: Selection available at every density
- **WHEN** a list supports selecting games and is shown at any density
- **THEN** games can still be selected and the selected state is visible

#### Scenario: Unrecognized stored density
- **WHEN** a stored density value cannot be recognized
- **THEN** the list falls back to its default density rather than failing to render

### Requirement: The display-density control is identified by symbol
The control that changes a game list's display density SHALL identify the active density by a
symbol rather than by its name, and SHALL occupy the same width whichever density is active, so
that changing density does not change the size of any control beside it. The control SHALL remain
identifiable without sight of the symbol, and the density names SHALL remain visible where the
choice is made.

#### Scenario: Control width is independent of the active density
- **WHEN** the user changes the display density
- **THEN** the density control occupies the same width as before, and every control sharing its row
  keeps the width it had

#### Scenario: Densest setting does not shrink the search field
- **WHEN** a game list is shown at its densest setting
- **THEN** the search field beside the density control is no narrower than at any other density

#### Scenario: Choosing a density still names it
- **WHEN** the user opens the density control to change the density
- **THEN** each available density is presented by name, and the active one is marked

#### Scenario: Active density is announced
- **WHEN** the density control is reached by an accessibility service
- **THEN** the active density is announced by name

### Requirement: Library screen
The system SHALL provide a Library screen separating a curated, actively-tracked set of games from
the rest of the library, and SHALL allow adding a game to that set and removing it. Any game SHALL
display progress against a HowLongToBeat-sourced completion length when one is available and the
chosen display density shows completion progress, whether or not it belongs to the curated set, and
SHALL display no completion-based progress when no length is available. The curated set SHALL be
labelled in terms of active tracking rather than in terms of a user-entered target, since no such
target is collected, and the remaining games SHALL be labelled without implying that they are
unplayed or awaiting play. The Library SHALL offer a display density choice for its game lists.

#### Scenario: Game with an HLTB length shows progress
- **WHEN** the Library is shown at a density that includes completion progress and a game has a
  HowLongToBeat-sourced completion length
- **THEN** the game displays its name, icon, and playtime, and a progress indicator measuring its
  playtime against that completion length, regardless of whether it belongs to the curated set

#### Scenario: Progress omitted at denser settings
- **WHEN** the Library is shown at a density that does not include completion progress
- **THEN** a game with a HowLongToBeat-sourced completion length shows no progress indicator, and the
  indicator returns when a density that includes it is chosen

#### Scenario: Game played past its completion length
- **WHEN** a game's playtime exceeds its HowLongToBeat-sourced completion length
- **THEN** its progress indicator represents the whole playtime, showing the completion length and
  the excess beyond it as visually distinct portions of one full indicator, rather than resting at
  full with the excess unrepresented

#### Scenario: Game without an HLTB length shows no progress
- **WHEN** the Library is shown and a game has no HowLongToBeat-sourced completion length yet
- **THEN** the game displays its name and icon, displays its playtime at any density that includes
  playtime, and does not display completion-based progress at any density

#### Scenario: Adding a game to the tracked set
- **WHEN** the user adds a game to the tracked set, or removes one from it
- **THEN** the game moves between the tracked section and the rest of the library and the change
  persists, without prompting for a typed target

#### Scenario: Managing the tracked set at every density
- **WHEN** the Library is shown at any density
- **THEN** a game can still be added to or removed from the tracked set

#### Scenario: Tracked games appear once
- **WHEN** a game belongs to the tracked set
- **THEN** it appears only in the tracked section and not also among the remaining games

#### Scenario: Sections preserved across densities
- **WHEN** the user changes the Library's display density
- **THEN** the tracked section and the remaining-games section keep their headings and their
  contents, each rendered at the chosen density

#### Scenario: Labelling free of an implied target
- **WHEN** the tracked section and its actions are presented
- **THEN** their labels describe active tracking, and no label implies a completion target set by the
  user

#### Scenario: Remaining games labelled without implying they are unplayed
- **WHEN** the section holding games outside the tracked set is presented
- **THEN** its label does not describe those games as a backlog or as awaiting play, since a game with
  substantial playtime and visible completion progress can belong to it

#### Scenario: Tracked minutes still accounted separately
- **WHEN** playtime is recorded for a game in the tracked set
- **THEN** it continues to be accounted separately in per-day progress and reflected in History, as
  it is today

### Requirement: Per-list Library sorting
The system SHALL let the user choose the sort order of each Library list independently, offering at
least playtime, name, recent activity, and contributed XP, and SHALL remember each list's chosen order
between visits.

The system SHALL additionally let the user reverse each list's sort direction, independently of the
other list and independently of the chosen key, and SHALL remember each list's chosen direction
between visits. Each key SHALL have a default direction, and a list with no stored direction SHALL
use its key's default, so a list the user has never reversed is ordered as it was before directions
existed.

#### Scenario: Sorting a list
- **WHEN** the user chooses a sort order for a Library list
- **THEN** that list is reordered accordingly and the other list's order is unaffected

#### Scenario: Available orders
- **WHEN** the sort options for a list are presented
- **THEN** they include ordering by playtime, by name, by recent activity, and by contributed XP

#### Scenario: Order remembered
- **WHEN** the user leaves the Library and returns
- **THEN** each list is still ordered as the user last chose

#### Scenario: Default orders
- **WHEN** the user has never chosen a sort order
- **THEN** each list uses its existing default order

#### Scenario: Stable ordering
- **WHEN** two games compare equal under the chosen sort key
- **THEN** their relative order is determined consistently rather than arbitrarily

#### Scenario: Games missing the sort key
- **WHEN** a list is sorted by a key that some games have no value for
- **THEN** those games are ordered last rather than being omitted or placed arbitrarily

#### Scenario: Sorting combined with search
- **WHEN** a search filter is active
- **THEN** the matching games are presented strongest-match first, and the chosen sort order
  arranges games that matched the query equally strongly

#### Scenario: Chosen sort restored when search is cleared
- **WHEN** the user clears an active search
- **THEN** each list returns to being ordered solely by its chosen sort order and direction

#### Scenario: Reversing a list
- **WHEN** the user reverses a Library list's sort direction
- **THEN** that list is presented in the opposite order under the same key, and the other list's
  direction is unaffected

#### Scenario: Direction is independent of the key
- **WHEN** the user reverses a list and then changes its sort key
- **THEN** the reversed direction still applies, under the newly chosen key

#### Scenario: Games missing the sort key under a reversed direction
- **WHEN** a list sorted by a key that some games have no value for is reversed
- **THEN** those games are ordered first, consistently with the reversal, rather than being omitted
  or held in place

#### Scenario: Reversal does not invert search relevance
- **WHEN** a search filter is active and the list's direction is reversed
- **THEN** the strongest matches are still presented first, and only the ordering within an equally
  matched group is reversed

### Requirement: Library search
The system SHALL provide a search that filters the Library by game name or any known genre label,
ignoring case and preserving the section structure for sections that still contain matches. The
search field SHALL communicate that both games and genres are searchable.

Matches SHALL be presented in order of how closely they matched the query, strongest first: an exact
name match, then a name beginning with the query, then a name containing a word beginning with the
query, then a name containing the query elsewhere, then a match on a genre label alone. Ranking
SHALL ignore case. The search SHALL also offer a genre filter that narrows results to games carrying
any selected genre. The text query and genre selection SHALL remain active for the current Library
visit as defined by Library visit context retention, but SHALL NOT be remembered after that visit
expires, unlike each list's chosen sort order.

The search field SHALL keep a stable width and a legible input while it is focused and while text is
entered, so neither focusing the field nor typing into it changes the size of the field or of the
text within it.

#### Scenario: Filtering by name
- **WHEN** the user enters text contained in a game's name in the Library search
- **THEN** that game is shown regardless of whether genre metadata is available

#### Scenario: Filtering by genre
- **WHEN** the user enters text contained in one or more known genre labels
- **THEN** games carrying any matching genre are shown

#### Scenario: One game matches name and genre
- **WHEN** the same game matches the query through both its name and a genre label
- **THEN** the game is shown once in its existing section, ranked by its name match

#### Scenario: Stronger name match ranked first
- **WHEN** one game's name begins with the query and another game's name contains the query only
  in the middle of a word
- **THEN** the game whose name begins with the query is presented first, regardless of either
  game's playtime or other sort values

#### Scenario: Word prefix outranks a mid-word match
- **WHEN** the query matches the beginning of a word inside one game's name and matches only the
  middle of a word in another game's name
- **THEN** the game matching at a word boundary is presented first

#### Scenario: Name match outranks a genre-only match
- **WHEN** one game matches through its name and another matches only through a genre label
- **THEN** the game matching by name is presented first

#### Scenario: Sections preserved while filtering
- **WHEN** a filter is active and matches exist in more than one section
- **THEN** each section with matches keeps its heading

#### Scenario: Genre filter narrows the search
- **WHEN** the user selects one or more genres in the Library search
- **THEN** only games carrying at least one selected genre are shown, ranked as above

#### Scenario: Genre filter retained during a visit
- **WHEN** the user selects genres, leaves Library for another tab, and returns in less than five minutes
- **THEN** the selected genres remain active with the other Library discovery filters

#### Scenario: Genre filter not remembered between visits
- **WHEN** the user selects genres, leaves Library for another tab, and returns five minutes or more later
- **THEN** no genre filter is active and the full Library is shown, while each list's chosen sort
  order is still remembered

#### Scenario: Field stable under focus and input
- **WHEN** the user focuses the Library search field and types
- **THEN** the field's width and the size of the text within it are unchanged from their unfocused,
  empty state

#### Scenario: No matches
- **WHEN** a filter matches no game name or known genre
- **THEN** an empty state explains that no games match, rather than showing a blank list

#### Scenario: Clearing the filter
- **WHEN** the user clears the search
- **THEN** the full Library is shown again

### Requirement: Library presents discovery before enrichment tools
Library SHALL keep search and active filters in its primary control area. Display density and HowLongToBeat enrichment SHALL remain reachable through a labeled secondary action that does not take a row or the search field's rank. Independent Focus/Your games sorting SHALL remain beside its section heading whenever that section shows two or more games. Pending review and active refresh states SHALL remain visible without opening those controls.

#### Scenario: Routine Library entry
- **WHEN** Library opens with no active batch operation or review queue
- **THEN** search and filter state are the primary controls and enrichment tools are available through a labeled secondary entry point

#### Scenario: HLTB work needs attention
- **WHEN** a refresh is running or one or more matches need review
- **THEN** Library surfaces the progress or review count in the primary flow while preserving search and active-filter access

#### Scenario: Density preserved
- **WHEN** the player opens the secondary Library controls
- **THEN** every existing density option remains available and retains its current persistence behavior

#### Scenario: Section-local sorting preserved
- **WHEN** the player views the Focus and Your games sections
- **THEN** each section showing two or more games exposes its independent sort options beside its heading and retains its current persistence behavior

#### Scenario: Tools do not compete with search
- **WHEN** Library opens
- **THEN** the tools entry point is an icon action in the search row with an accessible label naming Library tools, and it opens the same tools sheet

#### Scenario: Sorting a single game is not offered
- **WHEN** a section shows fewer than two games, including after filtering
- **THEN** that section shows its heading and count without sort or direction controls, and its saved sort preference is unchanged

### Requirement: Library filter state has complete recovery
Library SHALL model the text query, selected genres, coverage-only state, Family Shared-only
state, and ready-to-play state as one visible active-filter set. Each active filter SHALL be
removable individually, and a single clear-all action, presented with the active filters, SHALL
restore the unfiltered library.

#### Scenario: Family Shared filter has no matches
- **WHEN** Family Shared-only is active and no visible game matches
- **THEN** the empty result explicitly names the Family Shared filter and offers an action that clears it

#### Scenario: Combined filters have no matches
- **WHEN** two or more active filters produce no visible games
- **THEN** the empty result states that the active filters have no matches and offers individual removal, while the active-filter row above it keeps the clear-all action in view
- **AND** every individual removal remains reachable on screen without horizontal scrolling

#### Scenario: Clear all filters
- **WHEN** the player activates clear all
- **THEN** the text query, genres, coverage-only state, Family Shared-only state, and ready-to-play
  state are all reset while density and sort preferences remain unchanged

### Requirement: Genre filtering scales to a large catalog
The genre picker SHALL provide text search over the available genre labels, preserve multi-selection while searching, and render a scrollable result set suitable for a large catalog.

#### Scenario: Search genres
- **WHEN** the player types into the genre picker search field
- **THEN** the picker shows matching genre labels without clearing selections that are outside the current result set

#### Scenario: Apply multiple genres
- **WHEN** the player selects multiple genres and dismisses the picker
- **THEN** the Library applies the existing any-selected-genre matching behavior and shows the selected genres as removable active filters

### Requirement: Library selection is discoverable without long press
Library SHALL retain long-press selection as an accelerator and SHALL also provide a visible, labeled way to enter selection mode. Assistive technology SHALL receive a long-click label and clear selected-state semantics for each game.

#### Scenario: Enter selection without a gesture
- **WHEN** the player activates the visible Select action
- **THEN** Library enters selection mode and exposes selection controls without requiring a long press

#### Scenario: Long-press accelerator
- **WHEN** the player long-presses a game outside selection mode
- **THEN** that game becomes selected and accessibility services identify the gesture as selecting the game

#### Scenario: Exit selection
- **WHEN** the player clears selection or leaves Library
- **THEN** selection mode ends and ordinary game-opening behavior is restored

### Requirement: Library copy is externalized with locale-aware formatting
User-visible Library labels, counts, plurals, and formatted values SHALL resolve through default Android string/plural resources and locale-aware formatting. This change adds no locale-qualified resources or translations; under a non-default locale labels SHALL fall back to the default English copy while counts and dates follow the device locale.

#### Scenario: Non-default locale selection count
- **WHEN** Library is shown under a non-default locale with one or multiple selected games
- **THEN** the selection count shows the default English copy with the correct quantity form and locale-aware formatting, without changing filtering or selection behavior

### Requirement: Per-game XP contribution badge
The system SHALL show, for each game in the Library, the total XP that game has contributed to the
player's total — its tapered playtime XP plus the XP from its unlocked achievements — such that the
displayed values are consistent with the player's total XP.

#### Scenario: Showing contributed XP
- **WHEN** a game has contributed XP
- **THEN** its row displays that contribution as a compact badge

#### Scenario: Game with no tracked playtime
- **WHEN** a game has no tracked playtime and no imported history and no unlocked achievements
- **THEN** its badge reflects a zero contribution rather than being derived from lifetime Steam
  playtime

#### Scenario: Contribution is not proportional to lifetime playtime
- **WHEN** a game's lifetime Steam playtime greatly exceeds its tracked playtime, or its playtime
  XP has been tapered
- **THEN** the badge still reflects the game's actual XP contribution, and is labelled as
  contributed XP rather than implying a per-hour rate

### Requirement: Completion-times dataset presentation
The system SHALL present the state of the applied completion-times dataset: when its data was
gathered, how many of the user's games it covers, and a control that checks for a newer one. While
a dataset is downloading or being applied, the system SHALL reflect that, and SHALL report the
outcome when it finishes.

#### Scenario: Dataset state is visible
- **WHEN** the completion-times surface is shown and a dataset has been applied
- **THEN** it presents when the dataset's data was gathered and how many of the user's games it
  covers

#### Scenario: No dataset applied
- **WHEN** no dataset has ever been applied
- **THEN** the surface says so and offers to obtain one, rather than presenting an error or an
  empty value

#### Scenario: Download and application in progress
- **WHEN** a dataset is downloading or being applied
- **THEN** the surface reflects that and the check control is unavailable until it finishes

#### Scenario: Newer dataset applied
- **WHEN** a newer dataset finishes being applied
- **THEN** the surface reports how many games gained completion lengths, and the Library reflects
  them without the user reopening it

#### Scenario: Already current
- **WHEN** a check finds no newer dataset
- **THEN** the surface reports that the dataset is up to date

#### Scenario: Check or download fails
- **WHEN** a check or download cannot complete
- **THEN** the surface reports that it did not complete, remains fully usable, and the previously
  applied dataset is still presented as in effect

### Requirement: Games not covered by the dataset are identifiable
The Library SHALL distinguish a game that the applied dataset does not cover and that has never
been looked up on the device from a game for which a lookup established that no HowLongToBeat entry
exists, and SHALL let the user filter to the uncovered games so a selection can be made from them.

#### Scenario: Not-covered state shown
- **WHEN** the Library shows a game absent from the applied dataset that has never been looked up
- **THEN** the game is presented as not covered, distinctly from a game presented as having no match

#### Scenario: Filtering to uncovered games
- **WHEN** the user filters the Library to games not covered by the dataset
- **THEN** only those games are listed, and a selection can be made from them for lookup

#### Scenario: Lookup clears the not-covered state
- **WHEN** a not-covered game is looked up and the lookup completes
- **THEN** the game is presented by its lookup outcome — matched, needing review, or no match — and
  no longer as not covered

### Requirement: Hiding is reachable from a game's own surface
Game detail SHALL offer to hide the game, presenting the disclosure of what hiding will do before
it takes effect. The action SHALL NOT be offered for a game that is already hidden, since such a
game is not reachable.

#### Scenario: Hiding from game detail
- **WHEN** the player chooses to hide a game from its detail surface
- **THEN** the effect is disclosed and the game is hidden only on confirmation

#### Scenario: Returning after hiding
- **WHEN** a game is hidden from its own detail surface
- **THEN** the player is returned to where they came from, and the game is absent there

#### Scenario: Declining
- **WHEN** the player declines the confirmation
- **THEN** they remain on the game's detail surface and nothing has changed

### Requirement: Hidden games leave no gaps or placeholders
Surfaces SHALL present hidden games as though the library never contained them, without
placeholders, counts of omitted items, or gaps in ordering. The explicitly labeled all-time
cached-library summary in Analytics and Settings Data & privacy SHALL report the hidden aggregate
as part of its cached scope.

#### Scenario: Library ordering
- **WHEN** a game in the middle of a sorted list is hidden
- **THEN** the list closes over its position with no placeholder or gap

#### Scenario: Collection contents
- **WHEN** a collection contains a hidden game
- **THEN** its contents present the remaining members with no indication that one was omitted

#### Scenario: Totals reflect the visible library
- **WHEN** any count, average, or completion figure outside the all-time cached-library summary is presented
- **THEN** it is consistent with the games the player can see

#### Scenario: A collection whose members are all hidden
- **WHEN** every member of a custom collection is hidden
- **THEN** the collection presents as empty rather than as containing invisible members

### Requirement: Contribution export surface
The system SHALL provide a control that produces a completion-times contribution file, SHALL state
before producing it that the file identifies which games the user owns and that contributing
publishes that list, and SHALL let the user choose where the file is written.

#### Scenario: Disclosure before writing
- **WHEN** the user activates the contribution export control
- **THEN** what the file reveals is stated before any file is written

#### Scenario: Declining after disclosure
- **WHEN** the user declines after reading the disclosure
- **THEN** no file is written and the surface returns to its previous state

#### Scenario: Choosing a destination
- **WHEN** the user proceeds past the disclosure
- **THEN** they choose where the file is written, and the outcome is reported

#### Scenario: Nothing to contribute
- **WHEN** no game has a resolved HowLongToBeat match
- **THEN** the control reports that there is nothing to contribute and writes no file

### Requirement: Targeted HowLongToBeat refresh
The system SHALL let the user select multiple games in the Library and run a HowLongToBeat lookup
over only that selection. This is the only way to look up more than one game; no control looks up
the library as a whole. The system SHALL show the progress of a running selection lookup, including
how many games have been processed out of the total and a log of each processed game with its
outcome, and SHALL let the user stop it, keeping the data already obtained.

#### Scenario: Entering selection mode
- **WHEN** the user long-presses a game row
- **THEN** selection mode is entered with that game selected, and the number of selected games is
  shown

#### Scenario: Refreshing the selection
- **WHEN** the user runs the HowLongToBeat lookup on a selection
- **THEN** only the selected games are looked up

#### Scenario: Selection preserved while filtering
- **WHEN** a search filter hides a selected game
- **THEN** it remains part of the selection, and the visible selected count continues to include it

#### Scenario: Leaving selection mode
- **WHEN** the user clears the selection or navigates away
- **THEN** selection mode is exited and no selection is retained

#### Scenario: Tap behavior unchanged
- **WHEN** the user taps a game row while not in selection mode
- **THEN** the game's detail screen opens as it does today

#### Scenario: Progress while looking up a selection
- **WHEN** a selection lookup is running
- **THEN** the Library shows the number of games processed out of the total as a progress indicator

#### Scenario: Per-game log
- **WHEN** each game in the selection is processed
- **THEN** a log entry names the game and its outcome: matched, needs review, no match, or lookup
  failed

#### Scenario: Stopping a running lookup
- **WHEN** the user stops a running selection lookup
- **THEN** the lookup ends, the controls become available again, and every game already processed
  keeps the data it received

#### Scenario: Lookup completes
- **WHEN** a selection lookup finishes
- **THEN** the progress indicator resolves, the controls become available again, and any games
  needing review become available in the review surface

#### Scenario: No whole-library control
- **WHEN** the Library's HowLongToBeat controls are presented
- **THEN** none of them starts a lookup over the library as a whole

### Requirement: Per-game HowLongToBeat status and refresh
The system SHALL show each game's HowLongToBeat state in the Library — a lookup in progress, a
failed lookup, a stored match result, or not covered by the dataset — and SHALL let the user trigger
a fresh single-game lookup.

#### Scenario: Per-game status is visible
- **WHEN** the Library shows a game that has stored HowLongToBeat data (matched, needing review, or no match) or an in-progress lookup
- **THEN** the game displays its current HowLongToBeat state

#### Scenario: Uncovered game status
- **WHEN** the Library shows a game with no stored HowLongToBeat data that the applied dataset does
  not cover
- **THEN** the game displays that it is not covered

#### Scenario: Refreshing a single game
- **WHEN** the user triggers a HowLongToBeat refresh for a single game
- **THEN** the system performs a fresh lookup for that game regardless of cached or dataset-supplied
  data and reflects the in-progress state while it runs

#### Scenario: Single-game lookup fails
- **WHEN** a single-game HowLongToBeat lookup fails
- **THEN** the failure is surfaced for that game and its cached HowLongToBeat data is not overwritten or cleared

### Requirement: Inline HowLongToBeat match selection
When a single game's HowLongToBeat lookup yields ambiguous candidates, the system SHALL let the user
choose among those candidates from the library itself, without navigating to a separate screen.

#### Scenario: Choosing a candidate in place
- **WHEN** a single-game lookup started from the game's menu reports an ambiguous match
- **THEN** the candidates are presented for selection without navigating to a separate screen

#### Scenario: Selection resolves immediately
- **WHEN** the user selects a candidate
- **THEN** the match is resolved, the game's status reflects the resolution, and no separate
  confirmation step is required

#### Scenario: Changing an already-resolved match
- **WHEN** a game's HowLongToBeat match is already resolved
- **THEN** changing the match is offered, and choosing it presents candidates to select from

#### Scenario: An offered change is abandoned
- **WHEN** the user asks to change a resolved match and then dismisses the picker without selecting
- **THEN** the previously resolved match remains in effect, unchanged

#### Scenario: Lookup in flight
- **WHEN** a lookup is running for the picker
- **THEN** the picker reflects the in-flight state and the selection action is unavailable until it
  completes

#### Scenario: Lookup finds a single confident match
- **WHEN** a single-game lookup resolves confidently on its own
- **THEN** no candidate selection is presented and the resolved match is reported

#### Scenario: Many candidates
- **WHEN** more candidates are available than fit on screen
- **THEN** the candidate list scrolls within the picker rather than overflowing it, and every
  candidate is reachable

### Requirement: Candidate cover art
The system SHALL present cover art alongside each HowLongToBeat candidate, wherever candidates are
shown, so visually similar titles can be distinguished.

#### Scenario: Art shown for candidates
- **WHEN** candidates are presented for selection
- **THEN** each candidate shows its cover art alongside its name and completion length

#### Scenario: Art unavailable
- **WHEN** a candidate has no stored image, or the image fails to load
- **THEN** a themed placeholder is shown in its place and the candidate remains selectable

### Requirement: Visually distinct HLTB candidate cards
The HLTB match center SHALL present each candidate as a distinct adaptive-grid card containing its
cover art, HLTB name, every available completion-length metric, compact match guidance, a dedicated
external HLTB link, and an explicit match-selection action.

#### Scenario: Candidate card has complete available context
- **WHEN** an HLTB candidate is shown in the match center
- **THEN** its card shows its cover and name
- **AND** shows each available Main Story, Main + Extras, Completionist, and All Styles length without rendering absent metrics as zero

#### Scenario: Candidate cover is unavailable
- **WHEN** a candidate has no cover reference or its cover fails to load
- **THEN** the card shows a themed placeholder with unchanged geometry and remains selectable

#### Scenario: Narrow review viewport
- **WHEN** available width cannot support multiple readable candidate cards
- **THEN** the adaptive grid uses one column and keeps every candidate reachable by scrolling

#### Scenario: Wider review viewport
- **WHEN** available width supports multiple minimum-width cards
- **THEN** the grid uses additional columns without truncating required candidate context

#### Scenario: Candidate external link is opened
- **WHEN** the user activates a candidate's HLTB link
- **THEN** the canonical HLTB game page opens outside Backlogium
- **AND** the candidate is not selected or persisted

#### Scenario: Candidate match action is used
- **WHEN** the user activates `Use match` on a candidate card
- **THEN** that candidate resolves the current Steam game's HLTB match through the existing manual-resolution behavior

### Requirement: Steam identity remains separate from HLTB candidates
The match center SHALL present the current Steam game's artwork or icon, Steam title, current HLTB
state, and one external Steam Store link in a header separate from the candidate grid.

#### Scenario: Reviewing one Steam game
- **WHEN** a game is selected in the match center
- **THEN** its Steam identity and match state are visible above its HLTB candidates

#### Scenario: Steam Store link is opened
- **WHEN** the user activates the Steam link in the review header
- **THEN** the app opens the Store page derived from that game's Steam app id outside Backlogium
- **AND** no HLTB candidate is selected

#### Scenario: Multiple games require attention
- **WHEN** more than one game is reviewable or unmatched
- **THEN** the user can move between games with a visible current-versus-total position
- **AND** candidates remain clearly associated with the selected Steam game

### Requirement: Broader-search rescue presentation
For an unmatched game, the match center and the game's HLTB management flow SHALL present an
explicit `Try broader search` action with distinct searching, failed, exhausted, and candidates-found
states. The action SHALL not appear as a normal primary-search replacement.

#### Scenario: Unmatched game is opened
- **WHEN** a game's completed HLTB state is unmatched
- **THEN** `Try broader search` is offered with text explaining that relaxed title variants will be searched

#### Scenario: Broader search is running
- **WHEN** the user triggers broader search
- **THEN** the rescue surface shows an in-progress state and prevents a duplicate trigger for that game

#### Scenario: Broader search finds candidates
- **WHEN** broader search returns one or more candidates
- **THEN** the game moves to needs-review state
- **AND** the candidates are shown for manual selection with broader-result guidance

#### Scenario: Broader search is exhausted
- **WHEN** all broader queries succeed without candidates
- **THEN** the surface states that no broader matches were found
- **AND** keeps the manual HLTB link action available

#### Scenario: Broader search fails
- **WHEN** broader search fails for transport or parsing reasons
- **THEN** a retryable failure is shown distinctly from no results
- **AND** the game remains unmatched

### Requirement: Manual HLTB game-link entry and preview
The match center SHALL provide a last-resort HLTB game-link action for unmatched and needs-review
games, and the inline change-match picker SHALL expose the same action. The flow SHALL validate the
input, report lookup state, show the linked candidate preview, and require confirmation before
changing the match.

#### Scenario: User opens manual link entry
- **WHEN** the user activates the manual HLTB link action
- **THEN** an input is shown identifying the accepted HLTB game-page format

#### Scenario: Link is invalid
- **WHEN** the user submits a link that fails HLTB game-link validation
- **THEN** a field-level validation message is shown
- **AND** no lookup or stored match change occurs

#### Scenario: Linked game is loading
- **WHEN** a valid link has been submitted and direct lookup is in progress
- **THEN** the flow shows progress and prevents duplicate submission

#### Scenario: Linked candidate is ready
- **WHEN** direct lookup returns the linked game
- **THEN** a preview shows the original Steam title beside the HLTB cover, title, and all available lengths
- **AND** presents separate `Confirm match` and dismiss actions

#### Scenario: User confirms linked candidate
- **WHEN** the user activates `Confirm match`
- **THEN** the linked entry becomes the resolved HLTB match and the updated status is reflected immediately

#### Scenario: User dismisses manual link flow
- **WHEN** the user dismisses link entry or candidate preview
- **THEN** the prior match state and retained candidates remain unchanged

#### Scenario: Direct lookup fails or is not found
- **WHEN** a valid link cannot be loaded, parsed, or found
- **THEN** the flow reports the specific available failure category and permits correction or retry
- **AND** preserves the existing match state

### Requirement: HLTB match review
The system SHALL provide an always-accessible HLTB match center covering games flagged as needing a
match and games whose completed primary search found no match. It SHALL let the user review one game
at a time and select the correct HowLongToBeat entry from its candidates. The entry point's attention
badge SHALL count only games that already have ambiguous candidates awaiting review, while unmatched
games remain discoverable in the destination without inflating that badge.

#### Scenario: Reviewing flagged games
- **WHEN** the user opens the match center and games are flagged as needing review
- **THEN** each flagged game is reachable with its candidate HowLongToBeat entries available for selection

#### Scenario: Confirming a match
- **WHEN** the user selects the correct candidate for a flagged game
- **THEN** the game is marked resolved, its completion length becomes available to the goal and gamification features, and it is removed from the reviewable set

#### Scenario: Only unmatched games exist
- **WHEN** no game has ambiguous retained candidates but at least one game is unmatched
- **THEN** the match-center entry remains available
- **AND** the attention badge is absent or zero while unmatched games remain reachable for rescue

#### Scenario: No games need review
- **WHEN** the user opens the match-review surface and no games are flagged
- **THEN** the surface indicates there is nothing to review

#### Scenario: Entry point shown with a count
- **WHEN** one or more games are flagged as needing review
- **THEN** the entry point is presented and indicates how many games are awaiting review

#### Scenario: Entry point hidden when nothing is flagged
- **WHEN** no games are flagged as needing review
- **THEN** superseded by the always-accessible entry point: the match-center entry is no longer
  hidden in this state — it remains available with no attention badge (see "Only unmatched games
  exist" and "Match center entry has no attention items"), since an unmatched game may still need
  rescue even when nothing is ambiguous

#### Scenario: A dataset resolves a flagged game
- **WHEN** an applied dataset resolves a game that was flagged for review
- **THEN** the game leaves the review list and the entry point's count reflects its departure

#### Scenario: No games need review or rescue
- **WHEN** the user opens the match center and no game is flagged or unmatched
- **THEN** the surface indicates there is nothing to review or rescue

#### Scenario: Match center entry has no attention items
- **WHEN** no ambiguous candidate set awaits a decision
- **THEN** the HLTB match-center menu item remains available without an attention badge

#### Scenario: A single-game lookup needs attention
- **WHEN** the user forces a fresh HowLongToBeat lookup for one game from the Library and it persists as needing review or unmatched
- **THEN** the app navigates directly to the match center scoped to that game instead of requiring a separate trip through the entry point

#### Scenario: A single-game lookup resolves outright
- **WHEN** the user forces a fresh HowLongToBeat lookup for one game from the Library and it resolves to a confirmed match, or the request itself fails
- **THEN** the app does not navigate to the match center

#### Scenario: A single-game deep link resolves its game
- **WHEN** the match center was entered scoped to one game (a single-game lookup landed here) and the user resolves that same game's match, whether by candidate selection or manual-link confirmation
- **THEN** the app returns directly to the Library instead of leaving the user in the match center

#### Scenario: A single-game deep link resolves a different game first
- **WHEN** the match center was entered scoped to one game but the user navigates to and resolves a different game before returning to the original one
- **THEN** the app stays in the match center; only resolving the originally scoped game returns to the Library

### Requirement: Game detail screen with achievements
The system SHALL provide a game detail screen, reachable by selecting a game from the
Library or by selecting a game tile in a collection overview, that lists that game's
achievements with each achievement's known unlock state, available rarity information, and the XP it contributes,
using its display name and icon when available. The screen SHALL also show the game's current
Steam concurrent-player count when available, and SHALL show no such line when it is not. The
screen SHALL present the game's summary above the achievement list, so a game with no
achievement data still shows its own information rather than only an empty state. The screen
SHALL present the same content regardless of which entry point opened it.

#### Scenario: Opening a game's detail
- **WHEN** the user selects a game in the Library
- **THEN** a detail screen for that game is shown listing its achievements

#### Scenario: Opening a game's detail from a collection
- **WHEN** the user selects a game tile in a collection overview
- **THEN** a detail screen for that game is shown listing its achievements, with the same
  summary and achievement content the Library entry point produces

#### Scenario: Achievement rarity and XP shown
- **WHEN** the detail screen shows an unlocked achievement that has a rarity snapshot
- **THEN** it displays the achievement's rarity tier and the XP it contributes

#### Scenario: Locked achievement shown without XP
- **WHEN** the detail screen shows a locked achievement
- **THEN** it is displayed as locked and shows no XP contribution

#### Scenario: Game without achievement data
- **WHEN** the user opens the detail for a game that has no stored achievements
- **THEN** the game's summary is still shown while targeted catalogue hydration proceeds when online; the achievement area distinguishes loading, unavailable data with retry, and confirmed no achievements

#### Scenario: Current player count shown
- **WHEN** the detail screen opens and Steam reports a current player count for the game
- **THEN** the summary displays that count

#### Scenario: Current player count unavailable
- **WHEN** the detail screen opens and no current player count is available (lookup failed or
  Steam has none for that app)
- **THEN** the summary shows no player-count line, rather than a zero or a placeholder

#### Scenario: Player count does not block the rest of the summary
- **WHEN** the detail screen opens and the player-count lookup has not yet resolved
- **THEN** the rest of the summary and the achievement list render immediately from local data,
  and the player count appears afterward if and when it resolves

### Requirement: Game detail presentation by entry point
The system SHALL present game detail as a full screen when it is opened from the Library, and
as a partial-height overlay rising from the bottom of the screen when it is opened from a
collection overview. The overlay SHALL leave part of the collection overview visible above it,
so the collection remains the evident context, and SHALL be dismissible by a downward swipe and
by system back, both returning to that collection overview. Dismissing the overlay SHALL NOT
leave the collection overview scrolled or otherwise repositioned.

#### Scenario: Collection entry point presents an overlay
- **WHEN** the user selects a game tile in a collection overview
- **THEN** game detail rises from the bottom as a partial-height overlay and part of the
  collection overview remains visible above it

#### Scenario: Library entry point presents a full screen
- **WHEN** the user selects a game in the Library
- **THEN** game detail is presented as a full screen, not as an overlay

#### Scenario: Dismissing the overlay by swipe
- **WHEN** the user swipes the game detail overlay downward
- **THEN** the overlay is dismissed and the collection overview it was opened from is shown

#### Scenario: Dismissing the overlay by system back
- **WHEN** the game detail overlay is shown and the user triggers system back
- **THEN** the overlay is dismissed and the collection overview it was opened from is shown,
  rather than the collection itself being closed

#### Scenario: Scrolling the overlay's content
- **WHEN** the game detail overlay is shown and the user scrolls its achievement list away from
  the list's top
- **THEN** the list scrolls and the overlay is not dismissed

### Requirement: Game detail accent wash containment
The game detail screen derives a muted accent color from the game's header art and paints it as
a background wash. When game detail is presented as a full screen, the wash SHALL span the app
shell so it renders behind the shell's profile header as well as the screen's own content. When
game detail is presented as an overlay, the wash SHALL be confined to the overlay's own bounds
and SHALL NOT tint the collection overview behind it. The wash SHALL NOT persist on any screen
after game detail is left or dismissed.

#### Scenario: Full-screen wash spans the shell
- **WHEN** game detail is opened from the Library for a game whose header art resolves
- **THEN** the accent wash renders behind the app shell's profile header as well as the screen
  content

#### Scenario: Overlay wash stays inside the overlay
- **WHEN** game detail is opened as an overlay from a collection overview for a game whose
  header art resolves
- **THEN** the accent wash renders only within the overlay, and the collection overview visible
  above it is not tinted

#### Scenario: Wash cleared on dismissal
- **WHEN** the user leaves game detail by any means from either entry point
- **THEN** no accent wash from that game remains on the screen that is shown next

#### Scenario: Game without resolvable header art
- **WHEN** game detail is opened for a game whose header art is absent or fails to load
- **THEN** no accent wash is painted, in either presentation, and the screen renders on the
  theme's own background

### Requirement: Game summary section
The game detail screen SHALL present a summary of the game above its achievement list, showing the
game's art, its playtime, its known HowLongToBeat completion lengths, its achievement completion,
its XP contribution, and when it was last played. The summary SHALL offer a link to the game's Steam
store page, presented directly below the summary's own content, which opens that page outside the
app.

#### Scenario: Viewing the summary
- **WHEN** the game detail screen is opened
- **THEN** a summary section above the achievement list shows the game's art, playtime, achievement
  completion, XP contribution, and when it was last played

#### Scenario: Last played shown when known
- **WHEN** the game has a known last-played time
- **THEN** the summary presents when it was last played

#### Scenario: Game never played
- **WHEN** the game has no recorded playtime
- **THEN** the summary states that it has never been played, rather than showing an empty or unknown
  date

#### Scenario: Played but date unknown
- **WHEN** the game has recorded playtime but no known last-played time
- **THEN** the summary states that the date is unknown, distinctly from stating it was never played

#### Scenario: HowLongToBeat lengths shown when known
- **WHEN** the game has resolved HowLongToBeat data
- **THEN** the summary presents its known completion lengths

#### Scenario: HowLongToBeat data absent
- **WHEN** the game has no HowLongToBeat data
- **THEN** the summary omits completion lengths rather than showing empty or zero values

#### Scenario: Imported history distinguished
- **WHEN** a game's playtime includes imported historical playtime
- **THEN** the summary distinguishes tracked playtime from imported playtime

#### Scenario: XP contribution consistent with the Library
- **WHEN** the summary shows the game's XP contribution
- **THEN** it is the same value the Library shows for that game

#### Scenario: Opening the game on Steam
- **WHEN** the user selects the Steam link below the summary
- **THEN** that game's Steam store page is opened outside the app, and the game detail screen is left
  as it was so returning to the app resumes where the user left off

#### Scenario: Steam link identifies the game
- **WHEN** the summary's Steam link is presented
- **THEN** it targets the store page for the game being shown, not a generic store destination

#### Scenario: Steam link independent of other data
- **WHEN** the game has no HowLongToBeat data, no achievements, and no player count
- **THEN** the Steam link is still presented, since it depends only on the game's identity

### Requirement: Game detail manual refresh
The game detail screen SHALL provide a pull-down gesture that refreshes the game's current Steam
player count on demand, in addition to the screen's existing periodic polling. The gesture SHALL
indicate that a refresh is in progress and SHALL indicate its completion. A manual refresh SHALL NOT
be immediately followed by an already-scheduled periodic poll.

A refresh that fails or returns no count SHALL leave the screen showing no player-count line, in the
same omit-rather-than-placeholder manner as a failed periodic poll, rather than surfacing an error
state over the rest of the summary.

#### Scenario: Refreshing the player count
- **WHEN** the user pulls down on the game detail screen
- **THEN** the game's current player count is fetched again and the summary shows the new value when
  it resolves

#### Scenario: Refresh in progress
- **WHEN** a manual refresh is in flight
- **THEN** the screen indicates that a refresh is happening, and indicates when it has finished

#### Scenario: Refresh completion is independent of periodic polling
- **WHEN** the selected game's current-player response resolves
- **THEN** the manual refresh indicator stops immediately, while the next periodic poll remains
  scheduled relative to that response and does not keep the manual refresh active

#### Scenario: Manual refresh resets the polling interval
- **WHEN** the user manually refreshes the player count
- **THEN** the next periodic poll is scheduled relative to the manual refresh, rather than firing
  immediately afterwards from the previous schedule

#### Scenario: Refresh fails
- **WHEN** a manual refresh fails or Steam reports no count for the game
- **THEN** the summary shows no player-count line, and no error state is presented over the rest of
  the summary

#### Scenario: Refresh does not disturb local content
- **WHEN** a manual refresh is in flight or has failed
- **THEN** the summary's locally-derived content and the achievement list remain rendered and usable
  throughout

#### Scenario: Refresh scope
- **WHEN** the user performs the pull-down refresh
- **THEN** only the player count is refreshed, and no library sync, achievement fetch, or
  HowLongToBeat lookup is triggered by the gesture

### Requirement: Game detail genre tiles
The game detail summary SHALL display every known genre for the game as compact, non-interactive tiles that wrap across available width. The tiles SHALL use the cached Store order and SHALL be omitted when the game has no known genres.

#### Scenario: Game has known genres
- **WHEN** the user opens game detail for a game with one or more cached genres
- **THEN** all known genre labels appear as wrapping tiles in the summary above the achievement list

#### Scenario: Game has no known genres
- **WHEN** the user opens game detail for a game whose genres are unknown or empty
- **THEN** no genre-tile section or genre error placeholder is shown

#### Scenario: Genre tile is informational
- **WHEN** the user taps a genre tile in the initial genre release
- **THEN** no navigation or filter change occurs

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

### Requirement: Achievement unlock rate
The game detail screen SHALL distinguish the current global unlock percentage from the frozen first-unlock rarity snapshot used for earned tier and XP. When available, the current percentage SHALL be labeled as current and be the value used for rarity sorting for both locked and unlocked achievements. An unlocked row with a stored snapshot SHALL retain a labeled earned rarity value consistent with its earned tier; it SHALL NOT imply that the snapshot is current. Unknown values SHALL remain absent rather than becoming zero or fabricated rates.

#### Scenario: Rate shown for an unlocked achievement
- **WHEN** an unlocked achievement has a stored rarity snapshot
- **THEN** its row retains the labeled earned snapshot consistent with its rarity tier and distinguishes any available current global percentage

#### Scenario: Rate shown for a locked achievement
- **WHEN** a locked achievement has a known global unlock percentage
- **THEN** its row displays that percentage as current without an earned tier or XP claim

#### Scenario: Rate unknown
- **WHEN** an achievement has neither a rarity snapshot nor a known global unlock percentage
- **THEN** its row displays no unlock rate rather than showing a zero or placeholder value

#### Scenario: Rate agrees with the rarity sort
- **WHEN** achievements are sorted by rarity
- **THEN** the order follows the labeled current percentages, and rows without one sort last even if an earned snapshot exists

### Requirement: The achievement-rarity total never wraps
The achievement-rarity breakdown's header SHALL present its count of unlocked achievements on a
single line for any magnitude of that count. Where the header cannot fit all of its contents, the
optional expansion control SHALL yield space before the count does.

#### Scenario: Four-digit unlocked count
- **WHEN** the player's unlocked achievement count reaches four or more digits
- **THEN** the header presents the count on one line, with no part of its wording broken across
  lines

#### Scenario: Header is too narrow for all of its contents
- **WHEN** the header's title, expansion control, and count cannot all fit
- **THEN** the expansion control is the element that is truncated, and the count is presented in full

#### Scenario: Count is not abbreviated
- **WHEN** the unlocked count is large
- **THEN** it is presented as its exact figure rather than rounded or abbreviated

### Requirement: Rarity Standing section
The achievements UI SHALL present a Rarity Standing section stating the player's provable standing
among owners of that game, their unlocked count against the average owner's, and the caveat that the
population includes owners who never played the game.

#### Scenario: Standing shown
- **WHEN** a game has achievements, the player has unlocked at least one, and a bound is derivable
- **THEN** the section presents the bound as a ceiling on the share of owners at or above the player's
  count, alongside the player's count, the game's total, and the average owner's count

#### Scenario: Population caveat always present
- **WHEN** the section is shown
- **THEN** it states that the figures are based on all Steam owners, including unplayed copies

#### Scenario: Phrased as a ceiling, never as a rank
- **WHEN** the bound is presented
- **THEN** it is phrased as an upper bound — a standing of "or better" — and never as an exact
  percentile or rank

#### Scenario: Uninformative bound suppressed
- **WHEN** the derived bound is at or above half of all owners
- **THEN** the bound is not presented, and only the player's count against the average owner's count
  is shown

#### Scenario: No bound derivable
- **WHEN** the player has unlocked no achievements, or too few unlock rates are known to derive a
  bound
- **THEN** the bound is not presented, and only the player's count against the average owner's count
  is shown

#### Scenario: Game without achievement data
- **WHEN** a game has no achievements, or no achievement data has been stored for it
- **THEN** the section is not shown at all

### Requirement: Rarity Standing rounding never overstates
A presented bound SHALL never be tighter than the derived one, and SHALL remain legible at very small
values.

#### Scenario: Rounded away from zero
- **WHEN** a derived bound is displayed at reduced precision
- **THEN** it is rounded away from zero, so the displayed figure is still an upper bound

#### Scenario: Precision by magnitude
- **WHEN** a bound below one tenth of all owners is displayed
- **THEN** it is shown to one decimal place; larger bounds are shown as whole numbers

#### Scenario: Extremely small bound
- **WHEN** a derived bound is smaller than the smallest displayable value
- **THEN** it is presented at that smallest displayable value rather than as zero

### Requirement: Achievement descriptions
The game detail screen SHALL show each achievement's description beneath its name when one is
known, and SHALL indicate when an achievement is hidden by Steam rather than showing empty space.

#### Scenario: Description shown
- **WHEN** an achievement has a stored description
- **THEN** it is displayed beneath the achievement's name

#### Scenario: Description not yet available
- **WHEN** an achievement has no stored description
- **THEN** the row displays the achievement's name without a description and without an error or
  placeholder text

#### Scenario: Hidden achievement
- **WHEN** an achievement is hidden by Steam and not yet unlocked
- **THEN** the row indicates that the achievement is hidden

#### Scenario: Hidden achievement once unlocked
- **WHEN** a hidden achievement has been unlocked and Steam supplies its description
- **THEN** the description is displayed normally

### Requirement: Per-game achievement count on Library rows
The system SHALL display, on each Library game row and on each game cell in the least dense grid
that has stored achievement data, a compact count of unlocked achievements out of that game's total.

#### Scenario: Row shows unlocked-of-total count
- **WHEN** the Library shows a game with stored achievement data
- **THEN** the row displays how many of the game's achievements are unlocked out of its total

#### Scenario: Grid cell shows unlocked-of-total count
- **WHEN** the Library shows a game with stored achievement data in the least dense grid
- **THEN** the cell displays how many of the game's achievements are unlocked out of its total

#### Scenario: Row without achievement data
- **WHEN** the Library shows a game with no stored achievement data
- **THEN** the row shows no achievement count and is otherwise unchanged

#### Scenario: Grid cell without achievement data
- **WHEN** the Library shows a game with no stored achievement data in the least dense grid
- **THEN** the cell shows no achievement count and its layout is otherwise unchanged

### Requirement: Distinct visual signal for a fully-completed game
The system SHALL visually distinguish a game whose achievements are all unlocked from one
that is merely in progress, both on its Library row and on its detail screen. Where a game's
unlocked-of-total count is shown in the least dense grid, the same distinction SHALL apply there.

#### Scenario: Fully-completed game stands out on the Library row
- **WHEN** the Library shows a game whose unlocked achievement count equals its total (and
  that total is greater than zero)
- **THEN** the row displays a distinct "100% Completed" indicator in place of the plain
  unlocked-of-total count

#### Scenario: Fully-completed game stands out in the least dense grid
- **WHEN** the least dense grid shows a game whose unlocked achievement count equals its total (and
  that total is greater than zero)
- **THEN** the cell displays the same completion indicator in place of the plain unlocked-of-total
  count

#### Scenario: Fully-completed game is announced on its detail screen
- **WHEN** the user opens the detail screen for a game whose achievements are all unlocked
- **THEN** the screen displays a prominent completion banner distinct from the per-achievement
  list

#### Scenario: In-progress game shows no completion signal
- **WHEN** a game has stored achievement data but its unlocked count is less than its total
- **THEN** neither the Library row, nor its grid cell, nor the detail screen displays the completion
  indicator

### Requirement: History screen
The system SHALL provide a History screen presenting play history grouped by day, where each day
with recorded activity can expand into the games played that day, and each game expands into its
timestamped sessions and dated unknown-time allocations. Days with credited activity SHALL show
total played time and goal-game time; recorded progress-only days SHALL show their recorded totals. Quest state SHALL be shown only when recorded daily progress supplies it.
Unlock-only dates SHALL also appear as evidence-only days with unknown playtime and unavailable
quest state. A session's start time SHALL be presented as approximate, and its tracked playtime SHALL be presented
distinctly from that start time — never as a start–end range, since subtracting the two into a
duration can be misled by a difference that reflects how the tracked-minutes counter updates, not a
measurement error. Each day SHALL also show thumbnails for achievements
unlocked that day, capped at 5 with any excess collapsed into a count badge.

#### Scenario: Day-grouped history
- **WHEN** the History screen is shown and play history exists
- **THEN** history is presented as a list of days, most recent first, each showing that day's total
  played time where known and quest state where recorded

#### Scenario: Expanding a day
- **WHEN** the user expands a day
- **THEN** the games played that day are listed, each with its art and its total played time for that
  day

#### Scenario: Expanding a game within a day
- **WHEN** the user expands a game within a day
- **THEN** timestamped sessions show approximate start and tracked minutes, and unknown-time allocations show minutes with exact session times unavailable
- **AND** allocations do not show fabricated clock times or in-progress session status

#### Scenario: Today expanded by default
- **WHEN** the History screen is opened
- **THEN** the current day is expanded and all earlier days are collapsed

#### Scenario: Bounded initial history
- **WHEN** the History screen is opened
- **THEN** at most 30 days are presented, and an action is offered to load earlier days

#### Scenario: Loading earlier days
- **WHEN** the user loads earlier days
- **THEN** further days are appended to the list, preserving the current expansion state

#### Scenario: Day total matches its contents
- **WHEN** a day is expanded
- **THEN** the total shown on that day's header equals the sum of the credited activity listed beneath it

#### Scenario: Session spanning midnight
- **WHEN** a session began on one day and ended on the next
- **THEN** it is listed once, under the day it began, and is not divided between the two days

#### Scenario: Session times not presented as exact
- **WHEN** a session's start time is shown
- **THEN** it is presented as approximate, reflecting that session boundaries are derived from
  periodic polling rather than observed directly

#### Scenario: Tracked playtime never paired with an end time
- **WHEN** a session's tracked playtime is shown
- **THEN** it is shown alongside only the session's approximate start, never a start–end range, so a
  reader cannot subtract two displayed clock times into a duration that may disagree with the tracked
  minutes

#### Scenario: Session still in progress
- **WHEN** a session is still open
- **THEN** it is marked as in progress and its playtime is included in its day's total

#### Scenario: Day with achievements unlocked
- **WHEN** a day has 5 or fewer dated achievements unlocked
- **THEN** its header shows a thumbnail for each unlocked achievement and no overflow badge

#### Scenario: Day with more than 5 achievements unlocked
- **WHEN** a day has more than 5 achievements unlocked
- **THEN** its header shows 5 thumbnails followed by a badge stating the remaining count

#### Scenario: Day with no achievements unlocked
- **WHEN** a day has no achievements unlocked
- **THEN** its header shows no achievement thumbnail row

#### Scenario: Day with progress but no sessions
- **WHEN** a day has recorded progress but no timestamped sessions
- **THEN** the header is shown with its recorded state
- **AND** it expands into known game allocations when those exist, otherwise offers no activity expansion
- **AND** any achievement evidence remains inspectable

#### Scenario: Quest state remains authoritative
- **WHEN** a day's presented total differs from the stored per-day total that determined its quest
- **THEN** the quest state shown is the stored one, so the screen never contradicts whether a quest
  was met

#### Scenario: Game name unavailable
- **WHEN** a session's game is not present in the stored library
- **THEN** the session is still listed under a fallback label rather than being omitted

#### Scenario: No history yet
- **WHEN** no sessions, recovery activity, daily progress, or valid dated unlocks exist
- **THEN** an empty state explains that history appears after playing and syncing

#### Scenario: Unlock-only date
- **WHEN** a dated unlock has no matching session or recorded daily progress
- **THEN** its evidence-only day appears with unknown played/Focus minutes and unavailable quest state

#### Scenario: Session day without recorded quest state
- **WHEN** sessions exist for a date but no daily-progress row records its quest outcome
- **THEN** its session totals are shown and the quest state is unavailable rather than fabricated

#### Scenario: History preserves proven cloud contributions
- **WHEN** a visible session has recorded cloud contribution evidence
- **THEN** its existing contribution badge, focused explanation, and reveal actions remain reachable

### Requirement: History and Home present current-rule XP attribution
History SHALL present each evidence day's attributed XP with current-rule wording and a reachable undated remainder explanation. Home SHALL use the same projection for today's attributed XP. Unknown minutes SHALL remain unknown even when achievement XP is nonzero. Provenance/confidence qualifiers SHALL not imply historical award dates.

#### Scenario: Daily surfaces agree
- **WHEN** Home and History show today's attribution over the same inputs
- **THEN** their attributed XP values agree

#### Scenario: Unknown playtime with achievement credit
- **WHEN** an evidence-only date contributes achievement XP
- **THEN** the UI shows that XP beside unknown playtime without implying a played duration

#### Scenario: Undated explanation
- **WHEN** the player opens the accounting detail
- **THEN** imported/manual/undated unlock contributions are identified instead of folded into a date

### Requirement: History older-content actions preserve current interaction state
History SHALL page bounded calendar windows to its complete evidence floor while preserving expansion state, the current-day transition, timeline/list selection, and valid reveal-to-session actions. It SHALL not offer session expansion for an evidence-only day.

#### Scenario: Earlier data loaded
- **WHEN** the player loads another bounded window
- **THEN** existing expanded rows and valid cloud-session reveals remain stable

#### Scenario: Midnight transition
- **WHEN** today advances while History remains open
- **THEN** the current-day behavior is preserved and no new synthetic quest row appears

### Requirement: Circular game thumbnails in compact rows
Where games are represented as small thumbnails in a horizontal row rather than as list rows, the
system SHALL render those thumbnails as circles. This SHALL apply to the member thumbnails on Home's
collection cards and to the game thumbnails on History day tiles. Achievement icons SHALL remain
non-circular, so that a row of games and a row of achievements are distinguishable at a glance
without reading either.

Full-size game icons in list rows, game detail, and the most-played list SHALL be unaffected and
SHALL keep their existing shape.

#### Scenario: Collection teaser thumbnails are circular
- **WHEN** a Home collection card shows member thumbnails
- **THEN** each thumbnail is rendered as a circle

#### Scenario: History day thumbnails are circular
- **WHEN** a History day tile shows game thumbnails
- **THEN** each thumbnail is rendered as a circle

#### Scenario: Achievement icons stay distinguishable
- **WHEN** a surface shows both game thumbnails and achievement icons
- **THEN** the achievement icons are not circular, so the two rows are distinguishable by shape alone

#### Scenario: List rows unaffected
- **WHEN** a game is shown as a full list row, in game detail, or in the most-played list
- **THEN** its icon keeps its existing non-circular shape

#### Scenario: Thumbnail without artwork
- **WHEN** a game thumbnail has no artwork or its artwork fails to load
- **THEN** its themed fallback is rendered in the same circular shape rather than reverting to a
  square

### Requirement: History day game thumbnails
A History day tile SHALL show thumbnails of the games played on that day, in a horizontal row, so a
day can be identified without expanding it. The row SHALL show a bounded number of thumbnails and
SHALL indicate how many further games the day holds, following the same capped-with-overflow
treatment the day tile's achievement row already uses. Thumbnails SHALL be ordered consistently with
the day's expanded game list.

#### Scenario: Day tile shows its games
- **WHEN** a History day tile represents a day with one or more games played
- **THEN** the tile shows a horizontal row of those games' thumbnails without the day being expanded

#### Scenario: Thumbnail overflow
- **WHEN** a day holds more games than the row's cap
- **THEN** the row shows the capped number of thumbnails followed by a count of the remaining games

#### Scenario: Day with no games
- **WHEN** a History day tile represents a day with recorded progress but no games played
- **THEN** no thumbnail row is shown, rather than an empty row

#### Scenario: Thumbnail order matches the expanded list
- **WHEN** the user expands a day whose thumbnails are shown
- **THEN** the expanded game list begins with the games whose thumbnails were shown, in the same
  order

#### Scenario: Games and achievements distinguishable on one tile
- **WHEN** a day tile shows both game thumbnails and achievement icons
- **THEN** the two rows are visually distinct and separately identifiable

### Requirement: Analytics labels its denominators and date gaps
Analytics SHALL identify average playtime as an average per active day and label quest consistency with its evidenced denominator. Filtered chart days SHALL retain actual dates and disclose gaps visually on the time axis as well as accessibly.

#### Scenario: Current year or recent tracking start
- **WHEN** the selected calendar period contains future dates or dates before tracking began
- **THEN** windowed metrics use represented dates only and do not imply zero play or a failed quest on unsupported dates

#### Scenario: Active days only
- **WHEN** zero-minute dates are filtered between consecutive visible bars
- **THEN** the chart and accessible day inspection expose real dates and make the omitted interval apparent

#### Scenario: Estimate and coverage affect a metric
- **WHEN** a total includes estimated minutes, a quest metric has an outcome denominator, or a breakdown has insufficient evidence
- **THEN** an adjacent label marks included estimates, names the applicable quest scope and denominators, or states which evidence is unavailable
- **AND** the player can open accessible methodology or an estimate explanation for the qualified value

### Requirement: Lifetime figures are visually separate in Analytics
The Analytics screen SHALL group current and longest streaks and the all-time rarity breakdown separately from selected-period figures.

#### Scenario: Period changes while data loads
- **WHEN** the selected range changes before its data arrives
- **THEN** retained content identifies the range it describes and lifetime figures do not acquire the selected date label

### Requirement: Session start buckets disclose their attribution
The time-of-day view SHALL label its buckets as session-start attribution. It SHALL disclose that recorded session minutes are grouped by the local start hour and that minutes with no session start are absent from the clock breakdown.

#### Scenario: Overnight or timing-free play
- **WHEN** a recorded session crosses a clock bucket boundary or another date carries only recovered day-level minutes
- **THEN** the session stays grouped by its start hour and recovered minutes without a session stay outside the clock breakdown

### Requirement: Analytics screen
The system SHALL provide an Analytics screen, reachable as a top-level destination, that
summarizes the player's tracked play over a user-selected window using a playtime trend, a streak
summary, session and timing insights, an achievement-rarity breakdown, and a ranked games list.

The window SHALL be selected at the screen level and SHALL consist of a length and an anchor
period. The offered lengths SHALL include at least two weeks, 30 days, one month, 90 days, and one
year, and SHALL always include two weeks so that a figure comparable to Steam's own two-week
playtime is always available. Calendar lengths — one month and one year — SHALL denote calendar
periods, and rolling lengths — two weeks, 30 days, and 90 days — SHALL denote durations counted back
from the anchor's end. The length selection SHALL make clear which lengths are calendar periods and
which are rolling durations, since 30 days and one month otherwise appear interchangeable while
stepping differently.

The anchor SHALL be movable to earlier periods so previous months and years are reachable, and
SHALL default to the period ending today. Moving the anchor SHALL step by one calendar period for a
calendar length and by the selected length for a rolling length. The anchor SHALL NOT be movable
earlier than the period containing the earliest eligible canonical dated activity, including
credited dated allocations that precede the first timestamped session, so periods that no data could
ever populate are unreachable.

The window SHALL apply to every selected-period figure. The playtime trend, most-played-games
list, and count of quest-met days SHALL derive from eligible canonical dated activity, including
credited dated allocations. The session-insights summary and time-of-day pattern SHALL derive only
from recorded sessions in the window; when eligible dated activity exists but no sessions do, those
session-only insights SHALL be marked unavailable rather than presented as zero-valued activity.
The current streak, the longest streak, and the achievement-rarity breakdown SHALL NOT follow the
window — they are player-level and all-time figures respectively — and the screen SHALL make that
distinction evident rather than presenting them as describing the selected period. Every
selected-period figure SHALL derive from the same represented activity bounds, clipped to today and
the earliest eligible canonical dated activity where applicable.

The daily chart SHALL offer omitting zero-minute dates as a display option. The screen SHALL render from locally stored state for offline use and SHALL present an empty-period state only when no eligible canonical dated activity exists in the window. Credited dated allocations count as activity even when no timestamped session exists. The 90-day trend SHALL use weekly aggregates and the year trend SHALL use monthly aggregates. Shorter trends SHALL use one bar per represented local day except when the active-days-only option is selected. A daily trend SHALL mark the configured daily-quest threshold as a reference line. Quest-met labels SHALL use stored daily outcomes. The window summary SHALL show its quest-met day count and the lifetime section SHALL show current and longest streaks. The session-insights summary SHALL show the session count, the
average session length, and the longest session within the window. The time-of-day pattern SHALL
group recorded session minutes by local start hour into morning, afternoon, evening, and night and SHALL highlight the peak
bucket. The achievement-rarity breakdown SHALL show the count of unlocked achievements per rarity
tier as a stacked bar with a per-tier legend. The most-played-games list SHALL rank games by
tracked minutes within the window, distinct from the Library's lifetime playtime ordering, and
SHALL show at most five entries.

#### Scenario: Viewing analytics with data
- **WHEN** the Analytics screen is shown and eligible canonical dated activity exists within the
  selected window
- **THEN** the screen presents a period-appropriate playtime trend, a streak summary, and a most-played-games
  list, each derived from locally stored state

#### Scenario: Dated allocations without sessions
- **WHEN** the selected window contains credited dated allocations but no recorded sessions
- **THEN** the trend and combined Most Played list include those visible dated minutes and the session-only insights identify timing as unavailable

#### Scenario: Daily playtime chart
- **WHEN** a daily trend is shown with tracked minutes on one or more represented days
- **THEN** the chart draws one bar per represented local day in the window, subject to the active-days-only display option, with the bar height proportional to
  that day's tracked minutes, and a horizontal reference line at the configured daily-quest
  threshold. The chart includes readable max, midpoint, and baseline labels, sparse date labels for
  the window endpoints, and a legend identifying the quest threshold

#### Scenario: Quest threshold reference line
- **WHEN** a daily trend is shown and the daily-quest threshold is greater than zero
- **THEN** the chart draws a reference line at that threshold value and uses stored outcomes to
  identify quest-met days, including when Focus-only credit or missing evidence differs from bar totals

#### Scenario: Readable chart scale
- **WHEN** the daily playtime window contains a high-minute outlier
- **THEN** the chart uses a rounded ceiling with visible max, midpoint, and baseline labels so the
  remaining bars can be compared without an arbitrary peak value, while preserving proportional bar
  heights

#### Scenario: Inspecting a chart day
- **WHEN** the user taps a day in the daily playtime chart
- **THEN** that bar is visually selected and the chart presents the day's date, tracked minutes, and
  whether the configured daily goal was met

#### Scenario: Inspected day broken down by game
- **WHEN** the user taps a day in the daily playtime chart that has tracked minutes
- **THEN** the screen additionally lists the games played on that day and each game's tracked
  minutes on that day, ordered by minutes descending

#### Scenario: Inspecting a day with no tracked minutes
- **WHEN** the user taps a day in the daily playtime chart that has no tracked minutes
- **THEN** the day's date and zero total are presented without a game breakdown, rather than an
  empty list

#### Scenario: Distinguishing the chart baseline
- **WHEN** the daily playtime chart is shown
- **THEN** the zero-minute baseline is rendered as a visible solid axis beneath the bars and remains
  visually distinct from the dashed daily-goal reference line

#### Scenario: Selecting a window length
- **WHEN** the user selects a window length
- **THEN** the period-appropriate trend, most-played games, session insights, quest-met day count, and
  time-of-day pattern all update to describe that length, without requiring a network call

#### Scenario: Two-week length always offered
- **WHEN** the window length options are presented
- **THEN** a two-week option is among them, whichever anchor period is selected

#### Scenario: Moving the anchor to an earlier period
- **WHEN** the user moves the window anchor to an earlier period
- **THEN** every windowed figure describes that earlier period, derived from locally stored
  sessions, without requiring a network call

#### Scenario: Calendar length steps by calendar period
- **WHEN** a calendar length is selected and the user moves the anchor one period earlier
- **THEN** the window describes the immediately preceding calendar period in full, whatever its day
  count, rather than a fixed number of days back

#### Scenario: Rolling length steps by its own duration
- **WHEN** a rolling length is selected and the user moves the anchor one period earlier
- **THEN** the window describes the duration of that length immediately preceding the previous
  window, with no gap and no overlap

#### Scenario: Similar lengths step differently
- **WHEN** the user steps a 30-day window and a one-month window back from the same anchor
- **THEN** the 30-day window moves back exactly 30 days and the one-month window moves to the
  previous calendar month, and the length selection distinguishes the two

#### Scenario: Calendar periods of differing lengths
- **WHEN** the user steps a one-month window across months with different day counts
- **THEN** each window covers its whole calendar month, and every windowed figure describes exactly
  that month

#### Scenario: Anchor bounded by available history
- **WHEN** an earlier period precedes the earliest eligible canonical dated activity
- **THEN** the anchor cannot be moved to that period, rather than presenting a period that no data
  could populate

#### Scenario: Allocation precedes the first session
- **WHEN** an eligible credited dated allocation precedes the earliest timestamped session
- **THEN** the anchor can reach the period containing that allocation and cannot move earlier than it

#### Scenario: Anchor with no sessions inside available history
- **WHEN** the selected anchor period lies within available history but contains no sessions or
  other eligible canonical dated activity
- **THEN** the screen presents its empty state for that period, and the anchor remains movable back
  to a period that has eligible activity

#### Scenario: Streak summary
- **WHEN** the Analytics screen is shown
- **THEN** current and longest streak are grouped as lifetime figures and the quest-met day count appears with the selected-period insights

#### Scenario: Streaks do not follow the window
- **WHEN** the user moves the anchor to an earlier period
- **THEN** the current and longest streak continue to report the player's present counters, and are
  presented so they are not read as describing the selected period, while the quest-met day count
  describes that period

#### Scenario: Most-played games
- **WHEN** the Analytics screen is shown and one or more games have tracked minutes in the window
- **THEN** up to five games are listed, ordered by tracked minutes in the window descending, each
  with its name, icon, tracked minutes, and share of visible dated minutes in the window

#### Scenario: Most-played games distinct from lifetime playtime
- **WHEN** a game's lifetime Steam playtime greatly exceeds its tracked minutes in the window
- **THEN** it is ranked by its tracked minutes in the window, not by its lifetime playtime

#### Scenario: Session insights
- **WHEN** the Analytics screen is shown and one or more sessions exist in the window
- **THEN** the session-insights summary shows the number of sessions, the average session length,
  and the longest session within the window

#### Scenario: Time-of-day pattern
- **WHEN** the Analytics screen is shown and one or more sessions exist in the window
- **THEN** the time-of-day pattern groups recorded minutes by local session start into morning, afternoon, evening, and
  night, and highlights the bucket with the most minutes as the peak time

#### Scenario: Achievement rarity breakdown
- **WHEN** the Analytics screen is shown and one or more achievements are unlocked
- **THEN** the rarity breakdown shows each rarity tier's unlocked count as a segment of a stacked
  bar with a per-tier legend, using the same tier colors as the game-detail screen

#### Scenario: Rarity breakdown does not follow the window
- **WHEN** the user selects any window length or anchor
- **THEN** the achievement-rarity breakdown continues to describe all unlocked achievements, and is
  presented so it is not read as describing the selected period

#### Scenario: No tracked sessions in the window
- **WHEN** the Analytics screen is shown and no eligible canonical dated activity exists within the
  selected window
- **THEN** the screen presents an empty state explaining that analytics appear after playing and
  syncing, rather than showing empty charts or session-only distributions

#### Scenario: Offline rendering
- **WHEN** the Analytics screen is shown without network
- **THEN** it renders from the last stored state without blocking

#### Scenario: Not configured
- **WHEN** Steam credentials are not configured
- **THEN** the Analytics screen presents a not-configured state rather than empty charts

### Requirement: Analytics gives secondary insights clear scope
Analytics SHALL label windowed achievements and records with their selected-period scope and organize lifetime figures under a distinct heading. Secondary details SHALL be available through named accessible actions.

#### Scenario: Period and lifetime figures differ
- **WHEN** windowed achievement or record facts appear alongside lifetime streak or rarity figures
- **THEN** each identifies its actual scope, and the player can reach its supporting evidence without relying on color

#### Scenario: Estimates without usable timing evidence
- **WHEN** dated playtime exists but session timing or eligible finalized sessions are unavailable
- **THEN** the trend and rank retain supported playtime and the affected session or clock breakdown clearly indicates unavailable evidence

### Requirement: Achievement rarity drill-down
The achievement-rarity breakdown SHALL expand to list the twenty rarest unlocked achievements,
ordered from rarest to least rare, each identified by its game and achievement name with the
rarity figure that ordered it. The list SHALL order by the same percent that determined each
achievement's rarity tier, so an achievement's position and its displayed tier cannot disagree.
Fewer than twenty unlocked achievements SHALL list all of them rather than padding the list.

#### Scenario: Expanding the rarity breakdown
- **WHEN** the user selects the achievement-rarity breakdown
- **THEN** the twenty rarest unlocked achievements are listed, rarest first

#### Scenario: Rarity figure consistent with tier
- **WHEN** a listed achievement shows a rarity tier
- **THEN** the rarity figure shown beside it is the one that determined that tier, so the ordering
  and the tier agree

#### Scenario: Fewer than twenty unlocked achievements
- **WHEN** the player has fewer than twenty unlocked achievements
- **THEN** all of them are listed, rarest first, with no placeholder entries

#### Scenario: No unlocked achievements
- **WHEN** the player has no unlocked achievements
- **THEN** the breakdown does not offer an expansion, rather than expanding to an empty list

#### Scenario: Achievement identified by game
- **WHEN** the rarest achievements span more than one game
- **THEN** each listed achievement names the game it belongs to, so identically-named achievements
  from different games are distinguishable

#### Scenario: Collapsing the drill-down
- **WHEN** the user collapses the expanded list
- **THEN** the stacked bar and its per-tier legend are shown as before, unchanged

### Requirement: Import Steam history control
The system SHALL provide a control that lets the user import their historical Steam playtime,
and SHALL reflect whether history has already been imported so the action is clearly one-time.

#### Scenario: Offering the import
- **WHEN** the user has not yet imported historical playtime
- **THEN** the UI presents a control to import Steam history

#### Scenario: Reflecting completed import
- **WHEN** historical playtime has already been imported
- **THEN** the control reflects the imported state rather than offering the import again as if unused

#### Scenario: Communicating the effect before importing
- **WHEN** the user is about to import history
- **THEN** the UI indicates that importing counts past playtime toward XP and is a one-time action

#### Scenario: Resetting a completed import
- **WHEN** historical playtime has been imported
- **THEN** the UI offers a control to reset the import, and after resetting the import is
  offered again

### Requirement: Notification permission requested in-app
On platform versions that require a runtime grant for posting notifications, the app SHALL request
that permission from within the app, so notification-bearing features work on a fresh install
without the user locating a system settings toggle unaided.

#### Scenario: Permission not yet granted
- **WHEN** the app runs on a platform version requiring a runtime notification grant and the
  permission has not been granted or denied
- **THEN** the app requests it

#### Scenario: Permission granted
- **WHEN** the notification permission is granted
- **THEN** the ongoing now-playing notification is posted and updated as specified

#### Scenario: Permission denied
- **WHEN** the user denies the notification permission
- **THEN** the app continues to function, presence tracking is unaffected, and no notification is
  posted

#### Scenario: Permission not re-requested
- **WHEN** the user has already responded to the request
- **THEN** the app does not repeatedly prompt on subsequent launches

### Requirement: Streak-broken acknowledgement on Home
When a streak the player had built ends, Home SHALL present a one-time acknowledgement naming the
length that was lost, shown once and not again for that break. The acknowledgement SHALL be
dismissible, SHALL NOT block the rest of Home, and SHALL NOT appear for a player who has never held
a streak.

#### Scenario: Break acknowledged once
- **WHEN** a streak of 14 days ends and the player next opens Home
- **THEN** an overlay states that the streak was broken and names its length

#### Scenario: Not shown again for the same break
- **WHEN** the player has dismissed the streak-broken overlay and returns to Home, including after
  the app process has been killed and relaunched
- **THEN** the overlay is not shown again for that break

#### Scenario: A later break is acknowledged separately
- **WHEN** the player rebuilds a streak and it later breaks again
- **THEN** the overlay is shown once for the new break, naming the new length

#### Scenario: Never held a streak
- **WHEN** a player who has never reached a streak of at least one day opens Home
- **THEN** no streak-broken overlay is shown

#### Scenario: Not shown for a rule change
- **WHEN** the player raises the daily quest goal so that the current streak recomputes to zero
- **THEN** no streak-broken overlay is shown, because the streak was not lost through play

#### Scenario: Home remains usable
- **WHEN** the streak-broken overlay is shown
- **THEN** the rest of Home remains reachable, and dismissing the overlay requires no confirmation

#### Scenario: Reduced motion honored
- **WHEN** the system indicates that animations should be reduced or disabled
- **THEN** the overlay appears without motion and its message remains fully legible

### Requirement: Surfaces agree on a session's date
Every surface that presents play activity by date — history, daily progress, quest status,
streaks, and analytics — SHALL use the same attribution rule for timestamped sessions and explicit frozen dates for unknown-time allocations, so that the same session is
never shown under one date on one surface and counted toward another date elsewhere.

#### Scenario: Midnight-crossing session in history and progress
- **WHEN** a session that crossed local midnight is displayed
- **THEN** history groups it under the same date whose daily progress its minutes were
  credited to

#### Scenario: Quest and history agree
- **WHEN** a session's minutes satisfy a day's quest
- **THEN** that is the same day the session appears under in history

#### Scenario: Analytics agree
- **WHEN** per-day totals are presented in analytics
- **THEN** they reconcile with the dates history shows for the same sessions

#### Scenario: Unknown-time activity agrees across surfaces
- **WHEN** a recovery allocation contributes to a date's quest
- **THEN** History, Analytics, game breakdowns and daily totals show those same minutes on that date

### Requirement: Committed actions are felt as well as seen
Surfaces that commit a consequence SHALL accompany the outcome with the corresponding haptic
intent, alongside - never instead of - their existing visible result. This covers saving a rule
change, applying a restore, deleting a snapshot, switching the live monitor, and entering or
leaving Library selection mode.

#### Scenario: Rule change saved
- **WHEN** the player confirms a rule change and it is persisted
- **THEN** the success intent is delivered as the confirmation closes, and the existing visible
  result is unchanged

#### Scenario: Restore applied
- **WHEN** the player confirms a restore and it completes
- **THEN** the success intent is delivered once

#### Scenario: Snapshot deleted
- **WHEN** the player deletes a snapshot
- **THEN** the success intent is delivered once

#### Scenario: Live monitor switched
- **WHEN** the player turns the live monitor on or off
- **THEN** the toggle intent is delivered once

#### Scenario: Selection mode entered
- **WHEN** the player long-presses a Library row to enter selection mode
- **THEN** the toggle intent is delivered once, and the long-press gesture behaves as before

#### Scenario: Sync failure
- **WHEN** a sync the player initiated fails
- **THEN** the refusal intent is delivered once, alongside the existing error presentation

#### Scenario: Browsing remains silent
- **WHEN** the player navigates between destinations, opens a game, filters, sorts, or changes
  display density
- **THEN** no haptic feedback is delivered

#### Scenario: Feedback never replaces the visible result
- **WHEN** any committed action delivers haptic feedback
- **THEN** the action's outcome remains fully determinable without it

### Requirement: Durable local-first Steam image resolution
Every Steam image URL rendered by Backlogium SHALL first resolve to its valid durable downloaded
copy when one exists and SHALL otherwise retain the existing on-the-fly network-loading path. This
resolution SHALL apply consistently to profile avatars, game icons, game artwork, achievement
icons, history thumbnails, Home imagery, and game-detail accent extraction.

#### Scenario: Durable copy exists
- **WHEN** a UI surface requests a Steam image URL with a valid downloaded file
- **THEN** the image is read from the durable local file without requiring network access

#### Scenario: Durable copy is absent
- **WHEN** a UI surface requests a Steam image URL without a valid downloaded file
- **THEN** the existing on-the-fly loader requests the original URL

#### Scenario: Durable copy cannot be read or decoded
- **WHEN** a supposedly stored local asset fails during image loading
- **THEN** its manifest entry is invalidated
- **AND** the loader retries the original remote URL before presenting the existing failure state

#### Scenario: Device is offline with stored assets
- **WHEN** the device is offline and valid downloaded copies exist for requested Steam images
- **THEN** those images render from local storage

#### Scenario: Device is offline without a stored asset
- **WHEN** the device is offline and no valid local copy exists for a requested Steam image
- **THEN** the current themed loading or failure treatment remains intact

### Requirement: Existing artwork fallback behavior is preserved
Local-first resolution SHALL operate per URL without changing the existing ordered Steam artwork
candidate lists, layout geometry, placeholders, or themed all-candidates-failed states.

#### Scenario: Primary horizontal artwork is unavailable
- **WHEN** `header.jpg` has neither a usable durable copy nor a successful remote response
- **THEN** the loader continues through `library_hero.jpg`, `capsule_616x353.jpg`, `hero_capsule.jpg`, and `library_600x900.jpg` in the existing order

#### Scenario: Primary grid artwork is unavailable
- **WHEN** `hero_capsule.jpg` has neither a usable durable copy nor a successful remote response
- **THEN** the loader continues through `library_hero.jpg`, `library_600x900.jpg`, `header.jpg`, and `capsule_616x353.jpg` in the existing order

#### Scenario: Local fallback succeeds
- **WHEN** a primary artwork candidate fails but a later candidate has a valid durable copy
- **THEN** the later candidate renders from local storage with the existing surface geometry

#### Scenario: Every local and remote candidate fails
- **WHEN** no artwork candidate can be loaded from durable storage or the network
- **THEN** the existing generic game fallback is shown without a broken-image placeholder

### Requirement: Recency badge on game surfaces
Where a game carries a recency state, the system SHALL present that state as a symbol on the game's
Library row or grid cell, on its detail screen, and on Home's game surfaces. The symbol SHALL be
shown at every display density, SHALL identify its state to accessibility services by name, and
SHALL NOT displace or obscure the currently-playing signal or the selection indicator.

#### Scenario: Badge on a Library row
- **WHEN** the Library shows a game carrying a recency state as a row
- **THEN** the row presents that state's symbol

#### Scenario: Badge in a grid cell
- **WHEN** the Library shows a game carrying a recency state in a grid
- **THEN** the cell presents that state's symbol

#### Scenario: Badge survives the densest grid
- **WHEN** a game carrying a recency state is shown at the densest display density
- **THEN** its symbol is still presented

#### Scenario: Badge on game detail
- **WHEN** the detail screen is opened for a game carrying a recency state
- **THEN** that state's symbol is presented in the screen's header

#### Scenario: Badge on Home
- **WHEN** Home presents a game carrying a recency state
- **THEN** that state's symbol is presented on that game's surface

#### Scenario: Game with no state
- **WHEN** a game carries no recency state
- **THEN** no symbol is presented and its layout is otherwise unchanged

#### Scenario: One symbol at a time
- **WHEN** a game is presented on any surface
- **THEN** at most one recency symbol is shown

#### Scenario: Symbol is named
- **WHEN** a recency symbol is reached by an accessibility service
- **THEN** the state it represents is announced by name

#### Scenario: Coexistence with selection
- **WHEN** a badged game is shown in a grid while selection mode is active
- **THEN** both the selection indicator and the recency symbol are visible and neither obscures the
  other

#### Scenario: Coexistence with currently-playing
- **WHEN** a badged game is currently being played
- **THEN** the currently-playing signal remains fully legible

### Requirement: Newly acquired games banner on Home
Home SHALL present the announcement of newly acquired games as a non-modal banner reporting how many
arrived and naming at least one, offering an action that opens the Library and an action that
dismisses it. Home SHALL remain usable while the banner is shown.

#### Scenario: Banner shown after an acquisition
- **WHEN** Home is shown while an unexpired, undismissed acquisition announcement exists
- **THEN** a banner reports how many games arrived and names at least one of them

#### Scenario: Home remains usable
- **WHEN** the banner is shown
- **THEN** the rest of Home can still be scrolled and interacted with

#### Scenario: Viewing the games
- **WHEN** the user activates the banner's view action
- **THEN** the Library is opened

#### Scenario: Dismissing the banner
- **WHEN** the user dismisses the banner
- **THEN** it is removed and is not shown again for that set of games

#### Scenario: Banner absent when nothing was acquired
- **WHEN** Home is shown and no unexpired announcement exists
- **THEN** no banner is presented and Home's layout is unchanged

#### Scenario: Many games acquired
- **WHEN** more games arrived than the banner names individually
- **THEN** it names some and reports the number of remaining ones

### Requirement: A game's source is indicated where it matters
Game detail SHALL indicate that a game is family-shared, and the Library SHALL make the
distinction perceptible without relying on colour alone. The indication SHALL be subordinate to the
game's own identity rather than competing with it, and SHALL be absent for owned games.

#### Scenario: Shared game on game detail
- **WHEN** a family-shared game's detail is viewed
- **THEN** it is identified as played through Family Sharing

#### Scenario: Shared game in the Library
- **WHEN** a family-shared game appears in a Library list
- **THEN** its source is perceptible from the row without depending on colour alone

#### Scenario: Owned games carry no marking
- **WHEN** an owned game is viewed anywhere
- **THEN** no source indication is shown, and it is presented exactly as it is today

#### Scenario: The marking does not dominate
- **WHEN** a family-shared game is presented
- **THEN** its artwork and name remain the primary identity, and the source reads as secondary

### Requirement: Shared games are represented in Analytics
The Analytics screen SHALL account for family-shared games in its totals and SHALL allow their
contribution to be distinguished from that of owned games. Where a metric is undefined for a game
the system SHALL exclude it rather than counting it as zero.

#### Scenario: Shared playtime included
- **WHEN** analytics are computed over a period in which a family-shared game was played
- **THEN** its tracked playtime is included in the totals

#### Scenario: Contribution distinguishable
- **WHEN** the player views analytics
- **THEN** the contribution of family-shared games can be told apart from that of owned games

#### Scenario: Undefined metrics exclude rather than zero
- **WHEN** a metric cannot be computed for a game, such as achievement completion where Steam
  reports no achievements
- **THEN** that game is excluded from the metric rather than contributing a zero that would lower
  an average

### Requirement: Achievement surfaces follow what Steam reports
Where Steam reports achievement progress for a family-shared game, the existing achievement,
rarity, and standing surfaces SHALL present it as for any other game. Where neither a catalogue nor player achievement data is available, the game SHALL be presented without an empty or zeroed progress surface. A positive catalogue SHALL remain browsable when personal progress is unavailable, without inventing completion, rarity standing, or earned XP.

#### Scenario: Achievements available for a shared game
- **WHEN** Steam reports achievement progress for a family-shared game
- **THEN** achievements, rarity tiers, and rarity standing are presented as for an owned game

#### Scenario: No achievement data
- **WHEN** neither catalogue nor player achievement data is available for a family-shared game
- **THEN** no achievement surface is shown for it, and no empty or zeroed surface appears in its
  place

#### Scenario: Rarity XP unaffected
- **WHEN** achievements are reported for a family-shared game and unlocked
- **THEN** they contribute rarity-tiered XP on the same terms as an owned game's

#### Scenario: Shared catalogue without personal progress
- **WHEN** Steam supplies objectives for a shared game but no usable player progress
- **THEN** game detail shows the catalogue with personal progress unavailable and no fabricated completion or XP

### Requirement: Derived collections in the Collections screen
The Collections screen SHALL present derived collections as a group distinct from custom
collections, so the two are never mistaken for one another. Opening one SHALL show its members
using the same presentation custom collections use, without offering any management action.

#### Scenario: Both kinds present
- **WHEN** the player has custom collections and derived collections with members
- **THEN** both appear, visually grouped so that which is which is unambiguous

#### Scenario: Viewing members
- **WHEN** the player opens a derived collection
- **THEN** its member games are presented as they are in a custom collection, and each game remains
  openable

#### Scenario: No management affordances
- **WHEN** a derived collection is open
- **THEN** nothing is offered to add, remove, reorder, rename, restyle, or delete it

#### Scenario: Custom collection behaviour unchanged
- **WHEN** derived collections are present
- **THEN** custom collections' creation, ordering, modes, accents, and management behave exactly as
  they do today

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

### Requirement: Derived collection visibility control
The Collections screen SHALL let the player hide and unhide each derived collection individually,
from the screen where the effect is visible.

#### Scenario: Hiding from the Collections screen
- **WHEN** the player hides a derived collection
- **THEN** it disappears from the screen and the choice persists across restarts

#### Scenario: Hidden lists remain reachable to unhide
- **WHEN** derived collections have been hidden
- **THEN** the player can still reach a control that restores them

#### Scenario: Visibility does not affect custom collections
- **WHEN** every derived collection is hidden
- **THEN** custom collections are presented exactly as they are today

### Requirement: Wishlist section
The Library SHALL present the player's wishlisted games in a Wishlist tab beside a Your games tab,
with their artwork, name, current price, and any active discount. The wishlist SHALL be reachable in
one action from Library without displacing the owned-library lists: no wishlist content SHALL appear
within Your games. Wishlist entries SHALL be visually distinguishable from owned games so the two
are never mistaken for one another. Its entries SHALL follow the Library's own density control
rather than keeping a presentation of their own.

#### Scenario: Viewing the wishlist
- **WHEN** the player selects the Wishlist tab
- **THEN** their wishlisted games are listed with artwork, name, and price where one is available

#### Scenario: Focus leads Your games
- **WHEN** the player views Your games with a configured wishlist of any size
- **THEN** no wishlist entry, count, or header precedes or follows the owned sections, and Focus is
  the first section after Library's controls

#### Scenario: Tabs offered only with a wishlist source
- **WHEN** Steam credentials are not configured
- **THEN** Library shows no tab row and presents the owned library alone

#### Scenario: Independent scroll position
- **WHEN** the player scrolls one tab, switches to the other, and switches back
- **THEN** each tab resumes at its own previous position

#### Scenario: Discount shown
- **WHEN** a wishlisted game is discounted
- **THEN** the entry shows the discounted price and that a discount is active

#### Scenario: Discount at the densest layout
- **WHEN** the Library is at its most compact density
- **THEN** the discounted price is still shown, and the discount is conveyed by the price's own
  treatment rather than spelled out, while remaining available to assistive technology

#### Scenario: Not mistaken for owned games
- **WHEN** wishlist entries are presented
- **THEN** they are distinguishable from owned-library entries without relying on colour alone

#### Scenario: Density applies to the wishlist too
- **WHEN** the player changes the Library between its list and grid densities
- **THEN** wishlist entries change with it, and remain distinguishable from owned entries at every
  density, by whatever means that density affords

#### Scenario: Owned lists unaffected
- **WHEN** the wishlist tab exists
- **THEN** the owned-library lists, their sorting, grouping, density, and search behave exactly as
  they do today within Your games

#### Scenario: Owned-only controls stay with owned games
- **WHEN** the player views the Wishlist tab
- **THEN** genre, HLTB coverage, Family Shared, and ready-to-play filters and owned-game
  multi-select are not offered there, and any such filters active on Your games remain set for
  when the player returns

#### Scenario: Empty owned library does not hide the wishlist
- **WHEN** Steam credentials are configured, the wishlist has entries, and the owned library is empty
- **THEN** the Wishlist tab remains reachable while Your games still explains that no games have
  been loaded yet

#### Scenario: Wishlist games absent from library statistics
- **WHEN** any library count, completion figure, or analytic is computed
- **THEN** wishlisted games contribute to none of them

### Requirement: Wishlist entry states
Each wishlist entry SHALL convey the state of its price: current, retained from an earlier
observation with its date, unavailable, or not yet observed. Whenever an amount is shown, its
observation date SHALL be shown with it at every Library density. No state SHALL be rendered in a
way that could be read as a price.

#### Scenario: Current price
- **WHEN** prices were just refreshed
- **THEN** the entry shows its price and the date it was observed

#### Scenario: A price is set apart from the entry's other text
- **WHEN** an entry has a price to show
- **THEN** that amount is presented distinctly from the entry's other text, and a state carrying
  no amount is not given the same treatment

#### Scenario: Retained price
- **WHEN** the shown price was observed earlier
- **THEN** the entry states when it was observed

#### Scenario: No price available
- **WHEN** Steam reports no price for the game
- **THEN** the entry says the price is unavailable rather than showing a zero, dash, or blank

#### Scenario: Not yet observed
- **WHEN** no price has ever been observed for the game
- **THEN** the entry claims no price

### Requirement: Wishlist empty and unavailable states
The section SHALL distinguish an empty wishlist from one that could not be read, and SHALL explain
the latter.

#### Scenario: Empty wishlist
- **WHEN** the player's wishlist has no games
- **THEN** the section says so

#### Scenario: Unreadable wishlist
- **WHEN** the wishlist cannot be retrieved
- **THEN** the section says it is unavailable and why, rather than appearing empty

#### Scenario: Retained entries during unavailability
- **WHEN** the wishlist cannot be refreshed but entries were previously retrieved
- **THEN** those entries remain listed with their dated prices

### Requirement: The History current day expands when it becomes current
The History screen SHALL expand the current day by default whenever the current day changes,
not only on first composition. When the local date advances while the screen is composed or
retained — across midnight, or on resume after midnight — the newly current day SHALL be
expanded.

The screen SHALL track **which** date it auto-expanded rather than whether it has
auto-expanded at all. A one-time flag cannot satisfy this requirement, because a second
current day arrives after the flag is already set.

The player's own choices SHALL still hold: manually collapsing the current day SHALL survive
unrelated state emissions, and SHALL NOT be undone by data arriving for that same day. Only a
change of which date is current SHALL trigger a further auto-expansion.

#### Scenario: Date advances while the screen is composed
- **WHEN** the local date advances past midnight while the History screen is composed
- **THEN** the newly current day is expanded

#### Scenario: Resumed after midnight
- **WHEN** the History screen is backgrounded before midnight and resumed after it, with the
  destination retained
- **THEN** the newly current day is expanded rather than rendering collapsed

#### Scenario: Manual collapse of the current day sticks
- **WHEN** the player collapses the current day and further history data arrives for it
- **THEN** it stays collapsed, because the auto-expansion applies to a date becoming current
  and not to every emission

#### Scenario: Earlier days remain collapsed
- **WHEN** a new current day is auto-expanded
- **THEN** the day that was previously current is not force-collapsed or force-expanded by
  this rule, and earlier days remain as the player left them

#### Scenario: First open is unchanged
- **WHEN** the History screen is opened
- **THEN** the current day is expanded and all earlier days are collapsed, exactly as before

### Requirement: Unconfigured-state guidance names the surface that hosts the action
Where a screen presents an unconfigured or empty state that tells the player to perform an
action elsewhere in the app, it SHALL name the surface that currently hosts that action.
Guidance SHALL NOT name a surface from which the control has been moved or removed.

This applies to every screen reachable while unconfigured. Bottom navigation remains
available before credentials are configured, so these states are not unreachable leftovers —
they are the first thing a new player reads.

Where such guidance can be reached, it SHALL be verifiable against the surface that actually
owns the control, so that moving an administration control does not silently leave a trail of
instructions to a place it no longer is.

#### Scenario: Steam account guidance names the account surface
- **WHEN** the Library, History, or Analytics screen is shown while Steam credentials are not
  configured
- **THEN** its guidance directs the player to Settings and the Steam account entry that hosts credential configuration

#### Scenario: Guidance is reachable and therefore load-bearing
- **WHEN** the app is opened without configured credentials
- **THEN** these screens are reachable through navigation, so their guidance is treated as
  product copy rather than as an unreachable remnant

#### Scenario: Home is not named as an administration surface
- **WHEN** any unconfigured-state guidance is presented
- **THEN** it does not instruct the player to configure an account from Home, which carries
  progress content only

### Requirement: Gap-plan builder entry and setup
The system SHALL expose the gap-plan builder as a pushed experience reachable from Home and the
Collections surface rather than as a new bottom navigation destination. Setup SHALL collect an
anticipated title, future target date, Story or Completionist intent, and whether unplayed and
already-started games may be included. When Personal Pace is learning, setup SHALL collect a
positive total-hours budget and explain why it is needed.

#### Scenario: Open from Home
- **WHEN** the player activates the gap-planning entry on Home
- **THEN** the setup surface opens without changing the bottom navigation destinations

#### Scenario: Open from Collections
- **WHEN** the player activates the gap-planning entry on the Collections surface
- **THEN** the same setup behavior opens

#### Scenario: Reliable pace setup
- **WHEN** Personal Pace is reliable
- **THEN** setup identifies recent tracked activity as the capacity source and does not require manual hours

#### Scenario: Learning pace setup
- **WHEN** Personal Pace is learning
- **THEN** setup explains that tracked history is insufficient and requires a positive one-off total-hours budget

### Requirement: Three single-game suggestions
The result surface SHALL present exactly three suggestions — Relaxed, Balanced, and Full — one game
each. It SHALL state the request's full forecast capacity once for all three, and each SHALL then
show its own share of that capacity, its pick's selected-basis remaining time, and its capacity
source. A tier that plans below full capacity SHALL make the withheld portion visible rather than
presenting its reduced share as all the time the player has.

Each pick SHALL show the facts that let the player judge it without leaving the surface: Store
genres, Steam review description with review count, and current player count for a multiplayer pick.
Missing HLTB coverage, ratings, genres, or live counts SHALL be disclosed or omitted without
rendering a false zero and without blocking otherwise valid suggestions.

#### Scenario: Three picks presented
- **WHEN** generation succeeds
- **THEN** the result distinguishes Relaxed, Balanced, and Full, each offering one game of a
  different length

#### Scenario: Withheld capacity stays visible
- **WHEN** the Relaxed tier uses 70% of the forecast capacity
- **THEN** the surface shows both that tier's own share and the full forecast capacity, so the
  deliberately withheld time is not presented as unavailable

#### Scenario: Pick facts are shown
- **WHEN** a pick has cached genres, a cached review summary, and an available player count
- **THEN** its card presents all of them alongside its remaining time

#### Scenario: Incomplete HLTB coverage
- **WHEN** library games were excluded because the selected estimate is missing
- **THEN** the result states that suggestion coverage is incomplete without treating those games as short or complete

#### Scenario: Offline result
- **WHEN** the device is offline
- **THEN** locally selected picks render immediately, unavailable live facts are omitted or identified as unavailable, and no blocking network error replaces them

#### Scenario: Family-shared suggestion
- **WHEN** a family-shared game is suggested
- **THEN** the game is visibly identified as family-shared

#### Scenario: A tier with nothing that fits
- **WHEN** no eligible game fits a tier's share of capacity
- **THEN** that tier says so and the other tiers still present their picks

### Requirement: Recommendations are read at a glance
The result SHALL read as a recommendation the player is being offered, not as a description of a
gap, and SHALL be legible without reading prose. All three recommendations SHALL be simultaneously
visible on a typical phone screen without scrolling, which means the setup inputs SHALL collapse to
a summary once a result exists rather than continuing to occupy the surface above it.

Each recommendation SHALL occupy its own bounded, outlined card, so the region that responds to a
touch is visible before it is touched rather than appearing only as a highlight once it is.

Quantities that exist in proportion to one another — a tier's share against the full forecast, and a
started game's progress against its estimate — SHALL be shown as proportional indicators rather than
stated as separate sentences. A single indicator SHALL be able to carry the full forecast, the
tier's share of it, the withheld remainder, and the pick's own length together.

Every factual indicator SHALL lead with an icon and carry the shortest form of its value that
remains unambiguous. Review standing SHALL additionally be conveyed by colour, derived from the
ratio of positive to total reviews rather than by matching the review description's words, because
that description is localized text and a word match would silently mis-colour every non-English
response.

#### Scenario: All three fit one screen
- **WHEN** a result is generated on a typical phone screen
- **THEN** all three recommendations are visible at once, and the setup inputs are collapsed to a
  summary that can be reopened to change them

#### Scenario: A card's bounds are visible before it is touched
- **WHEN** the player looks at a recommendation without touching it
- **THEN** the card carries a visible outline marking the region that will respond

#### Scenario: Proportions are drawn, not narrated
- **WHEN** a tier plans below the full forecast capacity
- **THEN** its share, the withheld remainder, and the pick's own length are carried by one
  proportional indicator rather than by separate sentences stating each figure

#### Scenario: Review standing is coloured by ratio
- **WHEN** a pick's cached review summary reports mostly positive, mixed, or mostly negative counts
- **THEN** its review indicator is coloured to match that standing, and the colour follows the
  positive-to-total ratio rather than the wording of the description

#### Scenario: A matched genre stands out
- **WHEN** a pick matches a genre the player has recently been playing
- **THEN** the genre itself is emphasised within the statement rather than reading as ordinary text

### Requirement: Inspect a suggestion without leaving the surface
Activating a suggestion SHALL open a compact game-detail overlay over the gap-plan surface, using
the same partial-height overlay treatment the Collection surface uses for its own game detail. The
overlay SHALL leave part of the gap-plan result visible above it, SHALL be dismissible by its own
control and by system back, and both SHALL return to the result with its picks unchanged. Opening or
dismissing the overlay SHALL NOT reroll, regenerate, or otherwise alter the suggestions.

#### Scenario: Open a suggestion's detail
- **WHEN** the player activates a suggested game's card
- **THEN** a partial-height game-detail overlay rises over the gap-plan result, which remains partly visible above it

#### Scenario: Dismiss returns to the same picks
- **WHEN** the player dismisses the overlay by its control or by system back
- **THEN** the gap-plan result returns with exactly the same three picks it had before

#### Scenario: Inspection is not a reroll
- **WHEN** the player opens and closes several suggestions in turn
- **THEN** no suggestion changes as a result

### Requirement: Rebuilding produces a visibly different result
The result surface SHALL offer exactly one control that produces a new set of suggestions, and
activating it SHALL change the picks whenever the eligible pool allows a different set. The surface
SHALL NOT present two controls for the same action, and SHALL NOT offer a control whose activation
leaves the result unchanged without saying why.

#### Scenario: Rebuild rerolls
- **WHEN** the player activates the rebuild control and more eligible candidates exist than those shown
- **THEN** a different set of three picks replaces the previous one

#### Scenario: Rebuild cannot vary
- **WHEN** the eligible pool is too small to produce a different set
- **THEN** the surface says so rather than appearing to have ignored the action

#### Scenario: Inputs change while a result is open
- **WHEN** recommendation inputs change while an unaccepted result is open
- **THEN** the displayed picks remain stable until the player rebuilds

### Requirement: Save an accepted suggestion
Each tier with a pick SHALL offer an explicit action to review it and create a deadline collection.
The confirmation SHALL show the generated collection name, target date, HLTB basis, and the game it
will contain. A successful save SHALL navigate to or expose the created collection; a failed save
SHALL stop its busy indication and keep the suggestion available for retry.

#### Scenario: Confirm save
- **WHEN** the player confirms the reviewed details
- **THEN** the accepted pick is submitted for atomic deadline-collection creation

#### Scenario: Save succeeds
- **WHEN** deadline-collection creation succeeds
- **THEN** the stable created collection becomes available through the normal collection experience

#### Scenario: Save fails
- **WHEN** deadline-collection creation fails
- **THEN** the UI reports the failure, becomes interactive again, and retains the accepted suggestion for retry

### Requirement: History distinguishes current and earlier activity
History SHALL label the current-day group and earlier-day groups according to their actual role. Expandable day and game rows SHALL expose their expanded state and named expand/collapse actions to assistive technology.

#### Scenario: Current day and earlier history
- **WHEN** History contains today and one or more earlier days
- **THEN** the current day is presented as the current activity group and earlier days appear under an earlier-history heading rather than a generic daily-stats label

#### Scenario: Accessible day expansion
- **WHEN** assistive technology focuses an expandable day
- **THEN** it announces the date, played-time summary, quest state, expanded state, and a named expand or collapse action

#### Scenario: Accessible game expansion
- **WHEN** assistive technology focuses an expandable game inside a day
- **THEN** it announces the game, played time, expanded state, and a named expand or collapse action

### Requirement: History explains session measurement
History SHALL provide concise contextual help through a labeled question-mark button at the trailing edge of the History title. The help SHALL explain that session starts are approximate and tracked session minutes can differ from Steam lifetime-counter changes.

#### Scenario: Requesting measurement help
- **WHEN** the player opens the History measurement explanation
- **THEN** the app explains the poll-quantized start time and tracked-minute semantics without implying data loss or an exact start-end interval

#### Scenario: Scanning the screen heading
- **WHEN** History opens
- **THEN** the help button takes the place of the persistent explanation below the title and opens the explanation on activation

### Requirement: Analytics leads with an interpretable insight
Analytics SHALL show the compact period selector, one primary playtime summary for the selected period with a comparable change when supported, and the trend before secondary chart configuration and insights. It SHALL visually distinguish selected-window figures from all-time figures. Essential insight meaning and its actual displayed period SHALL be visible as text as well as accessible semantics. A featured game's identity and minutes SHALL be visibly scoped to that game, while whole-period totals SHALL be labelled as covering all eligible visible games. Artwork SHALL NOT imply that the featured game owns aggregate figures, is currently being played, or has been completed without evidence.

#### Scenario: Window contains activity
- **WHEN** Analytics has tracked activity in the selected window
- **THEN** the first analytical summary names the dominant useful fact from that window, such as total play, active-day pattern, leading game, or change from the immediately preceding comparable window

#### Scenario: Window contains no activity
- **WHEN** the selected window has no tracked activity
- **THEN** Analytics states that directly, retains period navigation, and does not present all-time achievements or streaks as if they described the empty window

#### Scenario: Featured game and aggregate totals
- **WHEN** the headline features the leading game with artwork and its minutes
- **THEN** visible text identifies its most-played role and displayed period, and the aggregate figures identify their all-games scope separately

#### Scenario: Current calendar period
- **WHEN** a current month or year is only partly elapsed
- **THEN** overview context identifies the represented dates through today without implying future days contributed to activity figures

#### Scenario: Window is changing
- **WHEN** the selected period changes while new figures are loading
- **THEN** retained figures, featured identity/artwork, and scope labels remain attached to the same prior snapshot with an updating state until the replacement snapshot is available

#### Scenario: Standard phone opens Analytics
- **WHEN** a selected period with activity opens at standard phone sizing and default text
- **THEN** the period control, primary playtime insight, and trend are visible in the first viewport
- **AND** the fixed-week Momentum card follows the selected-period overview and trend

#### Scenario: Narrow phone uses enlarged text
- **WHEN** Analytics is shown at 360 dp with 130% text
- **THEN** the period and chart controls use short labels and wrap or stack as needed while their actions, scope, and selected states remain readable and reachable

### Requirement: Featured-game presentation preserves evidence and fallback behavior
Analytics SHALL bind featured identity, artwork, recorded minutes, and displayed scope to the same eligible leading game and snapshot. Missing artwork SHALL preserve the textual identity and meaning. A comparison or no-data headline SHALL NOT retain a stale featured-game panel. Existing deterministic headline priority and ranking, hidden-game exclusions, stored arithmetic, session attribution, and external request behavior SHALL remain unchanged.

#### Scenario: Game artwork unavailable
- **WHEN** the featured game's artwork cannot be loaded
- **THEN** its name, most-played role, minutes, and period remain legible with the established artwork fallback

#### Scenario: Equal leading totals
- **WHEN** multiple games tie under the existing deterministic ranking
- **THEN** the selected game's identity and artwork match its displayed minutes and the presentation makes no unsupported unique-leader claim

#### Scenario: Different headline type
- **WHEN** a comparable-period or empty-window headline replaces a leading-game headline
- **THEN** no stale artwork or game-specific minutes remain attached to its aggregate statement

### Requirement: Analytics scope is readable across accessibility contexts
Visible labels and accessibility descriptions SHALL convey the same featured-game, all-games, selected-period, and lifetime scopes. Localized period text and quantities SHALL remain readable on narrow screens with larger fonts and in both themes. Scope SHALL NOT depend solely on artwork, color, or an explanation available only to assistive technology.

#### Scenario: Screenshot or sighted inspection
- **WHEN** the overview is read without opening an explanation or using a screen reader
- **THEN** the featured game's role and the aggregate figures' scope are still understandable

#### Scenario: Large fonts and assistive technology
- **WHEN** text size is increased or the overview is read by assistive technology
- **THEN** essential scope labels remain available and describe the same facts

### Requirement: Analytics chart inspection is accessible without precise touch
Every represented day SHALL be inspectable through explicit date navigation or the activity calendar and accessible semantics. The trend SHALL derive its highlight from the inspected date. In a daily trend with active-days-only enabled, an inspected zero-minute date SHALL retain its selection and show a labeled, accessible selected-gap marker on the filtered axis. Chart meaning SHALL also be available as text, including the selected bucket when grouped and the date, minutes, goal state, and per-game breakdown directly beneath the trend.

#### Scenario: Inspect next day
- **WHEN** the player activates the next-day control and a later represented date exists in the current group or daily navigation
- **THEN** the next represented date, including a quiet date, becomes selected and its date, minutes, goal state, and game breakdown are updated and announced

#### Scenario: Inspect previous day
- **WHEN** the player activates the previous-day control and an earlier represented date exists in the current group or daily navigation
- **THEN** the preceding represented date, including a quiet date, becomes selected and its details are updated and announced

#### Scenario: Selection reaches a boundary
- **WHEN** the selected day is the first or last date reachable by that control
- **THEN** the unavailable direction is disabled and its state is exposed to assistive technology

#### Scenario: Direct chart touch remains available
- **WHEN** the player taps a plotted day, week, or month
- **THEN** the tapped day, week, or month is selected with the same detail and announcement behavior as explicit navigation

#### Scenario: Inspect an August bucket from another month
- **WHEN** a selected year shows December day details and the player selects the August bucket by touch, keyboard, or an accessible control
- **THEN** August is highlighted, its range and total are shown near the chart, and the day inspector moves to an eligible August date immediately

#### Scenario: Calendar selects an exact date
- **WHEN** the player opens the on-demand calendar and selects a represented date, including a quiet date
- **THEN** the day details use that exact date and the calendar distinguishes active, quiet, and selected dates in text or accessible state
- **AND** the trend highlights its day or aggregate bucket when plotted, or shows its selected-gap marker when the daily filter hides it

#### Scenario: Day navigation traverses a gap
- **WHEN** next or previous day navigation reaches a quiet date in a filtered daily trend
- **THEN** the inspector selects that date, shows zero recorded time, and moves the selected-gap marker to it without highlighting a neighboring bar
- **AND** the controls continue through adjacent represented dates, with boundary availability based on those dates

#### Scenario: Toggling active days with a quiet date selected
- **WHEN** the player turns active-days-only off or on while inspecting a quiet date
- **THEN** the inspector retains the same date and details, and the selection moves between that date's zero-minute axis position and its selected-gap marker

#### Scenario: Selected snapshot refreshes
- **WHEN** figures for the same represented period update or the period is changed
- **THEN** the inspected date remains selected if valid for the new snapshot or moves to a valid date when it is no longer represented
- **AND** retained figures and selection stay scoped to their own snapshot while a replacement is loading

### Requirement: Analytics period navigation is reversible
Analytics SHALL provide earlier, later, and return-to-current controls, enabling only moves that are valid for the selected window and available history.

#### Scenario: Return from an earlier period
- **WHEN** the player is viewing an earlier anchor period
- **THEN** later and return-to-current actions are available and restore the corresponding valid period

#### Scenario: Current period
- **WHEN** the selected window already ends in the current period
- **THEN** later and return-to-current actions are disabled or omitted without disturbing the earlier action

### Requirement: Activity screens externalize copy with locale-aware formatting
History and Analytics SHALL resolve user-visible strings, dates, casing, quantities, and durations through default Android string/plural resources and locale-aware formatting while preserving the stored local-date boundaries used for attribution. This change adds no locale-qualified resources or translations; under a non-default locale labels SHALL fall back to the default English copy while dates, casing, and quantities follow the device locale.

#### Scenario: Non-US locale
- **WHEN** the device locale does not use US date order
- **THEN** History and Analytics show the default English labels with locale-aware date/quantity formatting for that locale without changing which local day, month, year, or rolling window the data belongs to

### Requirement: Activity loading states preserve orientation
History and Analytics SHALL show explicit bounded loading states and SHALL keep already available local summaries visible during recomputation.

#### Scenario: Analytics recomputes a window
- **WHEN** the selected period changes and its derived figures are recomputing
- **THEN** the selected period remains visible and the screen communicates updating rather than temporarily presenting empty or unrelated figures

### Requirement: History identifies proven cloud contributions at session level

History SHALL display a restrained cloud mark only beside a session for which a cloud contribution is recorded and the reader is configured. The mark SHALL identify recovered presence-derived play and cloud-informed timing of Steam-reported minutes as independent facts, each with its own full/partial qualification; both facts MAY be shown for one session. It SHALL NOT mark a game, entire day, achievement, or progress total merely because the reader is connected, and SHALL NOT present an `UNKNOWN` fact as a contribution. The meaning SHALL be available as text and to assistive technology, not through color or icon alone.

#### Scenario: Shared-game play recovered
- **WHEN** a visible session has recorded recovered-play contribution
- **THEN** History shows a cloud mark at the session and explains that cloud observations helped recover the play, qualifying partial contributions

#### Scenario: Owned-game minutes placed
- **WHEN** a visible session has recorded timing contribution
- **THEN** History explains that cloud observations informed its timing and Steam supplied the minutes

#### Scenario: Both contribution facts are recorded
- **WHEN** one visible session has both recovered-play and timing-informed facts
- **THEN** History exposes both explanations and qualifies the partial state of each independently

#### Scenario: One fact is known and the other is unknown
- **WHEN** a session has a recorded contribution for one fact and `UNKNOWN` for the other
- **THEN** History presents only the known contribution and does not infer the unknown fact

#### Scenario: Ordinary or legacy session
- **WHEN** a session has no recorded cloud contribution, including an older session of unknown provenance
- **THEN** History shows no cloud mark for it

#### Scenario: Cloud reader removed
- **WHEN** the reader is no longer configured
- **THEN** History shows no cloud-derived mark or Cloud activity entry, while recorded play remains in History

#### Scenario: Accessibility and font scaling
- **WHEN** the player uses assistive technology or larger system text
- **THEN** the contribution explanation remains available, legible, and separate from the existing day/game expand and collapse actions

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

### Requirement: App bottom navigation visibility
Backlogium SHALL show its bottom navigation bar only on the five top-level destinations: Home,
Library, History, Analytics, and Settings overview. First-run configuration and all pushed
destinations SHALL hide the app bar while retaining system navigation and system Back. Top-level
destinations SHALL remain reachable before Steam credentials are configured.

#### Scenario: Top-level destination
- **WHEN** the player visits Home, Library, History, Analytics, or Settings overview
- **THEN** the app bottom navigation is visible with the corresponding destination selected

#### Scenario: First-run configuration
- **WHEN** first-run credential onboarding or the setup step is shown
- **THEN** the app bottom navigation is hidden and system Back remains available

#### Scenario: Pushed destinations
- **WHEN** the player opens game detail, HLTB review, collection or derived collection, gap planning,
  Settings detail, diagnostics, cloud activity, or another pushed destination
- **THEN** the app bottom navigation is hidden

#### Scenario: Return to a top-level destination
- **WHEN** the player returns from a pushed destination
- **THEN** the app bottom navigation reappears for the restored top-level destination and its tab
  state remains intact

#### Scenario: Unconfigured top-level guidance remains reachable
- **WHEN** Steam credentials have not been configured and the player visits a top-level destination
- **THEN** the app bottom navigation remains available so the destination's setup guidance is reachable

### Requirement: Library bottom content spacing
The Library SHALL use the space above the app bottom navigation without an unexplained blank strip.
It SHALL respect the system navigation inset and keep the final list or grid item reachable. Hiding
or showing the app bar SHALL not leave stale padding or apply bottom space twice.

#### Scenario: Library list and grids
- **WHEN** Library is shown in list or either grid density
- **THEN** content reaches the intended space above the app bar and the last item can be fully seen
  and selected

#### Scenario: System navigation modes
- **WHEN** the device uses gesture navigation or three-button navigation
- **THEN** Library content and the app bar respect the system safe area without an extra blank band

#### Scenario: Bar transition
- **WHEN** the player opens a pushed screen from Library and returns
- **THEN** bottom spacing follows the visible app bar without retaining the prior screen's padding

#### Scenario: Display variations
- **WHEN** Library is shown in either theme or with increased font size
- **THEN** the final item remains reachable without overlap or an unexplained bottom gap

### Requirement: Library visit context retention
The system SHALL preserve the Library text query, selected genres, coverage-only and Family
Shared-only filters, the selected Your games or Wishlist tab, and each tab's current useful scroll
position during a Library visit. A pushed screen
opened from Library, including game detail or HLTB review, SHALL remain part of that visit. Switching
to another top-level tab or backgrounding the app SHALL start a five-minute absence interval. If
both happen, the earliest departure time SHALL govern; backgrounding SHALL NOT extend an interval
already running. Returning while less than five minutes have elapsed SHALL resume the visit. At
five minutes or later, the next Library presentation SHALL start a fresh visit on Your games with
those filters cleared and scroll reset to the top. A cold launch SHALL start a fresh visit. Library sort and
density preferences SHALL retain their existing persistence behavior.

#### Scenario: Return from a pushed screen
- **WHEN** the player opens game detail or HLTB review from a filtered Library and returns, regardless
  of time spent on that screen while the app remains foregrounded
- **THEN** the same query and filters remain active and the Library returns to the same useful scroll
  position when its prior content is still available

#### Scenario: Short tab departure
- **WHEN** the player switches away from Library and returns less than five minutes later
- **THEN** the query, filters, and useful scroll position are restored

#### Scenario: Tab departure reaches the threshold
- **WHEN** the player switches away from Library and returns five minutes or more later
- **THEN** the query and filters are cleared and Library opens at the top

#### Scenario: Short background departure
- **WHEN** the player backgrounds the app while in Library or a screen pushed from it, and resumes
  the Library visit less than five minutes later
- **THEN** the query, filters, and useful scroll position are restored

#### Scenario: Background departure reaches the threshold
- **WHEN** the player backgrounds the app while in Library or a screen pushed from it, and next sees
  Library five minutes or more later
- **THEN** the query and filters are cleared and Library opens at the top

#### Scenario: Backgrounding does not renew an earlier tab departure
- **WHEN** the player switches away from Library, later backgrounds the app, and returns to Library
  five minutes or more after the tab switch
- **THEN** a fresh Library visit starts even if less than five minutes have passed since backgrounding

#### Scenario: Repeated short departures
- **WHEN** the player returns to Library before expiry, then leaves it again
- **THEN** the next five-minute absence interval starts from the later departure

#### Scenario: Configuration recreation
- **WHEN** the device configuration recreates the current Library visit
- **THEN** the query, filters, scroll context, and any running absence interval remain unchanged

#### Scenario: Cold launch
- **WHEN** the app launches into a new process after a previous Library visit
- **THEN** Library starts with no transient query or filters and at the top, while saved sort and
  density preferences remain available

#### Scenario: Explicit clear
- **WHEN** the player uses a Library Clear control during an active visit
- **THEN** the selected query or filters clear immediately without waiting for visit expiry

#### Scenario: Items change during a retained visit
- **WHEN** Library content changes while the player is away and the visit has not expired
- **THEN** the retained query and filters apply to current content and the scroll position stays near
  the previously visible item when possible, or at the nearest valid position when that item is gone

#### Scenario: Selected tab resumes with the visit
- **WHEN** the player leaves Library from the Wishlist tab and returns before the visit expires
- **THEN** Library reopens on the Wishlist tab at its previous scroll position

#### Scenario: Fresh visit opens on Your games
- **WHEN** a fresh Library visit starts after expiry or a cold launch
- **THEN** Library opens on Your games, with Focus first

### Requirement: Wishlist matches in Library search
Library text search SHALL apply to the tab being viewed: owned and Family Shared games on Your games,
cached wishlist titles on Wishlist. When the other tab has matches for the same query, Library SHALL
show a labelled link stating how many, which switches to that tab with the query kept. A title in
both sources SHALL appear only on Your games. Search SHALL preserve owned-game ranking and grouping.

#### Scenario: Wishlist title matches
- **WHEN** a text query on Your games matches cached wishlist-only titles
- **THEN** a link states the number of wishlist matches, and selecting it opens the Wishlist tab
  with the same query applied, in list and both grid densities

#### Scenario: Owned title matches while on Wishlist
- **WHEN** a text query on the Wishlist tab matches owned or Family Shared games
- **THEN** a link states the number of matches in Your games and switches there with the query kept

#### Scenario: No matches elsewhere
- **WHEN** the other tab has no matches for the query
- **THEN** no cross-tab link is shown

#### Scenario: Owned and wishlist title overlap
- **WHEN** a Steam app ID appears in both owned/shared results and the cached wishlist
- **THEN** its owned/shared result retains the Library detail and tracking actions, and it is not
  counted or shown as a wishlist match

#### Scenario: Wishlist-only action
- **WHEN** the player opens a wishlist search result
- **THEN** its available store action is offered without owned-game tracking or collection controls

#### Scenario: Owned-only filters with a query
- **WHEN** an owned-game genre, HLTB coverage, or Family Shared filter is active with a text query
- **THEN** wishlist titles are not counted toward the cross-tab link as if they satisfied that filter

#### Scenario: Wishlist read fails with cached entries
- **WHEN** the latest wishlist read fails but cached wishlist entries exist
- **THEN** matching cached entries remain searchable and countable, and the wishlist's unavailable
  or stale state remains distinguishable from a fresh result on the Wishlist tab

#### Scenario: Wishlist read fails without cached entries
- **WHEN** the wishlist cannot be read and has no cached entries
- **THEN** search does not claim there are no matching wishlist games; the Wishlist tab identifies
  wishlist unavailability separately from a no-match state

### Requirement: Added recently Library sorting
Each owned/shared Library section SHALL offer an Added recently sort based on the game's recorded
first observation by Backlogium. It SHALL be separate from Recent activity, which describes play.
Known observation times SHALL order by time, with stable title and app-ID tie-breaks. Unknown times,
including baseline and legacy games, SHALL remain grouped after known times in either direction
without implying an acquisition order. The chosen sort and direction SHALL retain the existing
per-section preference behavior.

#### Scenario: Newest observed games first
- **WHEN** the player selects Added recently in its default direction
- **THEN** games with known observation times appear newest first within that Library section

#### Scenario: Reverse added order
- **WHEN** the player reverses Added recently
- **THEN** games with known observation times appear oldest first, while unknown times remain after
  dated games

#### Scenario: Equal observation time
- **WHEN** multiple games share the same observation time, including a first-sync batch
- **THEN** their order is stable by title and app ID and does not claim one was acquired first

#### Scenario: Unknown observation time
- **WHEN** a baseline or legacy game has no recorded observation time
- **THEN** it remains sortable and is not assigned a fabricated date

#### Scenario: Sort explanation
- **WHEN** the Added recently option or its explanation is shown
- **THEN** the app makes clear the time is when Backlogium first observed the game, not its Steam
  purchase date

### Requirement: Concise Hide game confirmation
The Hide game confirmation SHALL state the immediate consequence and how to restore the game in
short, direct copy. When hiding changes XP, level, or Focus membership, the dialog SHALL still
disclose those material effects. It SHALL retain distinct confirm and cancel actions.

#### Scenario: Confirm or cancel hiding
- **WHEN** the player chooses Hide game from Library
- **THEN** the dialog explains that the game will leave visible surfaces and can be restored from
  Hidden Games, with clear Hide and Cancel choices

#### Scenario: Material progress effect
- **WHEN** hiding the selected game changes XP, level, or Focus membership
- **THEN** the confirmation states those effects concisely before the player confirms

### Requirement: HLTB review session deferral and forward progression
The HLTB Match Center SHALL let the player defer an unresolved game for the current review session.
Explicit Skip and moving past an unresolved game SHALL defer its app ID without changing its stored
match status. Automatic forward navigation and post-match selection SHALL exclude deferred app IDs
and choose the next unprocessed game by the current queue order. When none remains, the Match Center
SHALL show a completion or exhaustion state rather than wrap to a deferred game. The player SHALL
be able to deliberately review skipped games again. The session SHALL survive configuration
recreation and temporary detail return, and SHALL end when the Match Center route is dismissed or
the app process ends.

#### Scenario: Explicit skip
- **WHEN** the player chooses Skip for this review session on an unresolved game
- **THEN** that game remains unresolved in storage, is excluded from automatic forward selection,
  and the next unprocessed game is shown

#### Scenario: Navigate past an unresolved game
- **WHEN** the player uses Next or Previous to leave an unresolved game
- **THEN** the game is deferred for this session and is not selected automatically later in that pass

#### Scenario: Match removes selected game
- **WHEN** the selected game is matched or leaves the queue after a data update
- **THEN** selection moves forward to the next unprocessed app ID in the current actionable order

#### Scenario: Queue partitions reorder
- **WHEN** a game changes between ambiguous and unmatched partitions while review is in progress
- **THEN** selection follows the intended app ID and deferred games remain excluded from automatic
  progression

#### Scenario: No unprocessed games remain
- **WHEN** all actionable games have been matched or deferred
- **THEN** the Match Center shows completion or exhaustion with a deliberate Review skipped action
  when deferred games remain, without wrapping automatically

#### Scenario: Review skipped games
- **WHEN** the player chooses Review skipped
- **THEN** deferred games become selectable for another pass without changing their stored match
  status until the player resolves one

#### Scenario: Session survives temporary interruption
- **WHEN** configuration recreation occurs or the player temporarily opens detail and returns
- **THEN** current selection and the deferred app IDs remain part of the same review session

#### Scenario: Session ends on route dismissal
- **WHEN** the player leaves the Match Center and later opens a new Match Center route
- **THEN** no game remains deferred solely because of the prior review session

#### Scenario: Scoped game is deferred
- **WHEN** the Match Center was opened for one game and the player defers that game
- **THEN** the scoped game stays unresolved and the route offers completion or Review skipped;
  automatic return to Library occurs only when that scoped game is actually resolved

### Requirement: HLTB reviewer entry points across Library and Settings
Library list and both grid densities SHALL offer an accessible per-game completion-time lookup or
review action that reaches the existing targeted HLTB route. Settings Completion times SHALL offer a direct Match Center shortcut even when no attention badge is present.

#### Scenario: Per-game action in both grids
- **WHEN** the player uses either Library grid density
- **THEN** each eligible game has a labeled, accessible completion-time lookup or review action
  with the same target game behavior as the list

#### Scenario: Settings Gameplay shortcut
- **WHEN** the player opens Completion times in Settings
- **THEN** a Match Center shortcut opens the general reviewer regardless of attention count

#### Scenario: Targeted route remains scoped
- **WHEN** a per-game Library action opens the reviewer
- **THEN** that game's app ID is the initial review target, and resolving a different game does not
  falsely complete the scoped route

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

### Requirement: Unknown-time activity does not invent session metrics
Analytics SHALL include dated recovery allocations in played-minute charts, comparative totals, day/game breakdowns and most-played games. It SHALL exclude unknown-time allocations from session counts, longest/average session duration, time-of-day buckets and related session-shape claims. Pending date-unknown quantity SHALL be disclosed separately from dated charts. If only unknown-time activity exists, session/time-of-day insights SHALL explain that session timing is unavailable rather than suggesting measured zeros.

#### Scenario: Allocations-only period
- **WHEN** a selected period contains 105 recovered minutes but no timestamped sessions
- **THEN** it shows 105 played minutes and matching games while session and time-of-day insights state that timing is unavailable

### Requirement: Recovery availability is described honestly
When Steam data is unavailable or an expected increase has not yet appeared, the interface SHALL preserve last-good figures and communicate that recovery depends on Steam publishing an updated readable cumulative total. It SHALL not claim real-time detection of Offline/Invisible or PC-offline gameplay. A successful unchanged read without independent evidence of pending play SHALL not be described as a known recovery debt. Timing anomalies with credited but undated quantity SHALL be distinguishable from unavailable remote data.

#### Scenario: Private library
- **WHEN** the owned-game read is inaccessible
- **THEN** the interface shows unavailable recovery status and retains the prior baseline and credited play

#### Scenario: Unchanged total without observed play
- **WHEN** a trustworthy total is unchanged and no independent observation indicates pending play
- **THEN** the interface reports the successful reading without inventing pending minutes

### Requirement: Unlock feedback uses one claimed presentation surface
The app SHALL present a claimed foreground unlock group accessibly with game identity, achievement names/count, and an action to the specific game detail. A background group SHALL use a notification carrying the same destination. Notification permission, alert preferences, current account, and hidden-game policy SHALL be checked before dispatch; suppressed groups SHALL NOT later flood the app.

#### Scenario: Several achievements
- **WHEN** a foreground group contains multiple unlocks
- **THEN** one presentation identifies the game and all unlocks/count without a burst of alerts

#### Scenario: Background game destination
- **WHEN** the player taps a background unlock notification
- **THEN** the app opens that game's detail after ordinary configured-account routing

#### Scenario: Unavailable notification permission
- **WHEN** a background group cannot be presented because permission or alerts are disabled
- **THEN** it is suppressed durably while achievement persistence remains successful

#### Scenario: Reduced motion and accessibility
- **WHEN** a group is presented with reduced motion or TalkBack
- **THEN** its content/actions remain understandable without animation or color alone

### Requirement: Game notifications open validated game detail
An explicit game-targeted notification tap SHALL navigate to its game on a cold or warm launch once the current account, setup, and game eligibility can be checked.

#### Scenario: Cold launch
- **WHEN** a valid account-scoped tap launches the app before navigation is ready
- **THEN** normal startup completes and the tap opens the requested game with normal Back behavior

#### Scenario: Warm launch
- **WHEN** the app receives a second tap for the already-open game
- **THEN** the existing detail is reused without adding a duplicate destination

#### Scenario: Invalid or obsolete target
- **WHEN** the tap is malformed or belongs to a different account or a hidden, removed, or inaccessible game
- **THEN** the existing safe destination remains usable and no other game's detail is opened

### Requirement: Achievement browsing explains catalogue and progress availability
Game detail SHALL show cached achievement objectives before play, load missing data without blocking the summary, and distinguish loading, unavailable data with retry, confirmed no achievements, and unavailable personal progress. Catalogue-only objectives SHALL NOT be labelled as confirmed locked or used to claim completion or earned XP. Both entry points SHALL expose the same behaviour accessibly.

#### Scenario: Unplayed game with objectives but no player stats
- **WHEN** game detail has a catalogue but no confirmed personal achievement progress
- **THEN** objectives remain visible with personal progress identified as unavailable and no invented unlocked/total completion or earned XP

#### Scenario: Offline without cache
- **WHEN** a game is opened offline with no stored catalogue or player achievements
- **THEN** the summary remains usable and the achievement area explains unavailable data with a retry action rather than claiming the game has no achievements

#### Scenario: Failure with cached content
- **WHEN** a detail hydration fails with last-good objectives or player rows stored
- **THEN** those rows stay visible and the screen explains that fresh data could not be loaded

#### Scenario: Catalogue is confirmed empty
- **WHEN** a successful complete catalogue has no objectives and no retained player achievements contradict it
- **THEN** the achievement area states that the game has no achievements

#### Scenario: Collection overlay and accessibility
- **WHEN** the same unplayed game is opened from a collection with TalkBack enabled
- **THEN** catalogue availability, progress availability, and retry actions are understandable as in the Library entry point

### Requirement: Today's quest expands into an evidence-aware game breakdown
Home SHALL offer an initially collapsed per-game minute breakdown inside Today's quest while preserving the compact collapsed card. The expanded content SHALL lead with a human-readable total, number of games, and compact game rows, with the date secondary. Game rows SHALL use cached artwork or a stable placeholder. An accessible details action SHALL expose exact visible, stored daily, and stored Focus totals when available, plus the reconciliation, inclusion, and unavailable-allocation explanations required by daily-activity-breakdown, and the provenance explanation for those figures. It SHALL not change the quest result or imply that recorded session minutes are exact elapsed play.

#### Scenario: Breakdown expanded
- **WHEN** the player expands Today's quest on a multi-game day
- **THEN** each visible game's title and aligned duration appear, with only an estimated-portion qualifier beside a duration where one applies and no provenance marker
- **AND** the player can open the details action to relate those rows to authoritative quest credit and read how they were recorded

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

### Requirement: Daily breakdown actions remain accessible and account safe
The expansion control SHALL announce its purpose and state. Visible game rows SHALL offer named detail actions with accessible touch targets. Home SHALL use localized text that remains readable with larger fonts and in both themes. The breakdown SHALL be keyed by account and date.

#### Scenario: Detail navigation and return
- **WHEN** the player opens a visible game from the expanded breakdown and returns on the same account and date
- **THEN** the same day's breakdown remains expanded with current local data

#### Scenario: Target becomes unavailable
- **WHEN** a game is hidden or removed before its detail action executes
- **THEN** Home provides a clear unavailable result and exposes no hidden game detail

#### Scenario: Large-font or screen-reader use
- **WHEN** the player inspects the card with larger fonts or assistive technology
- **THEN** game names, minutes, reconciliation wording, and expansion/navigation actions remain understandable without color-only cues

#### Scenario: Account or date changes
- **WHEN** the active account or current local date changes
- **THEN** stale rows are cleared or replaced under the correct identity and the new breakdown starts collapsed

### Requirement: History session facts are individually understandable
History SHALL identify each timestamped session's approximate local start, recorded minutes and open state with accessible textual equivalents. The approximate start and recorded minutes SHALL remain separate. Proven cloud contributions SHALL retain their individual qualifications.

#### Scenario: Closed session
- **WHEN** a closed session is expanded
- **THEN** its approximate start and recorded minutes are explicitly labelled without an exact end-time-derived duration

#### Scenario: Open session
- **WHEN** an open session is shown
- **THEN** the row identifies the live state and recorded amount without treating elapsed wall-clock time as additional recorded play

#### Scenario: Overnight session
- **WHEN** a session starts before midnight and continues into the next day
- **THEN** the session appears on its local start date and any funded shares keep their frozen credited dates, with the displayed amounts explained

#### Scenario: Cloud or legacy evidence
- **WHEN** a session has proven cloud assistance or incomplete historical source evidence
- **THEN** its contribution remains separately qualified or its source is described conservatively, without a blanket Steam-only claim

### Requirement: History daily evidence and quest credit have distinct scopes
History SHALL sum visible canonical dated activity for day and game totals and use the daily-activity-breakdown capability to reconcile those totals with stored daily play. Stored Focus minutes and quest outcomes SHALL retain their distinct scopes. A missing quest outcome SHALL appear as unavailable.

#### Scenario: Visible sessions and credit disagree
- **WHEN** a day's visible recorded total differs from its stored daily play total
- **THEN** History identifies both scopes and their reconciliation while retaining the stored quest outcome

#### Scenario: Progress-only date
- **WHEN** stored daily progress exists without visible sessions or dated allocations
- **THEN** the day retains its credit/outcome and explains that a game/session allocation is unavailable

#### Scenario: Mixed or allocation-only day
- **WHEN** a date contains credited recovery allocations or funded timed shares
- **THEN** day and game totals include each visible amount once on its credited date
- **AND** unknown-time allocations retain estimate or timing disclosures without a clock start or live state

#### Scenario: Pending date-unknown quantity
- **WHEN** recovery has credited minutes awaiting a valid date
- **THEN** History preserves the separate recovery status and keeps those minutes outside dated totals

#### Scenario: No recorded quest result
- **WHEN** session evidence exists without a stored daily-progress outcome
- **THEN** History shows the sessions with unavailable quest state instead of an invented failure

#### Scenario: Gap between recorded sessions
- **WHEN** displayed records have a temporal gap
- **THEN** the presentation does not assert no play occurred or interpolate unsupported activity

### Requirement: History grouping never implies a measured time axis
The existing day/game/session presentation SHALL make its grouping and ordering understandable. Game rows SHALL be ordered by recorded minutes with deterministic ties, and a timeline-style gutter SHALL NOT imply that row position, line length, or spacing measures elapsed time. Sessions inside a game SHALL remain ordered by their approximate start. Its text and layout SHALL remain readable with larger fonts and in both themes.

#### Scenario: Games interleave in time
- **WHEN** one game's sessions occur before and after another game's sessions
- **THEN** History identifies the game grouping rather than implying the game rows form one chronological sequence

#### Scenario: Sparse day
- **WHEN** few records span a long time interval
- **THEN** gutter spacing is not presented as proportional duration or continuous observation

### Requirement: History clarity preserves bounded navigation and reveal state
History clarity changes SHALL preserve its bounded loaded date window, older-content action, explicit fully-loaded state, current-day expansion, valid expanded game/session state, and game-detail navigation. They SHALL preserve evidence-backed cloud marks, their explanations, and exact-session reveal with a clear unavailable fallback. Recomputations SHALL retain a coherent prior snapshot with an updating state; account replacement SHALL clear old content.

#### Scenario: Older history loaded
- **WHEN** the player loads another bounded window
- **THEN** valid expanded rows remain stable and the older/fully-loaded state reflects both canonical dated activity, including allocation-only dates, and stored progress

#### Scenario: Cloud activity reveals a session
- **WHEN** a cloud activity item targets a session still present in the loaded window
- **THEN** its exact day, game, and session remain revealable after the presentation change

#### Scenario: Device timezone changes
- **WHEN** the device timezone changes while History is open
- **THEN** the visible window refreshes with local-start attribution for unlinked session minutes and retains frozen recovery dates

#### Scenario: Account changes during loading
- **WHEN** the active account changes while history recomputes
- **THEN** the previous account's records are cleared and late results cannot repopulate them

### Requirement: Analytics presents personal momentum with independent dated scope
Analytics SHALL present a compact personal momentum card after the selected-period trend and day details, explicitly describing recorded personal activity over the last seven completed local days versus the preceding seven. Both actual date ranges and the fixed scope's independence from the main Analytics period selector SHALL be understandable in visible text and semantics. The card SHALL use the eligibility, ranking, limit, and caveats of personal-play-momentum, and distinguish growth from newly recorded activity. It SHALL not replace the main selected-window headline, label personal momentum as Steam community growth, or duplicate a recent-play collection's membership view.

#### Scenario: Main period selector changes
- **WHEN** the player selects a different Analytics month, year, or rolling window
- **THEN** the personal card retains its own fixed dated comparison and clearly identifies that it describes the recent completed weeks

#### Scenario: Candidate inspected
- **WHEN** an eligible title appears
- **THEN** its current/baseline recorded minutes, growth amount or newly-recorded reason, and both period scopes are inspectable

#### Scenario: Learning or no qualifying increase
- **WHEN** history is insufficient or no title qualifies
- **THEN** the card shows the corresponding concise explanation without unsupported growth or community claims

#### Scenario: No Momentum result
- **WHEN** the independently scoped comparison has no qualifying result or lacks enough history
- **THEN** the short state explains why and leaves the selected-period overview in the leading position

### Requirement: Personal momentum rows offer accessible safe detail navigation
Momentum game rows SHALL offer named accessible detail actions with adequate touch targets, locale-aware amounts/dates, and textual growth meaning independent of color. Essential scope and caveats SHALL remain legible on narrow screens, larger fonts, and both themes. A title that becomes hidden or unavailable before navigation SHALL produce a clear unavailable result; returning to Analytics SHALL preserve its existing main-period selection.

#### Scenario: Game detail opened and closed
- **WHEN** the player opens a momentum title and returns
- **THEN** the main Analytics selection is preserved and the personal comparison uses current local evidence

#### Scenario: Target visibility changes
- **WHEN** a title is hidden before its detail action executes
- **THEN** no hidden detail is opened and the card refreshes its eligibility with clear action feedback

#### Scenario: Screen reader or larger text
- **WHEN** the player reads a momentum row with assistive technology or larger text
- **THEN** game identity, both amounts, comparison reason, and detail action remain understandable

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

### Requirement: Library provides a quick collection picker
Library SHALL offer a labeled Add to collection action for visible tracked games in list, grid, and compact grid. The picker SHALL list existing editable custom collections, identify existing membership, and prevent duplicate additions. Wishlist-only results SHALL NOT receive favorite or collection controls. Closing or completing the picker SHALL retain the current Library visit's query, filters, density, and scroll context under the existing visit policy.

#### Scenario: Action in each density
- **WHEN** a tracked game is shown in any Library density
- **THEN** the collection picker is reachable without opening the full collection editor or replacing achievement-selection long-press behavior

#### Scenario: Existing membership
- **WHEN** the picker opens for a game already in a collection
- **THEN** that collection is marked as already containing it and adding again cannot reset its position or done mark

#### Scenario: No collection exists
- **WHEN** the picker has no eligible custom collections
- **THEN** it explains the empty state and offers the existing collection-creation route while preserving Library visit context

#### Scenario: Wishlist-only result
- **WHEN** a Library search match exists only on the wishlist
- **THEN** its existing store action remains available without tracked-game collection controls

### Requirement: Custom overview supports direct member removal
A custom collection overview SHALL provide an accessible Remove from this collection action for each visible member with clear immediate committed-state feedback. It SHALL distinguish membership removal from Hide game or collection deletion, preserve direct game-detail navigation, and SHALL NOT add membership controls to derived collection overviews.

#### Scenario: Member removed from the overview
- **WHEN** a user removes a visible member successfully
- **THEN** the overview and its summary update and identify which collection membership was removed

#### Scenario: Derived overview
- **WHEN** a derived collection is opened
- **THEN** its members remain read-only and no Remove from collection action is offered

### Requirement: Detail groups remain readable and truthful
Every game-detail entry point SHALL present labeled identity/metadata, estimates, playtime, and achievement groups with useful screenshot framing. The hierarchy SHALL preserve the Favorites heart, Steam link, shared-game measurement disclosures, hidden-game behavior, imported/tracked distinctions, and current player count's separate status. Missing metadata SHALL NOT become fabricated values. Groups and controls SHALL remain usable at large font scale with accessible touch targets.

#### Scenario: Shared game with incomplete metadata
- **WHEN** a shared game lacks an estimate or lifetime Steam total
- **THEN** the grouped detail still presents known facts and their measurement basis without substituting zeros for missing facts

#### Scenario: Detail recreation and return
- **WHEN** detail is recreated or closed back to Library
- **THEN** local detail content and visit state behave as specified and the existing Library visit context is preserved

### Requirement: Achievement filtering has explicit empty states
Detail SHALL offer All, Unlocked, and Locked independently of sorting. Totals and completion SHALL describe the full set once personal progress is known. Empty filters SHALL stay distinct from missing data or a failed refresh. Catalogue-only objectives with unknown progress SHALL appear in All only. Filters SHALL preserve catalogue and progress availability disclosures.

#### Scenario: No locked achievements remain
- **WHEN** Locked is selected for a game whose cached achievements are all unlocked
- **THEN** the list reports no locked achievements while retaining the game's full completion counts

#### Scenario: Catalogue objectives have unconfirmed progress
- **WHEN** All shows cached objectives without personal progress and the player selects Locked
- **THEN** the screen retains the progress-availability explanation and reports that there are no confirmed locked achievements

### Requirement: Placeholder covers offer a Steam artwork chooser
Tracked games with placeholder covers SHALL offer a labeled chooser for supported Steam variants. It SHALL identify unavailable previews, select available ones, and let users inspect or reset a saved choice. Detail, Library, and Collections SHALL apply the same preference in their existing frames. Reset SHALL clear the choice. Icons and wishlist-only results SHALL retain their existing behavior.

#### Scenario: Preview and selection
- **WHEN** a placeholder game's Steam variant successfully previews and is selected
- **THEN** it becomes the preferred cover for that tracked game across cover surfaces and survives navigation and sync

#### Scenario: No candidate is available
- **WHEN** all preview candidates fail or are uncached while offline
- **THEN** the chooser reports their availability without claiming a successful replacement

#### Scenario: Reset selection
- **WHEN** the user selects Reset
- **THEN** the override is cleared and each cover surface resumes its default fallback order

### Requirement: Analytics offers accessible core play insights
Analytics SHALL present compact comparisons and core insights for play mix, variety, sessions, Focus and quest consistency. The activity calendar SHALL be an on-demand exact-date control with compact month navigation, textual date details, and the same selection as the trend and day details.

#### Scenario: Long selected range
- **WHEN** the player selects 90 days or a year
- **THEN** the primary trend uses weekly or monthly aggregates and the calendar still supports inspecting an exact local date and its game breakdown

#### Scenario: Alternative to precise touch
- **WHEN** the player navigates with accessibility actions or enlarged text
- **THEN** period and selected-day labels, values and interactions remain reachable without relying on color or chart geometry

#### Scenario: Selected period contains game and session insights
- **WHEN** the period contains enough evidence for the relevant metrics
- **THEN** one ranked list combines Most Played and play mix with aligned minutes, shares and the remaining share
- **AND** session counts and durations, duration distribution, and the weekday and time-of-day matrix are grouped, with matrix columns labeled where values are read

### Requirement: Advanced insights preserve window and evidence scope
Analytics SHALL present genre mix and drift, weekday by time-of-day activity, windowed achievement momentum and expandable records using readable scope, units and coverage labels.

#### Scenario: Accessible alternative
- **WHEN** the player inspects a genre chart or weekday-by-time matrix using a screen reader or enlarged text
- **THEN** the same categories and amounts are available through an accessible textual equivalent

#### Scenario: Achievement comparison and lifetime disagree
- **WHEN** the selected period contains fewer confirmed dated unlocks than the lifetime rarity breakdown
- **THEN** each section states its own scope and can be read independently

### Requirement: Offline state is visible across normal destinations
The app SHALL expose one persistent, accessible offline status when the active network lacks validated internet access. The status SHALL leave local navigation and actions usable and SHALL clear when access returns.

#### Scenario: Offline with cached data
- **WHEN** the user navigates from Library to a pushed detail screen while offline
- **THEN** the offline status remains available and local content stays interactive

#### Scenario: Steam fails while internet is validated
- **WHEN** a Steam request fails on a validated connection
- **THEN** the operation reports its own error and the app-wide status does not report offline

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

### Requirement: Deadline archive is explicit and read-only
An eligible deadline overview SHALL offer Finish and archive with a final preview explaining the evidence, outcome and one-way transition. Completed archives SHALL be inspectable from Collections and absent from active collection views and pickers.

#### Scenario: Player cancels confirmation
- **WHEN** the archive preview is dismissed
- **THEN** the collection remains active and editable

#### Scenario: Player opens an archive
- **WHEN** a saved result is selected from archived collections
- **THEN** its deadline, members, estimate basis and frozen outcome are readable without active edit or membership actions

### Requirement: Installed state on game detail
Where a desktop agent is paired and has reported, game detail SHALL state whether the game is
installed on that desktop, together with when that was last confirmed, and SHALL state nothing
about installation where no report exists.

#### Scenario: Installed
- **WHEN** the game appears in the most recent installed report
- **THEN** game detail states that it is installed on the paired desktop, and when that was
  confirmed

#### Scenario: Not installed
- **WHEN** the game is absent from the most recent installed report
- **THEN** game detail states that it is not installed on the paired desktop, and when that was
  confirmed

#### Scenario: No agent paired
- **WHEN** no agent is paired
- **THEN** game detail makes no claim about installation, and is presented exactly as it is today

#### Scenario: Paired but never reported
- **WHEN** an agent is paired but no report has been received
- **THEN** game detail makes no claim about installation

### Requirement: Ready-to-play filter in the Library
When the paired desktop has reported, the Library SHALL offer a ready-to-play filter for tracked
games in that report, including Family Shared games. The filter SHALL be available for a
successful empty report and SHALL be absent when no report exists.

#### Scenario: Filtering to installed games
- **WHEN** the player applies the ready-to-play filter
- **THEN** the Library shows only games in the most recent installed report

#### Scenario: Filter reflects dated state
- **WHEN** the filter is applied while the desktop is unreachable
- **THEN** it filters on the last reported state and the Library indicates when that was reported

#### Scenario: Filter unavailable without a report
- **WHEN** no agent is paired, or none has reported
- **THEN** the filter is not offered

#### Scenario: The latest report is empty
- **WHEN** a successful report contains no installed games and the filter is applied
- **THEN** the Library shows a no-matches state with an action that clears the filter

#### Scenario: Combined with other active filters
- **WHEN** the ready-to-play filter is active with text search or another Library filter
- **THEN** the Library shows only tracked games that match all active filters

#### Scenario: Existing sorting and grouping unaffected
- **WHEN** the ready-to-play filter is applied
- **THEN** the Library's existing sort, grouping, and density behaviour are unchanged

### Requirement: Play on Desktop availability
Game detail SHALL offer Play on Desktop only when a recent authenticated check confirms a paired
desktop supports launch and a current installation report includes the game. It SHALL recheck
while game detail is visible. A dated installation report SHALL remain available under the
existing installation-state rules.

#### Scenario: Action offered
- **WHEN** a recent authenticated check confirms launch support and the game is installed
- **THEN** game detail offers to start the game on that desktop

#### Scenario: Game absent from a current report
- **WHEN** a successful current report from a launch-capable desktop omits the game
- **THEN** the action is unavailable and game detail states that the game is not installed there

#### Scenario: Installation state has not been checked or is unavailable
- **WHEN** the report has not been checked, is being checked without a recent successful result,
  has expired, or cannot be read
- **THEN** the action is unavailable and game detail shows the check status without making a new
  installation claim from missing data

#### Scenario: Desktop unreachable or no longer trusted
- **WHEN** the latest check finds the paired desktop unreachable, unverifiable, or unauthorized
- **THEN** the action is unavailable and game detail shows the corresponding connection or pairing status

#### Scenario: Desktop requires an agent update
- **WHEN** the paired desktop is reachable and reports its installation state but does not advertise launch support
- **THEN** the installation surface remains available and game detail says that Play on Desktop requires an agent update

#### Scenario: Check again
- **WHEN** game detail shows launch as unavailable because its check is stale or failed, or the agent needs an update
- **THEN** the player can run a new availability check from game detail

#### Scenario: No agent paired
- **WHEN** no agent is paired
- **THEN** game detail presents no launch controls or launch status

### Requirement: Play on Desktop request state
Game detail SHALL show request progress from submission and distinguish acknowledgement, refusal,
and unknown outcome. After acknowledgement it SHALL display account presence separately and
explain when Steam could not be checked or supplied no match within the window.

#### Scenario: Sending or checking Steam
- **WHEN** a launch request is being sent or an acknowledged request is still checking Steam
- **THEN** game detail shows the current phase and prevents another launch for the same game and desktop

#### Scenario: Steam reports the game running
- **WHEN** a fresh check after acknowledgement observes the requested game on the configured account
- **THEN** game detail presents the account observation without attributing it to the paired desktop or to the tap

#### Scenario: No matching observation or Steam unavailable
- **WHEN** the check ends without a match or Steam cannot be checked
- **THEN** game detail preserves the acknowledgement and describes whether the check found no match
  or was unavailable, without reporting that the launch failed

#### Scenario: Refusal or unknown request outcome
- **WHEN** the request is refused or its outcome is unknown
- **THEN** game detail shows the corresponding result and allows another explicit attempt only if
  current availability permits it

#### Scenario: Reduced motion honored
- **WHEN** the system indicates that animations should be reduced or disabled
- **THEN** sending and checking states remain legible without motion

### Requirement: Game Detail condenses the summary and actions
Game Detail SHALL put the formatted Steam concurrent player count and a person icon in a legible capsule at the bottom-right of the banner when a count is available. It SHALL offer View on Steam, Hide this game, and its other secondary game actions from one accessibly labelled menu on the banner in every detail presentation, SHALL give no summary action other than Play on Desktop visual emphasis, and SHALL present game information and genre tags with compact spacing.

#### Scenario: Player count and artwork availability
- **WHEN** Steam returns a count, including a valid zero
- **THEN** the capsule displays that count and has an accessible label identifying what it measures, even with missing art
- **AND** an unavailable count has no numeric value and does not appear as a separate player-count row

#### Scenario: Summary actions at enlarged text
- **WHEN** the player opens either detail presentation and uses enlarged text
- **THEN** the banner menu remains visible and tappable, its Steam and hide items are legible, and the existing hide confirmation and safeguards are reachable

#### Scenario: Imported play and rarity standing
- **WHEN** the game has imported playtime or a supported rarity standing
- **THEN** redundant import status is absent below Steam lifetime and the tracked/imported distinction remains accessible from the summary
- **AND** rarity placement uses short wording that retains its upper-bound meaning and population caveat

#### Scenario: Secondary actions in the banner menu
- **WHEN** the player opens the banner menu on a tracked game's detail
- **THEN** it offers View on Steam, Add to collection, the game's Focus action, About these numbers, and Hide this game, with Hide this game last
- **AND** About these numbers opens the explanation of the detail figures
- **AND** it offers changing the cover only when the game has a saved cover choice
- **AND** the summary card shows no separate View on Steam or Hide this game buttons

#### Scenario: Menu identifies its game
- **WHEN** an accessibility service focuses the banner menu button
- **THEN** it is announced as a button for more actions that names the game

#### Scenario: Same menu in every presentation
- **WHEN** the same game is opened as a full screen from Library and as an overlay from a collection
- **THEN** both presentations show the banner menu in the same place with the same items

#### Scenario: Placeholder banner
- **WHEN** the game's header art is unavailable and the banner shows a placeholder
- **THEN** the banner menu remains available and the placeholder keeps its labelled cover chooser

#### Scenario: Play on Desktop is the single emphasized action
- **WHEN** Play on Desktop is offered
- **THEN** it appears directly after the playtime and achievement progress figures, together with the installation line and request status, and is the only emphasized action on the summary

#### Scenario: No desktop action available
- **WHEN** Play on Desktop is not offered
- **THEN** no other action takes an emphasized place on the summary, and any installation or check status the desktop rules require appears in the same position

### Requirement: Game detail offers collection and Focus actions
Every tracked-game detail presentation SHALL offer Add to collection and a Focus action from its banner menu. Add to collection SHALL use the same picker as Library, identifying existing membership and preventing duplicates. The Focus action SHALL read Add to Focus or Remove from Focus by the game's current state and apply it through the existing goal tagging. A Focus game SHALL show a visible, accessible Focus marker in its title block.

#### Scenario: Adding to a collection from detail
- **WHEN** the player chooses Add to collection from the banner menu
- **THEN** the picker lists the editable custom collections, identifies those that already contain the game, and does not add a duplicate membership
- **AND** closing or completing the picker returns to the same detail visit without resetting its scroll position, filter, or sort

#### Scenario: Adding a game to Focus
- **WHEN** the player chooses Add to Focus for a game that is not a Focus game
- **THEN** the game becomes a Focus game, the Focus marker appears in the title block, and no separate success message is shown
- **AND** the existing goal-tagging completion-time lookup applies, and its failure does not undo the tag

#### Scenario: Removing a game from Focus
- **WHEN** the player chooses Remove from Focus for a Focus game
- **THEN** the game stops being a Focus game and the Focus marker disappears

#### Scenario: Focus change fails
- **WHEN** applying a Focus change fails
- **THEN** detail keeps showing the previous Focus state and presents feedback that offers a retry

#### Scenario: Offline
- **WHEN** the device has no network connection
- **THEN** Add to collection and the Focus action remain available and apply locally

### Requirement: Missing completion estimates offer a lookup
When Game Detail has no completion estimates for a game, its Time to beat group SHALL offer a labelled Find completion time action. The action SHALL run the existing single-game lookup, show its progress in the group, and show lengths from a confident match in place. When the result needs the player's choice or has no match, it SHALL open the HowLongToBeat Match Center for that game.

#### Scenario: Confident match
- **WHEN** the player chooses Find completion time and the lookup resolves a confident match
- **THEN** the group shows the resolved lengths without leaving detail and no longer offers the lookup

#### Scenario: Result needs the player
- **WHEN** the lookup returns candidates that need review, or finds no match
- **THEN** the Match Center opens for that game
- **AND** returning restores the same detail visit, showing any lengths resolved there or, if none were, the lookup again

#### Scenario: Game already awaiting review
- **WHEN** the game already has a stored lookup result that needs review or has no match
- **THEN** Find completion time opens the Match Center for that game without running a new lookup

#### Scenario: Lookup in progress
- **WHEN** a lookup for the game is running
- **THEN** the group states that it is looking up the completion time and does not start a second lookup

#### Scenario: Lookup cannot complete
- **WHEN** the lookup fails, including because the device is offline
- **THEN** the group states that the completion time could not be looked up, claims no result, and offers to try again

#### Scenario: Game with estimates
- **WHEN** the game has completion estimates
- **THEN** the group shows them and does not offer the lookup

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

### Requirement: Trophy progress renders the existing achievement-count field
Game surfaces SHALL display an achievement-progress bar alongside the trophy fraction wherever their current density exposes the achievement-count field. Existing field subsets, HLTB progress, XP placement, and recency treatments SHALL remain intact; the compact grid SHALL gain no trophy field.

#### Scenario: List and ordinary grid
- **WHEN** a known in-progress trophy count is shown in LIST or GRID
- **THEN** the count remains and a trophy bar accompanies it

#### Scenario: Compact grid
- **WHEN** the compact density hides the trophy count
- **THEN** it also hides the trophy bar and retains the strict field subset

#### Scenario: Collection member count
- **WHEN** a collection member surface exposes the same trophy-count field
- **THEN** it uses the same bar/count state rules rather than a different completion interpretation

### Requirement: Trophy progress remains distinct from HLTB and missing data
Achievement bars SHALL be distinguishable from HLTB progress by more than color and SHALL expose separate labelled accessibility semantics. Missing counts and confirmed no-achievements games SHALL show no trophy bar; known zero unlocks with a positive total SHALL show zero progress. Full known completion SHALL retain the existing completed indicator without a redundant full bar.

#### Scenario: Known zero
- **WHEN** a game has zero unlocked out of a confirmed positive total
- **THEN** an empty trophy track and 0/N fraction are shown

#### Scenario: Unknown schema
- **WHEN** no trustworthy achievement total is stored
- **THEN** no 0/0 or empty progress track is fabricated

#### Scenario: Fully unlocked
- **WHEN** all achievements in a known positive total are unlocked
- **THEN** the completed indicator remains and the trophy bar is omitted

#### Scenario: Adjacent HLTB overrun
- **WHEN** HLTB progress shows an overrun beside achievement progress
- **THEN** both remain distinguishable by their label/icon/layout and accessible descriptions

### Requirement: Library section counts describe the actual matching partitions
Focus and Your games headings SHALL state their actual displayed/matching counts. Active search/filter states SHALL disclose matching versus baseline counts where the section is shown. Focus and ordinary games SHALL remain disjoint, and existing omission/recovery behavior for empty sections SHALL be preserved.

#### Scenario: Unfiltered sections
- **WHEN** ordinary Library sections contain visible games
- **THEN** each shown heading states its own section size

#### Scenario: Filtered sections
- **WHEN** a filter narrows a section
- **THEN** the displayed count follows the actual results and its baseline denominator is clear

#### Scenario: Empty matching section
- **WHEN** a section has no matches
- **THEN** its existing omitted-header/empty-results behavior remains usable without introducing an empty grid gap

### Requirement: Library scale has one explicit cached scope across surfaces
Analytics and Settings Data & privacy SHALL expose a shared all-time count of distinct cached ordinary-library entries before hiding/search/filtering, with visible/hidden scope stated. This universe SHALL include admitted owned/shared entries and exclude the separately presented wishlist and removed-shared archive. Copy SHALL identify the app's cached view rather than claiming an authoritative purchased-game total.

#### Scenario: Hidden games
- **WHEN** some cached entries are hidden
- **THEN** cached and visible/hidden scopes remain understandable rather than silently shrinking the cached count

#### Scenario: Shared becomes owned
- **WHEN** one admitted shared entry becomes owned
- **THEN** the distinct cached count does not increase for the same app ID

#### Scenario: Analytics selected period
- **WHEN** a selected activity period is visible near the library-scale summary
- **THEN** the all-time cached scope remains distinct from that period's activity

#### Scenario: Separate wishlist
- **WHEN** wishlist items are shown elsewhere
- **THEN** their count is separately labelled and is not implicitly added to ordinary-library scale

#### Scenario: Home
- **WHEN** Home displays its current progress/collection content
- **THEN** this change adds no library-scale count there

### Requirement: Custom collection overview offers optional roulette
An operable custom collection overview SHALL offer roulette when at least two members satisfy persistent eligibility. Home teasers, collection management forms, derived collections, and archived/inoperable collections SHALL not offer it. Existing overview information/actions SHALL remain usable.

#### Scenario: Operable shortlist
- **WHEN** a custom overview has at least two eligible visible games
- **THEN** a labelled random-choice action is available

#### Scenario: Derived or inoperable collection
- **WHEN** the collection is derived, archived, or otherwise inoperable
- **THEN** roulette is absent

#### Scenario: Overview remains functional
- **WHEN** roulette is dismissed
- **THEN** the normal member/detail/management flow remains usable

### Requirement: Roulette result communicates the actual decision and next step
The result SHALL show the selected game's identity, actual sampled count, relevant exclusion explanation, accessible detail/re-spin/dismiss actions, and an explicit queue action only where applicable. It SHALL use collection-consistent styling without milestone/recommendation claims, and SHALL explain membership invalidation.

#### Scenario: Sample disclosure
- **WHEN** a re-spin excludes the previous result
- **THEN** the displayed count and explanation describe the actual pool rather than all persistent members

#### Scenario: Open detail
- **WHEN** a valid selected game is opened
- **THEN** normal game detail navigation occurs without changing goals or queue order

#### Scenario: Queue write fails
- **WHEN** the explicit Move next mutation fails
- **THEN** failure is shown and no committed-success haptic is emitted

### Requirement: Analytics, History, and game detail explain provenance per screen
Analytics and game detail SHALL each offer one "About these numbers" action, and History SHALL host the same panel in its existing measurement help. The panel classifies period/per-game recorded totals as Tracked, calculated ranking/session/timing/quest/tier summaries as Inferred, and unmodified remote values as Observed. Figures SHALL carry only meaning-changing qualifiers and scope as plain text. Existing cloud contribution presentation SHALL remain available.

#### Scenario: Analytics time pattern
- **WHEN** the time-of-day figure appears
- **THEN** its inline estimated-start qualifier is visible and the panel's time-of-day section describes estimated start-based placement

#### Scenario: History mixed evidence
- **WHEN** History shows a shared or timing-assisted session
- **THEN** the panel's mechanism is conservative/evidence-aware and the session's existing contribution detail remains reachable

#### Scenario: All-time versus selected period
- **WHEN** a library-wide summary sits near period figures
- **THEN** each figure states its actual scope

#### Scenario: Game detail sources
- **WHEN** game detail shows Steam lifetime playtime, tracked playtime, a manual estimate, an HLTB estimate, and achievement rarity
- **THEN** only "your estimate", "HLTB", and "Steam snapshot"-style qualifiers appear beside those figures, and the panel names each source together with when Steam and HLTB data were last saved

#### Scenario: Dense list
- **WHEN** History or Analytics shows many session, day, or game rows
- **THEN** no row repeats a provenance marker, and a row with an estimated portion shows that portion as plain text

### Requirement: Collection pacing explanation names its complete mechanism
Collection Personal Pace presentation SHALL integrate provenance with current confidence states and explain tracked pace/frequency, remaining HLTB work, and applicable deadline/capacity in the collection's "About these numbers" panel. It SHALL preserve the existing conditional deadline action and absence of Personal Pace on basic lists.

#### Scenario: Deadline explanation opened
- **WHEN** the player requests the derivation of a reliable deadline forecast
- **THEN** all applicable inputs are named instead of only a generic session disclaimer

#### Scenario: Missing or learning state
- **WHEN** the overview cannot make a definitive forecast
- **THEN** its existing confidence state remains the leading message

### Requirement: Profile header opens the player profile
Wherever the shell profile header is shown, activating it SHALL open the player profile. The header SHALL be exposed to accessibility services as a single button whose label names the player profile, with a touch target that meets the app's minimum size. Activating it SHALL produce no haptic feedback.

#### Scenario: Opening the profile from a tab
- **WHEN** the player taps the profile header on Home, Library, History, Analytics, or Settings
- **THEN** the player profile opens as a pushed destination

#### Scenario: Opening the profile from a pushed destination
- **WHEN** the player taps the profile header on a pushed destination such as game detail
- **THEN** the player profile opens above that destination, and system Back returns to it

#### Scenario: Screen reader
- **WHEN** a screen reader focuses the profile header
- **THEN** it announces one button that opens the player profile, together with the persona name and presence currently shown, and activating it opens the profile

#### Scenario: Unsaved Settings draft
- **WHEN** the player taps the profile header while a Settings draft has unsaved or invalid edits
- **THEN** the profile opens above Settings, and the draft is intact when the player returns with system Back

#### Scenario: Header unchanged in every other respect
- **WHEN** the header is shown on any destination other than the player profile
- **THEN** its avatar, persona name, presence line, sync indicator, fallbacks, and absence of a level number are unchanged

### Requirement: Library keeps Focus and completion times as separate actions
Each tracked game in Library SHALL offer its Focus action and its completion times as separately named actions, and each SHALL open a surface whose title matches the action. The Focus surface SHALL confirm only the change to Focus. The completion-times surface SHALL show the game's HowLongToBeat state and offer refresh and, where applicable, choosing or changing the match.

#### Scenario: Focus action
- **WHEN** the player chooses Add to Focus or Remove from Focus from a game's menu
- **THEN** a confirmation titled with that action is shown without HowLongToBeat controls

#### Scenario: Completion times from the menu
- **WHEN** the player chooses Completion times from a game's menu at any density
- **THEN** a surface titled Completion times is shown for that game, and it does not change Focus

#### Scenario: Grid shortcut
- **WHEN** the player activates the completion-times button on a grid tile
- **THEN** the same Completion times surface is shown

### Requirement: Library sort and filter controls state what they do
The sort-direction control SHALL use a directional arrow, not an expand or collapse chevron, and SHALL describe the current direction to accessibility services. Every removable active-filter chip SHALL show a remove icon.

#### Scenario: Sort direction
- **WHEN** a section offers sorting
- **THEN** the direction control shows an up arrow for ascending and a down arrow for descending, and its accessible description names the current direction and the one it will change to

#### Scenario: Removing an active filter
- **WHEN** a filter is active
- **THEN** its chip shows a trailing remove icon, is announced as removing that filter, and activating it removes only that filter

### Requirement: Library explains its compact symbols
Library SHALL offer, without onboarding or interruption, an explanation of the symbols and percentages shown on game rows and tiles, and SHALL state what "Not covered" means where that filter is chosen.

#### Scenario: Opening the legend
- **WHEN** the player opens "What the symbols mean" in Library tools
- **THEN** it explains the completion percentage and past-estimate mark, the contributed-XP mark, the achievement count, each HowLongToBeat status symbol and each recency symbol

#### Scenario: Not covered filter
- **WHEN** the player opens Filters
- **THEN** the Not covered choice is accompanied by a plain explanation that the dataset has no time for those games and they have not been looked up

### Requirement: Library names HowLongToBeat consistently
Library buttons, menu items, titles and chips SHALL use "HLTB". Library sentences, errors and accessibility descriptions SHALL use "HowLongToBeat", and the symbol legend SHALL state that HLTB means HowLongToBeat.

#### Scenario: Label and sentence
- **WHEN** Library shows a button that refreshes completion data and a message about a failed lookup
- **THEN** the button says HLTB and the message says HowLongToBeat
