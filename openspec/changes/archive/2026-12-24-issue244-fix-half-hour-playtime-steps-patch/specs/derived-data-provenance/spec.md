# Spec Delta

## ADDED Requirements

### Requirement: Estimated amounts cover only play without session times
An amount labelled as estimated SHALL count only credited play whose session times are unknown. Play in a recorded session SHALL NOT count as estimated because its start or end is approximate. Such a session SHALL keep its approximate-start qualifier, and its explanation SHALL NOT claim validated timing.

#### Scenario: Mixed period
- **WHEN** a period holds 60 minutes in sessions with approximate times and 20 unknown-time minutes
- **THEN** its estimated amount is 20 minutes wherever History or Analytics shows one

#### Scenario: Only approximate sessions
- **WHEN** a period holds only sessions with approximate times
- **THEN** no estimated amount is shown for it
- **AND** its session starts keep the approximate-start qualifier

#### Scenario: Session holding evidence-placed and approximate minutes
- **WHEN** a 30-minute session holds 15 evidence-placed and 15 approximate minutes
- **THEN** none of its minutes count as estimated
- **AND** the explanation credits timing evidence with 15 minutes only
