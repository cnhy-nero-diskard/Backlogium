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
- Every profile figure is the *same number* as its counterpart on Home or Analytics. No second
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

### No visual affordance on the header; the affordance lives in semantics

The header gets a ripple, a button role, and a click label ("Open your profile"), with no chevron or
badge. An avatar in an app bar is a well-established "this is you, tap for more" convention.
A chevron would also change pixels on every tab's Roborazzi baseline for a cue that convention
already gives.

*Revisit if* usability feedback shows the entry is not discovered. Adding a chevron then costs one
baseline re-record.

### One profile ViewModel composing existing repository flows

`ui/profile/PlayerProfileViewModel` combines:

| Input | Source | Used for |
|---|---|---|
| identity, totalXp, streaks, lastSyncAt/Error, playtimeBackfilled | `ProfileRepository.profile` | hero, freshness, imported-XP qualifier |
| rule config | `SettingsRepository` (as Home does) | `Gamification.levelState(...)` |
| today's quest | the same day-field path Home uses | quest card |
| 30-day activity | the Analytics ledger path (below) | play activity |
| unlock evidence, rarity | `AchievementInsightsRepository` / `AchievementRepository.unlockedRarityDetails` | highlights |
| identity preference | `SettingsRepository` (new flow) | hero identity |
| credentials state | `CredentialsRepository` | active account, not-connected state |

The ViewModel imports domain types only, so the repository-boundary grep stays clean. It carries
its own calendar input, as Home's does, so crossing midnight re-runs the day and window figures.

### Reconciliation by reuse, not re-derivation

The risky requirement is "profile figure == Home/Analytics figure". Re-deriving 30-day totals
from `dailyProgress` would be simpler, but it diverges from Analytics' ledger in exactly the
cases provenance cares about: shared-game presence, recovery allocations, window clipping, and
undated credit.

- **Level/XP:** call the same `Gamification.levelState` with the same coerced config. Extract
  Home's small call site into a shared helper if that avoids duplicating the coercion.
- **Today's quest:** extract `homeDayFields` plus the `observeDay` keying into a domain-level
  function (it is currently `ui/home`-internal) that both ViewModels use.
- **30 days:** extract the part of `AnalyticsViewModel` that turns a window into a
  `DatedActivityLedgerSnapshot` and then into tracked minutes, active days, and quest-met days.
  The result is a use case taking `(account, zone, today, THIRTY_DAYS)`, which Analytics keeps
  using with its selected window. The profile depends on that use case, not on
  `ui/analytics`. `AnalyticsWindow`/`AnalyticsWindowBounds` move with it, or the use case takes
  plain `LocalDate` bounds.

Equality tests then compare the profile ViewModel with the Home and Analytics ViewModels over the
same fixtures, so a later change to either side breaks the test instead of silently diverging.

*Alternative rejected:* a profile-specific `dailyProgress` sum. It would ship faster but disagree
with Analytics on mixed-source days, which is exactly the case where a screenshot can mislead.

### The first viewport is the screenshot

Layout, top to bottom:

```
┌──────────────────────────────────────────┐
│ ←  Profile                   [eye toggle] │  pushed top bar; toggle = identity preference
├──────────────────────────────────────────┤
│ (avatar)  persona name (≤2 lines)        │
│  Backlogium level 14  ▓▓▓▓▓▓░░  620/900 XP│  all-time · Inferred [· incl. imported history]
│  (flame) 12-day · longest 31 · all-time │
│  Synced 8 Dec 2026, 14:02                │  freshness (or failed / never synced)
├──────────────────────────────────────────┤  ← compact-phone first viewport ends ≈ here
│ Today's quest       45 / 60 min · Tracked│
│ Last 30 days  9 Nov – 8 Dec              │
│   14h 20m tracked · 18 active days       │
│   9 quests met (Inferred)                │
│ Achievement highlights                   │
│   Rarest: <name> · <game> · 2.1% at sync │
│   Recent: <name> · <game> · 6 Dec        │
└──────────────────────────────────────────┘
```

Each card below the hero states its own period, so cropping one card still leaves it truthful.
Provenance uses the existing `ProvenanceDisclosure` inline qualifier plus a reachable explanation.
The explanation is not needed to read the figure. One card-level disclosure may cover figures
that share a mechanism, as derived-data-provenance allows.

*Alternative rejected:* a separate "share mode" that rearranges the page for screenshots. It
duplicates the layout, and the issue's own wording ("useful screenshot composition") is met by
making the normal page self-describing.

### Identity visibility preference

The preference is a boolean on `SettingsRepository`, stored in the existing settings DataStore
(key `profile_identity_visible`, default `true`). It is controlled by an eye toggle in the profile's
top bar, labelled "Show my Steam name and avatar" in semantics. When it is off, the hero uses the
same neutral pair as the header's never-synced fallback ("Steam player" + the user glyph), so there
is exactly one neutral identity in the app. Only the profile reads it.

It is device-wide, not per account. It describes how this person wants their screenshots to look on
this phone, so an account switch does not reset it.

*Alternatives rejected:*
- **Per-visit (not persisted).** The player would have to remember to hide identity before every
  screenshot, and the default would leak it.
- **A Settings ▸ Privacy control.** It would be far from where the player sees its effect. It can
  be added to Settings search later without spec change if requested.

### Open the Steam profile from the top bar

Added after the first build, on review feedback. A Steam-brand icon button in the top bar, beside
the identity toggle, opens `https://steamcommunity.com/profiles/<id64>` (`SteamRoutes.profileUrl`).
It follows Game detail's store link: an `https` URL that Android hands to the Steam app when it is
installed and claims the link, and to a browser otherwise. A `steam://` scheme would simply fail
for anyone without the app.

The SteamID still never enters `PlayerProfileUiState`. The ViewModel resolves the URL from the
credentials only when the button is tapped, so neither the rendered text nor the accessibility tree
can carry it, and the "identifiers absent in every state" test keeps holding. The button is shown
whatever the identity toggle says: an icon reveals nothing in a screenshot, and hiding identity is
about the picture, not about losing a way to Steam.

*Alternative rejected:* a labelled "View on Steam" pill under the name. It is more discoverable but
adds a line to the hero, which the same review called cluttered, and the brand glyph in an app bar
already reads as "open in Steam".

### Periods are stated once per section

Also from review: one provenance line under every figure, each repeating its period, made the
cards read as small print. Each figure keeps its own marker, but on the same line as the figure.
The period is stated once, in the heading of the section that holds it: "All time" over the
progression, "Today's quest", and "Last 30 days" with its dates. A cropped section still states its
period, which is what the screenshot rule needs. The accessibility description still carries the
period for every figure. Meaning-changing qualifiers (imported history, family-shared play) stay
visible as a caption under the figure they change.

### Achievement highlights

- **Rarest:** the minimum `rarityPercent` from `unlockedRarityDetails`, after hidden-game
  exclusion. Ties resolve by most recent unlock and then app ID, so the choice is deterministic.
  The percent is labelled as recorded at sync (the frozen snapshot used for tiering), matching
  Game detail's snapshot-vs-current distinction.
- **Recent:** the last N (3) from dated unlock evidence. `unsupportedUnlocks` are never
  treated as recent.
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
  for public posting, and the toggle sits in the visible top bar. Recorded as a non-goal so it is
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
