# desktop-agent Specification

## Purpose

Defines how an Android phone finds a Windows desktop agent, establishes trust with it, and reads
its Steam installation state over the local network.

## Requirements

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

### Requirement: The agent is discoverable and reachable without discovery
The agent SHALL advertise itself on the local network for automatic discovery, and the app SHALL
additionally accept a manually entered host address as an equally supported path to the same
agent.

#### Scenario: Discovered automatically
- **WHEN** the app searches for an agent on a network where multicast is permitted
- **THEN** the agent is offered to the player without them typing an address

#### Scenario: Multicast unavailable
- **WHEN** the network blocks multicast but allows direct connections between the phone and desktop
- **THEN** the player can still reach the agent by entering its address, and the resulting pairing
  is indistinguishable from a discovered one

#### Scenario: Direct connection unavailable
- **WHEN** the network also blocks direct connections between the phone and desktop
- **THEN** the manually entered address is shown as unreachable

#### Scenario: Manual entry is not hidden
- **WHEN** the player opens the pairing surface
- **THEN** entering an address is presented as an available choice, not as recovery from a failure

### Requirement: Pairing establishes trust once
Pairing SHALL require the player to verify the agent's certificate fingerprint against the value
displayed on the desktop before the app sends the desktop's single-use pairing code. The app
and agent SHALL retain their shared secret across restarts. The app SHALL pin the verified
certificate for future connections.

#### Scenario: Successful pairing
- **WHEN** the player confirms the desktop fingerprint and submits a valid code
- **THEN** the two are paired, and the app retains the secret and the verified certificate

#### Scenario: First connection presents a different certificate
- **WHEN** a discovered or manually entered endpoint presents a fingerprint that differs from
  the one displayed on the desktop
- **THEN** the phone sends no pairing code and stores no pairing credentials

#### Scenario: Pairing survives restarts
- **WHEN** the phone and the host machine have both been restarted since pairing
- **THEN** the app communicates with the agent without pairing again

#### Scenario: The pairing window is bounded
- **WHEN** the player submits a code after its window expires or after the code was used
- **THEN** the agent refuses the code

#### Scenario: Guessing is not practical
- **WHEN** repeated incorrect codes are submitted
- **THEN** further attempts are rate-limited

### Requirement: A pairing can be removed on either device
The app SHALL allow local unpairing without reaching the desktop. The desktop SHALL provide a
local tray action that invalidates its active pairing. The agent SHALL authorize at most one phone
at a time and SHALL invalidate the old secret when a replacement pairing succeeds.

#### Scenario: App unpairs while the desktop is unreachable
- **WHEN** the player unpairs from the phone while the desktop is unreachable
- **THEN** the phone deletes its pairing credentials and stops authenticating to the desktop

#### Scenario: Desktop revokes access
- **WHEN** the player revokes a pairing from the desktop tray or successfully pairs a replacement
  phone
- **THEN** requests using the old secret are refused, including after an agent restart

### Requirement: Communication is confidential and cannot be forged or replayed
App requests and responses SHALL use encrypted transport. After pairing, the app SHALL verify
the pinned certificate and the agent SHALL require proof of the paired secret tied to the request
method, target, body, timestamp, and nonce. Requests outside the accepted time window or reusing a
nonce within that window SHALL be refused, including across agent restarts.

#### Scenario: An unpinned identity is refused
- **WHEN** a different host answers at the paired address and presents a different identity
- **THEN** the app refuses to communicate with it and reports that the agent could not be verified

#### Scenario: An unsigned request is refused
- **WHEN** the agent receives a request not carrying valid proof of the paired secret
- **THEN** the request is refused

#### Scenario: A captured request cannot be reused
- **WHEN** a previously accepted request is sent again within the time window, including after a
  restart
- **THEN** the agent refuses the duplicate

#### Scenario: A signature is used for a different request
- **WHEN** a signed request's method, target, or body is changed
- **THEN** the agent refuses it

#### Scenario: A stale request is refused
- **WHEN** a request arrives bearing a timestamp outside the accepted window
- **THEN** the agent refuses it

### Requirement: The app remains usable without a reachable agent
The app SHALL keep pairing controls available in Settings and keep non-agent features usable
without a reachable desktop. It SHALL retain dated installation state while a paired desktop is
unreachable and SHALL omit installation surfaces while unpaired.

#### Scenario: No agent paired
- **WHEN** the app has no pairing
- **THEN** the pairing controls remain available in Settings and installation state is absent

#### Scenario: Host asleep or powered off
- **WHEN** a paired agent cannot be reached
- **THEN** the app reports the desktop as unreachable, retains previously reported state as dated
  information, and remains fully usable

#### Scenario: Phone away from the network
- **WHEN** the phone is not on the same network as the paired agent
- **THEN** the app behaves as it does for an unreachable agent, without repeated failure alerts

#### Scenario: No network at all
- **WHEN** the phone has no network connectivity
- **THEN** every non-agent feature behaves exactly as it does today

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
