# Desktop Agent

## Why

Backlogium knows what you own, how long you have played it, what it would take to finish it, and
which game it thinks you should play next. It does not know the one thing that decides whether you
can act on any of that tonight: **which of those games are actually on the disk right now.**

The Steam Web API cannot answer that. Ownership, playtime, achievements, and presence are all
exposed; installed state is not, at any endpoint. It exists only on the machine itself, in
`libraryfolders.vdf` and the `appmanifest_<appid>.acf` files beside it.

That gap undercuts the app's most opinionated surfaces. A goal game the player cannot start without
a 90 GB download is not a goal for tonight. "3 of your backlog are ready to play now" is a filter
no Steam surface offers well and this app is otherwise perfectly positioned to give.

Closing it requires something running on the machine. That is a real cost — a new artifact, a new
toolchain, a pairing model — and it is the reason to do it deliberately and read-only first. A
component that *reports* is a much smaller thing to get right than one that *acts*, and the
pairing, discovery, and trust it establishes are the foundation a later command channel would need
regardless.

## What Changes

- **A new `agent/` component**: a small Go daemon for Windows that advertises itself on the local
  network, pairs with one phone, and reports the local Steam installation state. Single static
  binary, tray icon, autostart, no installer.
- **Discovery over mDNS** as `_backlogium._tcp`, with **manual host entry** for networks where
  direct connections work without multicast.
- **One-time PIN pairing** verifies the agent's certificate fingerprint against the desktop
  display before sending the PIN. The app pins the certificate and stores the shared secret in
  the existing Keystore-backed `EncryptedCredentialStore`. A tray action revokes the pairing.
- **Read-only reporting.** The agent exposes pairing, a greeting, and an installed-set report.
  The pairing request changes only the agent's own pairing state. Game launch is a later change.
- **Installed state in the app** covers tracked owned and Family Shared games, their recorded
  size on disk, and the report time. It appears on game detail and as a Library filter.
- **Settings offers pairing.** Installation state appears after a successful report. The app
  remains fully functional with no agent, no LAN, and no network.

## Capabilities

### New Capabilities
- `desktop-agent`: discovery, pairing and revocation, authenticated transport, read-only
  reporting, and how the app behaves when the agent is unreachable or unpaired.
- `local-library-state`: what installed state means, how it is reported and stored, how staleness
  is expressed rather than hidden, and how the app behaves when the local view and the Steam-owned
  view disagree.

### Modified Capabilities
- `app-settings`: a paired-desktop section — pair, view connection status, unpair.
- `app-ui`: game detail states whether a game is installed; the Library gains a ready-to-play
  filter.

## Impact

- **A third toolchain in the repo.** `agent/` is Go, built with `go build`, and is invisible to
  Gradle — `settings.gradle.kts` includes only `:app` and `:gamification`, so the isolation matches
  the precedent `functions/` already set. `CLAUDE.md`'s build table gains a third row.
- **Go rather than TypeScript**, despite `functions/` establishing a Node toolchain. The agent is a
  background daemon on a Windows desktop: Go produces one static binary with no runtime dependency,
  where a Node build needs either a preinstalled Node or a bundled executable that is an order of
  magnitude larger and reliably trips Defender heuristics. Consistency inside the repo is not worth
  paying for on the target machine — and Go keeps a future SteamOS build a recompile rather than a
  rewrite.
- **Affected code (new, agent):** `agent/cmd/backlogium-agent/`, plus `internal/steam` (parsing
  `libraryfolders.vdf` and `appmanifest_*.acf`), `internal/pair` (PIN, HMAC, self-signed cert),
  `internal/discovery` (mDNS), and `agent/README.md` mirroring `functions/README.md`'s operational
  role.
- **Affected code (new, app):** a `data/agent/` client (discovery, pairing, fetch), a Room table for
  installed state, a repository exposing it as domain models, and the settings pairing surface.
- **Affected code (modified):** game detail and Library, to show and filter on installed state.
- **A Room migration** adds the installed-state cache and report metadata. A future incompatible
  cache schema can clear those records and fetch a new report while preserving the rest of the
  database.
- **Windows-only for now.** Every host-specific assumption — registry lookup for the Steam path,
  path conventions, autostart — sits behind one interface so SteamOS remains an open decision.
- **Personal use, so no code signing and no installer.** The binary is built locally and started
  from the Startup folder. SmartScreen's unsigned-binary warning is accepted rather than paid off.
- **No cloud.** The agent speaks only to the phone over the LAN. Firestore is untouched, and the
  standing decision that client Firestore access stays denied is not disturbed.
- **The engine invariant is untouched.** Installed state is observed host data, not a derived
  value. Nothing here computes sessions, playtime, or XP.
