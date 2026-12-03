# Design

## Context

The September Settings design introduced four routes, one graph-scoped state holder, and a control inventory. Newer features added control paths that the original inventory did not enumerate, including desktop pairing, notification controls, the wishlist storefront, and Match Center. The current detail header scrolls with the card stack. The offline baseline audit also reproduced [#232](https://github.com/cnhy-nero-diskard/Backlogium/issues/232) with the keyboard open at 360 dp and 150% text. The route and state model builds on the [September design](../archive/2026-09-24-restructure-settings-information-architecture/design.md).

## Goals / Non-Goals

- Give players predictable task routes, succinct status, and direct navigation from search.
- Keep the existing Settings graph responsible for settings data, operation state, and effects. Repositories, workers, persistence, and the feature-specific validation and confirmation flows remain the source of behavior.

## Decisions

### Assign each existing action a canonical home

The following table is the starting ownership map. Expand the current inventory to cover operation-level actions, active states, dialogs, and build and configuration conditions before moving controls.

| Current entry or feature | Canonical destination |
| --- | --- |
| Steam credentials and setup | Steam account. Open the existing credential editor and setup checklist. |
| Steam profile and library stats | Library & games. Use the connected SteamID64 for the community profile link and the saved Steam profile and owned library for the stats. |
| Shared game import and restore, removed shared games, hidden games, wishlist storefront | Library & games. Reuse the Hidden games route, existing visibility safeguards, and saved storefront preference. |
| Live Monitor, daily quest and player-facing rules | Gameplay & tracking. Keep expert rule constants in Advanced & diagnostics. |
| Achievement watch and its Live Monitor prerequisite, achievement unlock alerts, progress alerts, system notification settings | Notifications. Prerequisite prompts link directly to Live Monitor. |
| Steam sync and reconciliation, operation status, cloud reader, Steam history import or reset, cloud range acquisition, apply and re-file or undo | Synchronization. Complex cloud connection and history actions open focused pages. |
| Discover, manually enter an address, verify and pair, view connection and installations, refresh, unpair | Desktop companion. Use the paired-device model for connection status and a scrollable installation list with local or public Steam metadata. |
| Offline Steam artwork, download and cancel, automatic snapshots, retention and interval, backup export/import, snapshot restore/delete | Storage & backups. Put backup and snapshot management on a focused page. |
| Dataset status and check, contribution disclosure and export, game matching | Completion times. Link directly to the existing Match Center route. |
| Existing data-sharing disclosures, permission controls and account access | Privacy & permissions. Link to the owning feature or OS control and show useful context. |
| Diagnostics, expert rule drafts and recomputation preview | Advanced & diagnostics. Open the existing diagnostic route and keep draft save/discard reachable. |
| Installed version, project links, check, release notes, and update preview | About & updates. The installed version and public project links appear in every build. In-app update controls and results are limited to upgradeable builds. |

Steam account is above the three sections. Preferences contains Library & games, Gameplay & tracking, and Notifications. Connectivity & data contains Synchronization, Desktop companion, Storage & backups, and Completion times. Application contains Privacy & permissions, Advanced & diagnostics, and About & updates. Keep the current top-level Settings entry and make each complete task reachable from its overview row. Cross-links use the canonical route, including readiness prompts that currently carry their own action button.

The wishlist change `issue171-enhancement-wishlist-sale-expiry-minor` defines storefront behavior and defers to app-settings for placement in the task-based layout. Account & sync owns the control while the four-group layout is active. When the task-based layout ships, Library & games becomes the sole destination for the same Auto and country override preference. Search and any retained arrival paths route to that destination. The active layout determines placement in either implementation and archive order.

The Steam profile card opens the community profile as soon as credentials are configured. An account-scoped Room read supplies the persona name, available Steam level, synced owned-game count, and Steam playtime after a successful library sync. The totals include hidden owned games and use Steam's saved cumulative minutes. Settings search indexes the public profile label and synonyms.

### Keep operation ownership at the graph

Reuse the existing graph-scoped Settings state holder and host its activity result launchers, shared feedback, and dialogs where navigation cannot accidentally duplicate or drop them. Split the long composable by feature and use a sticky header on detail, search, and focused pages. Preserve the external entry behavior for existing setup, hidden games, matching, diagnostics, update preview, and registered links. Let Back unwind nested screens to their arrival route, with search query and overview position restored. Carry dirty-rule handling through toolbar, system Back, tab return, and direct links.

Splitting state across separate screen ViewModels would risk duplicating collectors and losing an in-flight operation during a route change. A feature that already owns a narrower controller, such as desktop pairing, can retain it with the necessary lifetime. The Desktop companion route uses the focus and IME behavior from #232 and verifies it in the new shell.

### Use one local destination index

Describe each searchable item with a stable setting ID, localized label and synonyms, a canonical target, and an availability rule drawn from the existing control state. Use the same destination information for overview and deep navigation. Search matches these resources locally, never actual settings values. Hide unavailable build-only controls. A temporarily blocked action can resolve to a useful prerequisite or a reachable explanation. Search opens the matching page and can identify the control without triggering it. Preserve independent return state for a search-origin visit.

An index built from the old card names would go stale as controls move. An index of current values would expose private data. Canonical IDs and display metadata provide stable routes without either problem.

### Put progress and consent next to the appropriate control

Use shared Material 3 preference, switch, section, status, and destructive-action components with existing theme tokens. Reserve larger cards for meaningful grouped summaries and exceptional states. Progress and retry stay visible in the relevant page, including offline or constraint waits. Routine confirmations use the shared transient pattern. Expose small contextual status on the overview when it points to useful action. Leave sensitive reader and account values at their guarded controls and preserve all existing permission, consent, validation, cancellation, and destructive-action flows.

## Risks / Trade-offs

- A control can disappear when navigation changes → Maintain a before-and-after action inventory and test conditional routes across debug, release, configured, and unconfigured states.
- Search or Back can leave a dialog, operation, or rule draft behind → Exercise the same effect host and active state through navigation, recreation, and restart.
- Focused forms can conflict with system insets → Test Back and scrolling under the floating shell, and verify both the address and fingerprint/PIN steps with the software keyboard.
