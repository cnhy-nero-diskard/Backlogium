## MODIFIED Requirements

### Requirement: Provenance is disclosed at the figure and reachable accessibly
Outside the player profile, each covered figure SHALL visibly declare provenance and offer a reachable mechanism explanation. A shared card label MAY cover figures only when their classification and mechanism agree. Essential source/period qualifiers SHALL remain legible in a screenshot and in accessibility semantics. The player profile SHALL show values with units and time scope, and provide its source and calculation details through a single accessible profile-level action.

#### Scenario: Different mechanisms in one screen
- **WHEN** session counts and remote percentages appear together on a figure-level disclosure surface
- **THEN** each receives the appropriate qualifier rather than one blanket screen disclaimer

#### Scenario: Screen reader
- **WHEN** a reader focuses a figure-level disclosure or its explanation action
- **THEN** the provenance, essential qualifier, and action purpose are announced

#### Scenario: Shared card
- **WHEN** several figures share the exact same mechanism on a figure-level disclosure surface
- **THEN** one associated card disclosure can explain them without repeated markers

#### Scenario: Player profile
- **WHEN** a player opens “About stats” from a synced profile
- **THEN** one panel explains the sources and calculations in groups that correspond to the profile’s stats
