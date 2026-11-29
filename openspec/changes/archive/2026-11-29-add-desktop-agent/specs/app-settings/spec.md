## ADDED Requirements

### Requirement: Paired desktop section
Settings SHALL provide a section for pairing a desktop agent, showing the current pairing state,
offering both discovery and manual address entry, and allowing the pairing to be removed.

#### Scenario: Nothing paired
- **WHEN** no agent is paired and the player opens the section
- **THEN** it offers to search the local network and to enter an address directly

#### Scenario: Pairing in progress
- **WHEN** the player selects an agent
- **THEN** the section asks the player to verify the certificate fingerprint against the
  desktop display before submitting the pairing code

#### Scenario: Paired and reachable
- **WHEN** an agent is paired and reachable
- **THEN** the section names the paired machine and shows when its state was last reported,
  or indicates that a report has yet to arrive

#### Scenario: Paired and unreachable
- **WHEN** a paired agent cannot be reached
- **THEN** the section says so plainly, distinguishing it from not being paired at all

#### Scenario: Unpairing
- **WHEN** the player removes the pairing, including while the desktop is unreachable
- **THEN** the app deletes its pairing credentials, clears its cached report and active
  installation filter, and returns Settings to its unpaired state without waiting for the desktop

#### Scenario: A previous pairing's request completes after unpairing
- **WHEN** an in-flight request from a removed pairing completes
- **THEN** it cannot restore the removed pairing's installed state or replace a new pairing's report

#### Scenario: Section reflects a failed pairing attempt
- **WHEN** an entered code is rejected
- **THEN** the section reports the failure and allows another attempt without restarting discovery
