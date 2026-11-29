## ADDED Requirements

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
