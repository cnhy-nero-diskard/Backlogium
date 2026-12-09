## RENAMED Requirements

- FROM: `### Requirement: Analytics and History use figure-specific provenance`
- TO: `### Requirement: Analytics, History, and game detail explain provenance per screen`

## MODIFIED Requirements

### Requirement: Analytics, History, and game detail explain provenance per screen
Analytics and game detail SHALL each offer one "About these numbers" action, and History SHALL host the same panel in its existing measurement help. The panel classifies period/per-game recorded totals as Tracked, calculated ranking/session/timing/quest/tier summaries as Inferred, and unmodified remote values as Observed. Figures SHALL carry only meaning-changing qualifiers and scope as plain text. Existing cloud contribution presentation SHALL remain available.

#### Scenario: Analytics time pattern
- **WHEN** the time-of-day figure appears
- **THEN** its inline estimated-start qualifier is visible and the panel's time-of-day section describes estimated start-based placement

#### Scenario: History mixed evidence
- **WHEN** History shows a shared or timing-assisted session
- **THEN** the panel's mechanism is conservative/evidence-aware and the session's existing contribution detail remains reachable

#### Scenario: All-time versus selected period
- **WHEN** a library-wide summary sits near period figures
- **THEN** each figure states its actual scope

#### Scenario: Game detail sources
- **WHEN** game detail shows Steam lifetime playtime, tracked playtime, a manual estimate, an HLTB estimate, and achievement rarity
- **THEN** only "your estimate", "HLTB", and "Steam snapshot"-style qualifiers appear beside those figures, and the panel names each source together with when Steam and HLTB data were last saved

#### Scenario: Dense list
- **WHEN** History or Analytics shows many session, day, or game rows
- **THEN** no row repeats a provenance marker, and a row with an estimated portion shows that portion as plain text

### Requirement: Collection pacing explanation names its complete mechanism
Collection Personal Pace presentation SHALL integrate provenance with current confidence states and explain tracked pace/frequency, remaining HLTB work, and applicable deadline/capacity in the collection's "About these numbers" panel. It SHALL preserve the existing conditional deadline action and absence of Personal Pace on basic lists.

#### Scenario: Deadline explanation opened
- **WHEN** the player requests the derivation of a reliable deadline forecast
- **THEN** all applicable inputs are named instead of only a generic session disclaimer

#### Scenario: Missing or learning state
- **WHEN** the overview cannot make a definitive forecast
- **THEN** its existing confidence state remains the leading message

### Requirement: Today's quest expands into an evidence-aware game breakdown
Home SHALL offer an initially collapsed per-game minute breakdown inside Today's quest while preserving the compact collapsed card. The expanded content SHALL lead with a human-readable total, number of games, and compact game rows, with the date secondary. Game rows SHALL use cached artwork or a stable placeholder. An accessible details action SHALL expose exact visible, stored daily, and stored Focus totals when available, plus the reconciliation, inclusion, and unavailable-allocation explanations required by daily-activity-breakdown, and the provenance explanation for those figures. It SHALL not change the quest result or imply that recorded session minutes are exact elapsed play.

#### Scenario: Breakdown expanded
- **WHEN** the player expands Today's quest on a multi-game day
- **THEN** each visible game's title and aligned duration appear, with only an estimated-portion qualifier beside a duration where one applies and no provenance marker
- **AND** the player can open the details action to relate those rows to authoritative quest credit and read how they were recorded

#### Scenario: No recorded activity
- **WHEN** today's breakdown contains neither visible sessions nor stored credit
- **THEN** Home shows a compact no-recorded-activity state rather than fabricating games

#### Scenario: Per-game allocation unavailable
- **WHEN** stored progress exists without visible dated game activity
- **THEN** the expanded card explains the unavailable allocation and retains the authoritative quest total

#### Scenario: Three games and missing artwork
- **WHEN** the expanded breakdown contains 182, 126, and 7 visible minutes for three games, including one long title and one missing cover
- **THEN** it shows 5h 15m and three games in locale-appropriate form, with stable title and duration placement
- **AND** a row with a valid target is tappable without a repeated game-name action, and the estimate control remains independently operable

#### Scenario: The totals differ
- **WHEN** the visible total and stored daily credit differ or stored Focus credit is positive
- **THEN** the default summary offers a concise indication of relevant details and the details show the exact available values and what they cover
