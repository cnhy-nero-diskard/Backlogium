# Spec Delta

## MODIFIED Requirements

### Requirement: Single-day fallback credits the newly observed date
When unmatched positive minutes have no usable timing evidence, are not placed by the reporting-step rule, and the previous usable observation and recovery reading fall on the same or consecutive dates in the window's allocation zone, the system SHALL credit the unmatched minutes to the recovery date as unknown-time activity. It SHALL NOT extend a stale open synthetic session merely because one remains stored. Ordinary same-date short-gap monitoring SHALL retain its existing session behavior when the observation gap is at most 30 minutes, its delta is no greater than the ceiling of elapsed minutes plus one rounding minute, and no clock anomaly or known publication-delay conflict invalidates that estimate. Across midnight, session continuity SHALL require validated timing evidence; a stored open row alone is not continuity evidence.

#### Scenario: Consecutive-day recovery
- **WHEN** Tuesday's usable reading is 500, Wednesday's is 570, and no usable session timing exists
- **THEN** Wednesday receives 70 unknown-time minutes and Tuesday receives none of that increase

#### Scenario: Same-day recovery
- **WHEN** two trustworthy readings on one date, more than 30 minutes apart, increase by 20 without usable timing evidence
- **THEN** that date receives 20 unknown-time minutes

### Requirement: Timing evidence places a bounded share without authoring quantity
The system SHALL prefer validated local or cloud timing evidence over fallback placement, while Steam remains the sole quantity authority for owned games. Contributions already funded by the same Steam increase SHALL retain their quantity and placement and SHALL be counted once. Newly usable intervals without an existing funded contribution SHALL place at most the remaining Steam-authorized minutes and at most the whole confirmed minutes of their non-overlapping usable span. Placement among those intervals SHALL use proportional weights with deterministic largest-remainder rounding. The rest SHALL follow the reporting-step rule where it applies and otherwise use unknown-time fallback. Duplicate, overlapping, rejected, wrong-account or stale-generation evidence SHALL NOT multiply the usable span or authorize additional minutes. Mere presence of an interval on a date SHALL NOT prove full coverage of that date.

#### Scenario: Bounded partial evidence
- **WHEN** a 105-minute Steam increase has 35 usable confirmed minutes in one interval and no other timing evidence
- **THEN** 35 minutes are placed against that interval and 70 remain for fallback
- **AND** the combined credited quantity is exactly 105

#### Scenario: Earlier credit already advanced the baseline
- **WHEN** 35 minutes were already committed from 500 to 535 and the next reading is 605
- **THEN** only 70 new minutes are credited and the previously committed 35 are not subtracted again

#### Scenario: Duplicate intervals
- **WHEN** local and cloud observations describe overlapping play for the same game
- **THEN** the overlap contributes usable span once and does not create a second quantity credit

## ADDED Requirements

### Requirement: A Steam reporting step is placed as a session
Steam can report about 30 minutes of play at once, so an increase can exceed the time since the previous check. When two usable observations fall on one date in the allocation zone, at most 30 minutes apart and without a clock anomaly, and the increase is at most the elapsed minutes, rounded up, plus 31, the system SHALL place minutes left over by the ordinary short-gap estimate and timing evidence in a timestamped session. This is the reporting-step rule.

#### Scenario: Half an hour reported between two checks
- **WHEN** checks at 10:00 and 10:15 see a game's total rise by 30 at 10:15, with no timing evidence and no earlier recorded play that day
- **THEN** one session from 09:45 to 10:15 holds all 30 minutes
- **AND** no unknown-time activity is recorded for the increase

#### Scenario: Increase larger than one step
- **WHEN** a game's total rises by 47 between checks 15 minutes apart
- **THEN** the reporting-step rule does not apply and minutes without timing evidence use unknown-time fallback

#### Scenario: Checks further apart
- **WHEN** the two checks are more than 30 minutes apart
- **THEN** the reporting-step rule does not apply and existing recovery rules place the increase

#### Scenario: Checks on different dates or with a clock anomaly
- **WHEN** the two checks fall on different dates in the allocation zone, or the clock moved backwards between them
- **THEN** the reporting-step rule does not apply

#### Scenario: Cloud is not available
- **WHEN** cloud integration is disabled or its evidence was rejected
- **THEN** a qualifying increase is still placed by the rule without a network request

### Requirement: A reporting-step session ends at the best-known end of play
The session SHALL end where evidence-placed play from the same increase begins, and SHALL form one session with it. Without such evidence it SHALL end at a targeted fetch's known end of play when that is no more than 30 minutes before the previous observation, and otherwise at the current observation.

#### Scenario: Evidence covers the time since the previous check
- **WHEN** checks at 10:00 and 10:15 see a 30-minute increase and timing evidence places 15 minutes from 10:00 to 10:15
- **THEN** one session from 09:45 to 10:15 holds 30 minutes
- **AND** 15 of them remain evidence-placed and 15 are approximate

#### Scenario: Increase found after a game closes
- **WHEN** a game closed at 10:10, a targeted check at 10:11 saw no increase, and the next at 10:14 sees 30 minutes without timing evidence
- **THEN** the session runs from 09:40 to 10:10, not to the time of the later check

### Requirement: A reporting-step session starts within bounded time
The session SHALL start only early enough to hold its minutes. It SHALL NOT start before local midnight, before the end of that game's earlier recorded play, or more than 31 minutes before the earlier of the previous observation and its own end. Minutes that do not fit SHALL stay unknown-time on the same date. Minutes that directly follow the game's open session SHALL extend it.

#### Scenario: Earlier play leaves less room
- **WHEN** checks at 10:00 and 10:15 see a 30-minute increase, timing evidence places 15 minutes from 10:00 to 10:15, and the game's earlier recorded play ended at 09:55
- **THEN** 5 of the remaining minutes are placed from 09:55 to 10:00 and 10 stay unknown-time on that date
- **AND** no session overlaps the earlier one

#### Scenario: The game's session is still open
- **WHEN** the game's open session has play recorded up to the check at 10:00 and its total rises by 30 at 10:15 without timing evidence
- **THEN** the open session is extended to 10:15 with 15 minutes and the other 15 stay unknown-time

#### Scenario: The step would start on the previous day
- **WHEN** checks at 00:05 and 00:20 see a 30-minute increase without timing evidence
- **THEN** a session from 00:00 to 00:20 holds 20 minutes and 10 stay unknown-time on that date

### Requirement: Reporting-step placement conserves credit and yields to evidence
Reporting-step placement SHALL preserve the increase's credited minutes and date. It SHALL be treated as approximate and SHALL NOT be described as validated timing. Validated timing evidence that arrives later SHALL replace it under the existing reconciliation rules, and any minutes that evidence does not place SHALL follow the reporting-step rule again in the same change.

#### Scenario: Later evidence dates part of the play
- **WHEN** a 30-minute reporting-step session from 09:45 to 10:15 later gains validated evidence for 10:00 to 10:15
- **THEN** one session still holds 30 minutes, with 15 evidence-placed and 15 approximate
- **AND** none of the increase becomes unknown-time activity

#### Scenario: The same evidence arrives again
- **WHEN** that evidence is reconciled a second time, or a later read adds no usable evidence
- **THEN** no session, placement revision or credited minute changes

### Requirement: Earlier estimates follow the reporting-step rule
The next sync SHALL apply the reporting-step rule to unprotected single-day unknown-time minutes that were recorded before the rule existed or restored from a backup. It SHALL need no additional network request. Placed minutes SHALL become their own session, leaving existing sessions unchanged. Credited minutes, dates, quests, streaks, XP and level SHALL NOT change, and no progress event SHALL be emitted.

#### Scenario: An earlier estimate fits
- **WHEN** a stored increase of 30 minutes between checks 15 minutes apart has 15 evidence-placed and 15 unknown-time minutes, and nothing else was recorded for that game in the half hour before
- **THEN** a 15-minute session is added directly before the evidence-placed one and the estimate is gone
- **AND** the date's minutes, quest result and XP are the same as before

#### Scenario: An earlier estimate fits only in part
- **WHEN** recorded play leaves room for 5 of an estimate's 15 minutes
- **THEN** 5 minutes become a session and 10 remain an estimate on the same date

#### Scenario: An estimate does not qualify
- **WHEN** an estimate is manually protected, spans several days, or came from checks more than 30 minutes apart
- **THEN** it is left unchanged

#### Scenario: Interrupted or repeated run
- **WHEN** the app stops partway through, or a later sync runs the rule again
- **THEN** each increase is either fully converted or untouched, and no session or minute is duplicated

#### Scenario: An older backup is restored
- **WHEN** a backup made before the conversion is imported, over converted data or onto a new installation
- **THEN** the credited total stays the same, no converted session is duplicated, and restored estimates that qualify are placed on the next sync
