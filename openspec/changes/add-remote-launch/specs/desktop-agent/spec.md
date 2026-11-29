## MODIFIED Requirements

### Requirement: The agent never acts on its host
The agent SHALL expose pairing, identity reporting, installed-state reporting, and one operation
that starts an installed Steam application through Steam itself. Pairing SHALL change only the
agent's own pairing state. Reporting SHALL be read-only. No request SHALL install, remove,
update, or stop an application, change system settings, or start any other application.

#### Scenario: Only launch acts outside the agent
- **WHEN** the agent's exposed operations are enumerated
- **THEN** launch is the only operation that can change state outside the agent, and it starts an
  installed Steam application

#### Scenario: The acting operation goes through Steam
- **WHEN** the agent starts an application
- **THEN** it does so by invoking Steam, never by executing a program directly

#### Scenario: An unrecognised request is refused
- **WHEN** the agent receives a request naming an operation it does not expose
- **THEN** it refuses the request and changes nothing on the host

#### Scenario: No operation stops or removes anything
- **WHEN** a request is made to stop a running game, uninstall an application, or alter host
  settings
- **THEN** no such operation exists to accept it

#### Scenario: Reporting is read-only
- **WHEN** the agent serves its identity or installed-state report
- **THEN** the request leaves Steam, its library, and host settings unchanged
