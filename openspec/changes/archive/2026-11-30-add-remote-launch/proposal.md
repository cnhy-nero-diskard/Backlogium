# Remote Launch

## Why

Backlogium helps the player decide what to play and can already show which games are installed on
their paired Windows desktop. A player on the same LAN can start an installed Steam game from game
detail so it begins loading before they sit down.

## What Changes

- Add one authenticated launch operation to the Windows agent. The agent checks Steam's installation
  records at request time and invokes Steam for a fully installed AppID.
- Offer **Play on Desktop** when a recent authenticated check finds a reachable, launch-capable agent
  with the game installed. Older agents retain pairing and installation reporting and show that
  launch requires an agent update.
- Acknowledge when the agent has invoked Steam. A bounded check can separately show that Steam now
  reports the game running for the player's account. That observation cannot identify the desktop
  or attribute the start to the request.
- Distinguish a refusal, an unknown request outcome, and an accepted request whose running state
  could not be observed. Launching works across the LAN while the desktop is awake, including
  when the phone has no internet. There is no automatic retry or queue for a sleeping desktop.

## Capabilities

### New Capabilities

- `remote-launch` defines launch eligibility, request outcomes, and the separate observation of
  account-level Steam presence.

### Modified Capabilities

- `desktop-agent` adds a single launch operation and advertises its availability to paired clients.
- `app-ui` adds the Play on Desktop action and its availability and outcome states to game detail.

## Impact

- Builds on the archived `add-desktop-agent` change for pairing, certificate pinning, request
  signing, replay rejection, and installation reporting.
- The agent reuses the Steam installation scanner and adds Windows-only invocation through the
  existing host interface. Android reuses the paired agent repository and the live-status fetch
  path.
- Attempts and launch support are held in memory. The change adds no permission, storage migration,
  or cloud dependency. Session detection, playtime, and XP still use the existing on-device engine.
