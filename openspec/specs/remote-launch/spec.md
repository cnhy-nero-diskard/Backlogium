# remote-launch Specification

## Purpose

Defines how a paired phone requests a Steam launch on a Windows desktop and how the app communicates
the request outcome and subsequent Steam account presence.

## Requirements

### Requirement: Only installed Steam applications may be launched
The agent SHALL authorize launch only for a positive Steam AppID that its current, complete
installation scan reports as fully installed in a configured library. The agent SHALL invoke Steam
with that AppID alone and SHALL refuse invalid requests before invoking Steam.

#### Scenario: A fully installed game
- **WHEN** an authenticated launch request names an AppID the agent's current scan reports as fully installed
- **THEN** the agent asks Steam to start that app

#### Scenario: Manifest exists without a complete installation
- **WHEN** Steam records an app as uninstalled or not fully installed
- **THEN** the agent refuses the launch even if the app has a manifest

#### Scenario: An identifier with no installation record
- **WHEN** the request names an uninstalled app or a non-Steam shortcut with no installation record
- **THEN** the agent refuses the request without invoking Steam

#### Scenario: Installation records unreadable
- **WHEN** a configured library or its records cannot be read or parsed
- **THEN** the agent refuses the request as installation state unavailable

#### Scenario: The game was removed after the phone checked
- **WHEN** a game still appears installed on the phone but is absent from the agent's current scan
- **THEN** the agent refuses the request

#### Scenario: Invalid request
- **WHEN** the request omits the AppID, supplies a value outside the positive 32-bit unsigned integer
  range, or supplies additional fields or launch arguments
- **THEN** the agent refuses the request without invoking Steam

### Requirement: The phone distinguishes request outcomes
The agent SHALL acknowledge a request once it successfully invokes Steam. The phone SHALL
distinguish acknowledgement, a definitive refusal, and an unknown outcome. Acknowledgement SHALL
mean only that the agent invoked Steam.

#### Scenario: Steam invocation succeeds
- **WHEN** the agent passes the installation check and starts the Steam invocation
- **THEN** it promptly acknowledges the request without waiting for the game to run

#### Scenario: Launch is refused
- **WHEN** the agent can definitively refuse the request, including when it cannot start the Steam invocation
- **THEN** it returns a refusal and the app reports it without waiting for presence

#### Scenario: Launch nonce cannot be persisted
- **WHEN** the agent cannot durably record the authenticated launch request's nonce
- **THEN** it returns a typed refusal before invoking Steam, and the app does not report an unknown outcome

#### Scenario: The response is lost
- **WHEN** the phone cannot determine the result of a request that might have reached the agent
- **THEN** it reports that the request outcome is unknown and sends no automatic retry

### Requirement: Steam account presence is a separate observation
After acknowledgement, the app SHALL use a bounded set of fresh live-status checks for the
configured Steam account while the app is foregrounded. A fresh match SHALL be presented only as
the account's observed running game. The app SHALL avoid attributing any presence result to a
particular desktop or to the launch request.

#### Scenario: The foreground app was idle before the tap
- **WHEN** the player launches while the app is already open and Live Monitor is off
- **THEN** the acknowledgement starts a bounded foreground presence check without requiring a sync or relaunch of the app

#### Scenario: Fresh account match
- **WHEN** a successful check initiated after acknowledgement observes the requested app on the same Steam account
- **THEN** the app can say Steam reports the game running on the account

#### Scenario: A matching game was already visible
- **WHEN** retained state matches the game or the account was already playing it before the tap
- **THEN** retained state does not resolve the check, and any fresh match still only describes current account presence

#### Scenario: No match before the deadline
- **WHEN** at least one successful account observation is made and none shows the requested game within the window
- **THEN** the app reports that Steam did not show the game running during the check

#### Scenario: The LAN works without internet
- **WHEN** the agent acknowledges a request but the phone has no internet connection
- **THEN** the app states that it cannot check Steam because internet is unavailable and preserves the acknowledgement

#### Scenario: Steam presence is unavailable
- **WHEN** the app cannot get a usable observation for the configured account, for example because
  credentials are missing or the Steam service is unavailable throughout the window
- **THEN** the app reports that Steam presence could not be checked and preserves the acknowledgement

#### Scenario: Late presence
- **WHEN** ordinary live status observes the game after the request's check window ends
- **THEN** ordinary live status reflects the observation and the request's recorded outcome remains unchanged

### Requirement: Attempts are initiated explicitly and never queued
The app SHALL reserve one active attempt per game and paired desktop from submission through the
end of the presence check. The app SHALL keep that reservation across in-app navigation and SHALL
send a launch command only in response to an explicit player action.

#### Scenario: Repeated request while sending or checking
- **WHEN** the player taps twice or leaves and reopens game detail while a request is active
- **THEN** no second request is sent for that game and desktop until the attempt resolves

#### Scenario: No automatic retry
- **WHEN** an attempt is refused, its result is unknown, or no presence match is observed
- **THEN** another launch requires a fresh player action and current eligibility

#### Scenario: Unreachable host does not queue
- **WHEN** the host is unreachable
- **THEN** no launch is saved for later delivery and none occurs when the host next becomes reachable

### Requirement: The host records launch decisions
The agent SHALL record each launch decision for an authenticated, well-formed request in its host
log, with the AppID and outcome.

#### Scenario: Acknowledgement or refusal is recorded
- **WHEN** the agent acknowledges a launch or refuses it at the installation or invocation check
- **THEN** the host log records the AppID and decision
