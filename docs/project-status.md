# Project status

This snapshot covers Backlogium 2.14.1 at commit `f795641e`.
[Release notes](https://github.com/cnhy-nero-diskard/Backlogium/releases/tag/v2.14.1)
· [Changes since 2.0.0](https://github.com/cnhy-nero-diskard/Backlogium/compare/v2.0.0...v2.14.1)

## Release snapshot

| Area | State at v2.14.1 |
| --- | --- |
| Android app | Home, Library, History, Analytics, and Settings. Verified Steam onboarding offers optional initial sync, offline Steam artwork download, and shared HowLongToBeat data. The identity header opens a player profile with level, streak, and lifetime Steam stats. Settings is grouped by task and searchable. [Player profile](../openspec/specs/player-profile/spec.md) |
| Paired Windows PC | The desktop agent reports Steam installations over the local network. Library can filter to **Ready to play**. Game detail can request **Play on Desktop** and report separately when Steam sees the game running on the account. [Desktop setup](desktop-agent-setup.md) |
| Backlog planning | Focus games, custom and smart collections, completion goals, ordered queues, deadline archives, Personal Pace forecasts, gap-plan suggestions, and a random pick from a custom collection. Library also surfaces Family Shared games and recently added or returned games, and supports bulk selection. The wishlist has its own Library tab with regional prices, verified sale expiry, and Steam bundles. [Wishlist](../openspec/specs/wishlist/spec.md) |
| Play and progress | History groups sessions, quest results, and achievement unlocks by day, with daily XP and dated unlocks from before tracking began. Analytics adds comparisons, play insights, and momentum to playtime, streaks, rarity, and most-played games. XP comes from playtime and rarity-weighted Steam achievements. [Play insights](../openspec/specs/play-insights/spec.md) · [Gamification](../openspec/specs/gamification/spec.md) |
| Playtime recovery | Steam cumulative minutes determine how much time is credited. Validated timing evidence can place those minutes, and a half-hour Steam reporting step between close checks becomes a session with approximate times. History and Analytics distinguish timestamped play from unknown-time and estimated attribution, and an **About these numbers** panel on each covered screen explains its figures. [Recovery spec](../openspec/specs/playtime-recovery/spec.md) |
| Completion estimates | The release-served HowLongToBeat dataset is the primary source. Explicit single-game and batch lookups fill gaps, with match review and optional contribution export. An exported contribution reveals the included Steam app IDs. [Dataset tooling](../tools/hltb-dataset/) |
| Offline data and backups | Room and DataStore preserve local progress and settings. Credentials use an Android Keystore-backed key. Steam artwork can be downloaded on demand. Version 4 backups preserve recovery metadata and deadline archives, and the app can retain rolling local snapshots or back up automatically to a folder you choose, which survives a reinstall. [Backup spec](../openspec/specs/backup-restore/spec.md) |
| Optional cloud presence | A Firebase function records raw Steam presence observations. Android can read recent data and explicitly acquire and apply a complete, bounded historical range. The on-device engine owns sessions, playtime, and XP. [Cloud operations](../functions/README.md) |
| Sync, updates, and diagnostics | Sync commits playtime baselines and related progress atomically. Achievement updates use refresh tiers and weekly cold-tier reconciliation. Release builds can discover and verify app updates, show notes for skipped releases, and optionally announce newer HowLongToBeat datasets. Diagnostics expose persisted timings, presence decisions, and request counters. [Steam sync](../openspec/specs/steam-sync/spec.md) · [App updates](../openspec/specs/app-updates/spec.md) |

The [architecture map](architecture-map.md), [screen reference](ui-screens-descriptor.md),
and [OpenSpec capabilities](../openspec/specs/) cover implementation and behavior in
more detail. The [OpenSpec change directory](../openspec/changes/) records active
proposals and archived decisions.

## Open work at the release

- The planned OBS Browser Source overlay would surface Steam presence and could
  show quest completions, streak milestones, and level-ups.
- Cloud-observed playtime should take priority over recovery estimates, and past
  attribution needs repair. This is the top-priority open bug:
  [issue #244](https://github.com/cnhy-nero-diskard/Backlogium/issues/244).
- A browser transport for maintainer-run HowLongToBeat dataset refreshes is proposed in
  [pull request #260](https://github.com/cnhy-nero-diskard/Backlogium/pull/260).

## Previous snapshot

<details>
<summary>November 12, 2026 · commit ffc28ff2</summary>

This snapshot reflects `origin/master` at `ffc28ff2`. The offline-first Android
product loop now includes smart collections, Personal Pace forecasts, gap-plan
suggestions, wishlist and shared-game discovery, hidden-game management, grouped
Settings, and authenticated cloud-history acquisition. October's missed-playtime
recovery and subsequent hardening preserve Steam-authoritative quantities while
labeling uncertain dates separately from timestamped sessions. Recent maintenance
also retries transient release-metadata failures and verifies host-GPU settings
for local Android emulators.

This is an implementation snapshot, not a claim that every device-specific check
has been completed. Active OpenSpec proposals are separate from shipped capabilities.

HowLongToBeat completion data now arrives primarily through a shared, release-served dataset.
Automatic/background library-wide scraping is gone. Lookups are user-triggered:
per game, for a selected batch, or through Library Tools → Refresh uncovered HLTB
data / Force refresh all HLTB data. Resolved matches can be exported as
privacy-disclosed contributions to grow shared coverage.

| Area | Current state |
|---|---|
| Android client | Five top-level destinations — Home, Library, History, Analytics, and Settings — with onboarding (and its guided first-run setup takeover), game detail, HLTB review, collections, and diagnostics as pushed surfaces. |
| Local product loop | Implemented: Steam onboarding/sync, credential verification, local sessions and XP, quests/streaks, shared HLTB data with explicit per-game lookup, genres, custom collections, analytics, live monitoring, backups, and settings. |
| First-run setup | Credentials are verified against Steam before they are accepted. A guided setup then offers an opt-in checklist — initial sync, offline Steam asset download, and shared HLTB dataset download — each with its own progress, failure isolation, and retry; any stage can be re-run later from Settings. |
| In-app updates | Release builds discover newer GitHub Releases (≈ daily, plus on demand), present readable categorized release notes, and install after two-stage verification. The whole path is absent from builds a published release cannot upgrade. |
| Offline Steam assets | A manually triggered, one-time asset download (game icons / headers / hero art, profile avatar, achievement icons) stored in app-private storage with an integrity-checked manifest; it never chains off sync or any schedule. |
| Sync write integrity | A poll's raw persistence (sessions, playtime baselines, daily progress, profile fields) commits as one atomic unit; concurrent polls re-read baselines at commit so an increase is never double-counted; the sync writes only Steam-owned game/profile columns, never app-owned ones; rule-config changes are versioned and compared at commit so derived values can't persist under superseded rules. |
| Achievement sync | Tiered hot/warm/cold/never selection is merged. Normal sync is bounded; cold-tier reconciliation runs weekly on charging + unmetered network or from the forced Settings action. Reconciliation and the sync's in-line refresh are serialized against each other, and achievements Steam stops returning are tombstoned rather than deleted or left to drift. |
| Playtime recovery | Durable per-game observation baselines recover newly observed Steam minutes after downtime. Validated timing evidence places a bounded share, and one half-hour reporting step beyond a short gap becomes an approximate session; remaining minutes retain explicit unknown-time or multi-day estimated attribution. Reconciliation conserves credited quantity; v3 backups preserve recovery metadata. |
| Discovery & planning | Smart collections, Personal Pace, deadline-based gap plans, wishlist prices, shared-game filtering, hidden games, and Added recently sorting complement custom collections. |
| Cloud presence | The one-minute Firebase Admin writer and authenticated bounded reader are implemented. Android can explicitly acquire and re-file a confirmed historical range; Firestore rules still deny direct client reads, and OBS does not consume the log. |
| Diagnostics & haptics | Sync run records, per-request timing, presence decisions, and rolling request counters (24h / 30d / 365d, surviving run pruning) are recorded and readable in release builds. A single haptics authority owns every platform haptic on the earned/committed moments. Library density/visual and per-list sort-direction refinements shipped. |
| Verification | Kotlin/JVM and Android unit tests, instrumentation checks, Roborazzi visual baselines, compile checks, and function builds are available. Recovery acceptance evidence is recorded in the [hardening archive](../openspec/changes/archive/2026-10-22-harden-playtime-recovery-post-merge/). |

</details>
