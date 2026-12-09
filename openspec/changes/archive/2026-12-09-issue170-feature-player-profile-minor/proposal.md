# Proposal

Source issue: [#170 — Open a Steam-inspired player profile and make progress easy to screenshot](https://github.com/cnhy-nero-diskard/Backlogium/issues/170)
(feedback F21, F26; coordination index #174).

Prerequisite changes: none outstanding. This change reuses behaviour already archived by
`2026-07-27-add-steam-profile-header` (the shell identity header),
`2026-12-04-issue234-uipolish3-enhancement-settings-navigation-minor` (the Settings Steam profile
card), and `2026-12-08-disclose-data-provenance` (the Observed / Tracked / Inferred vocabulary).

## Why

The identity header at the top of the shell is deliberately inert: its original design left "should
tapping the header do anything?" open because a no-op tap target is worse than none. Players now
want that tap to open a profile, a single place where their Backlogium progress is put together
and makes sense in a screenshot. Today the same facts are spread over Home cards, Analytics, and
Settings, each relying on context (a period selector, a banner, a tap-to-explain marker) that a
screenshot crops away.

## What Changes

- The shell's identity header becomes an accessible button that opens a new pushed **player
  profile** destination. System Back returns to the previous screen, and the app bottom navigation
  is absent there, as on every other pushed destination.
- The shell header is not rendered on the profile destination. The profile's own hero shows the
  identity.
- The profile presents, from local data only:
  - a hero with the Steam avatar and persona name, the **Backlogium** level and XP progress, and
    the current/longest streak;
  - a lifetime record of the player as a whole: the Steam level, games owned, and Steam lifetime
    playtime labelled as Steam's; achievements unlocked; and the active days and quests met since
    Backlogium began tracking. Today's quest and windowed play figures stay on Home and Analytics,
    which already describe them in detail;
  - achievement highlights from confirmed, locally stored unlock evidence.
- Figures show their units and periods, and the profile shows when it last synced. One "About these
  stats" action explains sources and calculations.
- A persisted **"Show my Steam name and avatar"** preference, on by default and set on the profile,
  swaps the persona name and avatar for a neutral presentation. The profile never shows the SteamID,
  the Steam Community profile URL, or any credential.
- The Steam level, owned-game count, and Steam lifetime playtime appear in the lifetime record,
  labelled as Steam's, with the same values as Settings ▸ Library & games, including hidden owned
  games. Steam's lifetime playtime is the profile's only playtime figure. The SteamID, profile URL,
  and credentials never appear.
- Out of scope: image export, public posting, and any Steam community feature (badges, friends,
  inventory, comparisons). Home, Analytics, and Game detail are **verified, not redesigned**: #160
  and `3c-clarify-analytics-featured-game-scope` already gave them figure-level screenshot framing.

## Capabilities

### New Capabilities
- `player-profile`: the player profile destination: what it presents, how each figure declares
  scope and provenance, its empty/sparse/offline states, and the identity-visibility preference.

### Modified Capabilities
- `app-ui`: adds a requirement that the shell profile header is an accessible entry point to the
  player profile. The existing **Steam profile header** requirement stays as written: it only
  requires the header on top-level screens, so leaving it off the pushed profile needs no change.
  Its guarantees (offline identity, fallbacks, presence, no level number) are kept.
- `derived-data-provenance`: gives the profile one explanation action for the whole screen.

## Impact

- **App UI:** `ui/components/ProfileHeader.kt` (click affordance, semantics, route-based
  suppression), `ui/BacklogiumAppRoot.kt` (new pushed route), and a new `ui/profile/` package
  (screen and ViewModel).
- **Data:** read-only composition over `ProfileRepository` (including `steamLibraryStats`), the
  tracked-history activity ledger, `AchievementInsightsRepository`/`AchievementRepository`, and the gamification outputs already
  exposed to Home. No Room migration. One new boolean preference on `SettingsRepository`. The
  repository boundary invariant holds: no storage types under `ui/`.
- **Network / cloud:** none. No new Steam request, sync, or cloud read.
- **Haptics:** none. Opening the profile and toggling the preference are navigation and settings
  interactions, which the haptics vocabulary leaves silent.
- **Visual baselines:** a new golden set for the profile (light/dark, narrow/wide, populated, sparse,
  identity-hidden, large font). The shell entry adds a chevron to the existing identity strip.
- **Backup/restore:** unaffected. The identity preference is a device display preference and is
  not exported (see design.md).
