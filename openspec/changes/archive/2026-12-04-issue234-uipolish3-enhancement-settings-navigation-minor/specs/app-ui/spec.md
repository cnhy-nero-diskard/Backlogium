# Spec Delta

## MODIFIED Requirements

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
