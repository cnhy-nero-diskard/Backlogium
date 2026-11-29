## RENAMED Requirements

- FROM: `### Requirement: The agent never acts on its host`
- TO: `### Requirement: Launch is the agent's only operation that acts on its host`

## MODIFIED Requirements

### Requirement: Launch is the agent's only operation that acts on its host
The agent SHALL expose pairing, read-only identity and installation reports, and one LAN operation
that requests a launch of a fully installed Steam application through Steam. Pairing SHALL change
only the agent's own pairing state. The agent SHALL expose no operation to install, update, remove,
or stop applications or change system settings.

#### Scenario: Reporting is read-only
- **WHEN** the agent serves its identity or installed-state report
- **THEN** the request leaves Steam, its library, and host settings unchanged

#### Scenario: An unrecognised request is refused
- **WHEN** the agent receives a request naming an operation it does not expose
- **THEN** it refuses the request and changes nothing on the host

#### Scenario: Launch goes through Steam
- **WHEN** the agent handles a permitted launch
- **THEN** it invokes Steam to start the fully installed application

#### Scenario: No operations to manage applications or the host
- **WHEN** the agent's supported operations are enumerated
- **THEN** none installs, updates, removes, or stops applications or changes host settings

## ADDED Requirements

### Requirement: The paired app can detect launch support
A launch-capable agent SHALL advertise support in its authenticated identity response while
remaining compatible with version 1 pairing and reporting clients. The app SHALL treat a missing
or false launch capability as unsupported.

#### Scenario: A version 1 agent predates launch
- **WHEN** a paired agent responds without a launch capability
- **THEN** the app continues to use its read-only reports and offers no launch action

#### Scenario: An older app is paired to a launch-capable agent
- **WHEN** a version 1 client that understands only reporting communicates with the upgraded agent
- **THEN** pairing, identity, and installation reporting continue to work

#### Scenario: Launch requires the paired trust model
- **WHEN** a launch-capable agent receives an unsigned, invalidly signed, stale, or replayed launch request
- **THEN** it refuses the request before invoking Steam under the same authentication rules as reporting

#### Scenario: Launch nonce cannot be persisted
- **WHEN** the agent cannot durably record the authenticated launch request's nonce
- **THEN** it returns a typed refusal and does not invoke Steam
