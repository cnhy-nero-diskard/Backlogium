# Spec Delta

## MODIFIED Requirements

### Requirement: Session synthesis by playtime diffing
The system SHALL derive owned-game credited play by comparing each game's cumulative Steam minutes with its previously committed quantity baseline. This SHALL remain the only quantity detector for games with Steam-reported playtime; games without those totals SHALL retain their presence-derived mechanism.

The positive diff SHALL authorize exactly that many minutes, represented as timestamped sessions when usable timing exists or the playtime-recovery reporting-step rule applies, and as unknown-time allocations otherwise. Validated timing evidence SHALL place a bounded share through the playtime-recovery rules without changing quantity; unmatched minutes SHALL follow the reporting-step rule where it applies and otherwise use local fallback. Ordinary short-gap monitoring with a usable estimate SHALL retain its open/extend/close session behavior. A stale open row alone SHALL NOT establish usable timing across a missed interval.

#### Scenario: Playtime increases
- **WHEN** a game's cumulative total exceeds its committed quantity baseline
- **THEN** the increase is credited exactly once through sessions, unknown-time allocations, or their combination
- **AND** ordinary usable short-gap timing still opens or extends the game's session

#### Scenario: Playtime unchanged
- **WHEN** a game with an open session shows no increase on the next poll
- **THEN** the session is closed with its end time set to the last-increase timestamp

#### Scenario: Playtime decreases
- **WHEN** a game's `playtime_forever` is less than its stored value (e.g. family sharing or refund)
- **THEN** no session is emitted and the decrease does not produce negative playtime

#### Scenario: An increase placed against observed presence
- **WHEN** a playtime increase has validated timing evidence for part or all of its observation window
- **THEN** evidence-informed placement receives only its authorized bounded share and unmatched minutes follow the playtime-recovery rules
- **AND** their combined credited minutes equal the observed increase

#### Scenario: No presence record available
- **WHEN** an increase has no usable timing evidence and neither the ordinary short-gap estimate nor the reporting-step rule applies
- **THEN** the playtime-recovery fallback credits unknown-time activity without fabricated session boundaries
- **AND** cloud configuration is not required

#### Scenario: The record cannot change the total
- **WHEN** usable intervals span more or less time than the diffed increase
- **THEN** timestamped and unknown-time credited minutes together equal the diffed increase exactly

#### Scenario: Partial presence cannot absorb a whole increase
- **WHEN** a 105-minute increase has only 35 whole confirmed minutes of non-overlapping usable timing and no previously funded share
- **THEN** timed placement receives 35 minutes and unknown-time recovery receives 70
- **AND** no synthetic session is created to hold the residual
