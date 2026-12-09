# Design

## Context

See proposal.md for motivation and specs/ for the required behaviour. Current state that shapes the
approach:

- `ProfileHeader` (`ui/components`) is the shell `Scaffold.topBar`, rendered on **every** route
  while credentials are configured. It is inert by an explicit decision in
  `2026-07-27-add-steam-profile-header` ("a no-op tap target is worse than none"). This change
  answers that design's open question.
- `AppBottomNavigation` already renders nothing when `topLevelDestination(route)` is null, so any
  pushed route gets "no bottom navigation" for free. `NavigationViewport` gives pushed routes
  ordinary insets.
- Home computes level/XP through `Gamification.levelState(totalXp, config.coercedToSafeCeilings())`,
  and today's quest through `homeDayFields(...)` plus `DailyActivityRepository.observeDay(...)`.
- Analytics' 30-day figures come from `SessionRepository.datedActivityLedgerSnapshot(...)`, using
  bounds from `AnalyticsWindow(today, THIRTY_DAYS).resolveActivityBounds(today, earliestTracked)`.
  That window is clipped to the first tracked date and excludes undated (pending date-unknown)
  credit.
- `PlayerProfile.lastSyncAt` only advances on a successful sync (`updateSyncStatus`). A failure
  writes `lastSyncError` alone (`updateLastSyncError`), so "last successful sync" and "latest
  attempt failed" can both be read without new state.
- Settings ▸ Library & games already owns the Observed Steam account figures (`SteamProfileCard`,
  from `2026-12-04-issue234-…`), including hidden owned games.
- The provenance vocabulary and `ProvenanceDisclosure` component landed in
  `2026-12-08-disclose-data-provenance`.

## Goals / Non-Goals

**Goals:**
- One profile surface whose first viewport works as a screenshot without its surroundings.
- Every profile figure is the *same number* as its counterpart on Home or Settings. No second
  derivation.
- Zero new network traffic, persistence schema, or engine logic.

**Non-Goals:**
- A shared "share card" component for Home/Analytics/Detail. Those were framed by #160 and
  `3c-…`. This change only verifies them (see Migration Plan).
- Perfect-game or completion highlights. `DatedCompletionEvidence` exists, but completion
  semantics (observed-at vs. achieved-at, `unsupportedCompletions`) need their own wording. Deferred.
- Steam-only profile features: badges, friends, inventory, comparisons, showcases chosen by the
  player.
- Backing up the identity preference.

## Decisions

### A pushed `profile` route; the header owns the entry and is suppressed there

Add `ROUTE_PLAYER_PROFILE = "profile"` alongside the other pushed routes in `BacklogiumAppRoot`.
`ProfileHeader` gains an `onOpenProfile` callback and a `clickable(role = Button,
onClickLabel = …)` over the whole row, with the row merged into one semantics node. The shell passes
`visible = route != ROUTE_PLAYER_PROFILE`. The header stays in `ui/components` and stays a pure
shell concern.

Navigation uses `navigate(ROUTE_PLAYER_PROFILE) { launchSingleTop = true }`, and when a profile is
already on the back stack it uses `popBackStack(ROUTE_PLAYER_PROFILE, inclusive = false)` instead.
This enforces "at most one profile" without the `saveState`/`restoreState` tab machinery. That
machinery belongs to top-level destinations, and a profile is not one.

*Alternatives rejected:*
- **A sixth tab.** This breaks the five-tab contract that collections and gap-plan also kept, and
  puts the bottom bar back on a screenshot surface.
- **Keep the header visible above the profile.** It would show a slim identity strip on top of an
  identity hero, and leave a tap target that can only reopen the current screen.
- **A per-screen header click handler.** The header is shell-level so that no screen has to
  re-declare it. The entry point follows the same rule.

### A trailing chevron signals the header opens a screen

The whole header is one button with a ripple, a trailing chevron, and an "Open your profile" click
label. The chevron helps players discover the profile when the header also shows presence or sync
status.

### One profile ViewModel composing existing repository flows

`ui/profile/PlayerProfileViewModel` combines:

| Input | Source | Used for |
|---|---|---|
| identity, totalXp, streaks, lastSyncAt/Error, playtimeBackfilled | `ProfileRepository.profile` | hero, freshness, imported-XP qualifier |
| rule config | `SettingsRepository` (as Home does) | `Gamification.levelState(...)` |
| Steam level, games owned, Steam playtime | `ProfileRepository.steamLibraryStats` (as Settings) | lifetime record |
| active days, quest-met days since tracking began | the Analytics ledger use case, bounded from the first tracked date to today | lifetime record |
| achievements unlocked | confirmed, locally stored unlock evidence | lifetime record |
| unlock evidence, rarity | `AchievementInsightsRepository` / `AchievementRepository.unlockedRarityDetails` | highlights |
| identity preference | `SettingsRepository` (new flow) | hero identity |
| credentials state | `CredentialsRepository` | active account, not-connected state |

The ViewModel imports domain types only, so the repository-boundary grep stays clean. It carries
its own calendar input, as Home's does, so crossing midnight re-runs the streak and the
since-tracking-began figures.

### Reconciliation by reuse, not re-derivation

The risky requirement is "profile figure == Home/Settings figure". Re-deriving tracked totals
from `dailyProgress` would be simpler, but it diverges from Analytics' ledger in exactly the
cases provenance cares about: shared-game presence, recovery allocations, window clipping, and
undated credit.

- **Level/XP:** call the same `Gamification.levelState` with the same coerced config. Extract
  Home's small call site into a shared helper if that avoids duplicating the coercion.
- **Steam figures:** read `ProfileRepository.steamLibraryStats`, the flow Settings ▸ Library &
  games renders, so hidden owned games are counted the same way and no second query exists.
- **Today's quest (landed, no longer read by the profile):** `homeDayFields` plus the `observeDay`
  keying moved into a domain-level function that Home uses. The profile dropped its quest card
  (see "A lifetime record replaces today's quest and 30 days").
- **Tracked days since tracking began:** extract the part of `AnalyticsViewModel` that turns a window into a
  `DatedActivityLedgerSnapshot` and then into tracked minutes, active days, and quest-met days.
  The result is a use case that Analytics keeps using with its selected window. The profile calls
  it with plain bounds from the first tracked date to today, so its active days and quest-met days
  come from the same ledger. It depends on that use case, not on `ui/analytics`. `AnalyticsWindow`/`AnalyticsWindowBounds` move with it, or the use case takes
  plain `LocalDate` bounds.

Equality tests then compare the profile ViewModel with the Home and Settings ViewModels over the
same fixtures, so a later change to either side breaks the test instead of silently diverging.

*Alternative rejected:* a profile-specific `dailyProgress` sum. It would ship faster but disagree
with Analytics on mixed-source days, which is exactly the case where a screenshot can mislead.

### The first viewport is the screenshot

Layout, top to bottom:

```
┌──────────────────────────────────────────┐
│ ←  Profile             [About stats]  ⋮ │
├──────────────────────────────────────────┤
│ (avatar)  persona name (≤2 lines) [Steam]│
│  Last synced 8 Dec 2026, 14:02           │
│  All time                                │
│  Backlogium level 14  ▓▓▓▓▓▓░░·          │
│  620 / 900 XP to next level   12,345 XP  │
│  (flame) Streak: 12 days · best 31 days  │
├──────────────────────────────────────────┤  ← compact-phone first viewport ends ≈ here
│ Lifetime                                 │
│   Steam level 42 · 312 games · 1,840 hrs │
│   2,114 achievements unlocked            │
│   Since 3 Feb 2026: 211 active days,     │
│   96 quests met                          │
│ Achievement highlights                   │
│   Rarest: <name> · <game> · 2.1%         │
│   Recent: <name> · <game> · 6 Dec        │
└──────────────────────────────────────────┘
```

The progression card uses the accent to draw attention to level, XP, and streaks, with the level
and streak numerals in the display face Home uses for them. Later cards state their periods and use
quieter surfaces. Before the first sync, one message tells the player when
their progress and achievements will appear.

*Alternative rejected:* a separate "share mode" that rearranges the page for screenshots. It
duplicates the layout, and the issue's own wording ("useful screenshot composition") is met by
making the normal page self-describing.

### A lifetime record replaces today's quest and 30 days

The profile describes the player as a whole. Today's quest is a daily figure and the 30-day card a
windowed one; Home and Analytics, the screens a player usually comes from, already show both in
detail. A single lifetime record takes their place:

- **Steam's account figures,** labelled as Steam's: Steam level, games owned, and Steam lifetime
  playtime, from the same flow Settings renders. Steam's cumulative minutes are the quantity
  authority for playtime elsewhere in the app, so Steam's lifetime playtime is the profile's only
  playtime figure.
- **Achievements unlocked** across the account, from confirmed local unlock evidence. Hidden games'
  unlocks count, since a count names no game.
- **Active days and quests met since tracking began,** from the Analytics ledger with that start
  date stated, because Backlogium cannot know days before it started tracking.

*Alternatives rejected:*
- **Keep today's quest and the 30-day card.** They duplicate Home and Analytics and describe a day
  or a month rather than the player.
- **A Backlogium all-time tracked playtime beside Steam's.** Two lifetime playtimes would disagree
  whenever play predates tracking or Steam credits playtime Backlogium never observed, and a
  screenshot cannot explain why.
- **A completion record (games completed, perfect games).** Still deferred, as in Non-Goals:
  completion semantics need their own wording.

This reverses the earlier decision that kept the Steam account figures in Settings only. They now
appear on both surfaces with the same values.

### Identity visibility preference

The preference is a boolean on `SettingsRepository`, stored in the existing settings DataStore
(key `profile_identity_visible`, default `true`). It is a checkable item, "Show my Steam name and
avatar", in the top bar's overflow menu. It is set once and then left alone, so it stays out of the
hero, where it would be printed into every screenshot. When identity is hidden, the
hero uses the header's neutral fallback, "Steam player" with the user glyph. Only the profile reads
this preference.

It is device-wide, not per account. It describes how this person wants their screenshots to look on
this phone, so an account switch does not reset it.

*Alternatives rejected:*
- **Per-visit (not persisted).** The player would have to remember to hide identity before every
  screenshot, and the default would leak it.
- **A Settings ▸ Privacy control.** It would be far from where the player sees its effect. It can
  be added to Settings search later without spec change if requested.

### Open the Steam profile from the hero

A tonal Steam icon button, labelled "View on Steam" for accessibility, at the end of the name row
opens
`https://steamcommunity.com/profiles/<id64>` (`SteamRoutes.profileUrl`).
It follows Game detail's store link: an `https` URL that Android hands to the Steam app when it is
installed and claims the link, and to a browser otherwise. A `steam://` scheme would simply fail
for anyone without the app.

The SteamID still never enters `PlayerProfileUiState`. The ViewModel resolves the URL from the
credentials only when the button is tapped, so neither the rendered text nor the accessibility tree
can carry it, and the "identifiers absent in every state" test keeps holding. The button is available
on a connected profile in either identity state.

### One explanation for the profile

Each card names its period in its heading. The value and period are announced together for screen
readers. The persistent "About stats" button opens one scrollable explanation with sections
for progression, the lifetime record (which figures are Steam's and which Backlogium tracked), and
achievement highlights. Imported XP is mentioned there when it contributes. The profile's figures are read-only
values with no per-figure help actions.

### Achievement highlights

- **Rarest:** the minimum `rarityPercent` from `unlockedRarityDetails`, after hidden-game
  exclusion. Ties resolve by most recent unlock and then app ID, so the choice is deterministic.
  The percent comes from the frozen sync snapshot used for tiering. "About stats" explains
  that source alongside the dates and tiers.
- **Recent:** the last N (3) from dated unlock evidence. `unsupportedUnlocks` are never
  treated as recent.
- Both lists use Game Detail's achievement icon and rarity glow. The profile reads the same stored
  artwork from the local image cache and uses a trophy when it is unavailable.
- Tapping a highlight navigates to `game_detail/{appId}` above the profile.

### Haptics

None. Opening the profile is navigation and the toggle is a settings change. Both are silent under
the shared haptic vocabulary, and `ui/profile` calls no haptic API.

## Risks / Trade-offs

- **Extracting the Analytics ledger path disturbs a heavily specified screen.** → Move code
  without changing behaviour, under Analytics' existing unit tests and goldens. Land the move
  first, as its own commit, with the goldens unchanged.
- **A preference that is off and later lost on restore.** A restore onto a new device shows identity
  again by default. → Accepted: the surface is for screenshots the player takes deliberately, not
  for public posting, and the identity control is one menu away on the profile. Recorded as a non-goal so it is
  a conscious choice.
- **The first-viewport guarantee depends on window size.** → Specify it against a compact phone
  window at default font scale only, and verify it with a Roborazzi capture at that size. Larger
  fonts reflow and scroll by design.
- **The header becoming tappable could fire during a Setup re-run or a Settings draft.** → Setup and
  onboarding are pushed routes like any other, and the profile pushes above them without popping.
  A Settings draft is held by the graph-scoped `SettingsViewModel`, which survives a push. Both
  are covered by scenarios.
- **Neutral name collides with the never-synced fallback.** In a screenshot, "Steam player" cannot
  tell "hidden" from "not yet synced". → Intended: neither case should reveal anything, and the
  freshness line already distinguishes never-synced.

## Migration Plan

No data migration. One new DataStore key with a safe default.

1. Move the Analytics window-to-ledger-totals derivation and Home's quest day-fields into shared
   domain functions. Behaviour stays the same, and existing tests and goldens stay green.
2. Add the preference flow and setter on `SettingsRepository`.
3. Add `ui/profile` (ViewModel and screen) and the route, then make the header clickable and
   suppress it on the route.
4. Record the new profile goldens (light/dark × narrow/wide; populated, sparse, never-synced,
   identity-hidden, large-font). Re-record the tab baselines in the same change if the header's
   pixels moved.
5. Verify, without redesigning, that Home, Analytics, and Game detail still meet their existing
   screenshot-framing requirements, and record the result in the PR.

Rollback: remove the route and the header callback. The DataStore key is ignored if left behind.
