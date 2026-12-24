# Derived Data Provenance Specification

## Purpose
Explain the origin and limits of displayed figures without changing their underlying computations or stored evidence.

## Requirements

### Requirement: A figure declares its provenance with a shared vocabulary
The app SHALL use Observed, Tracked, and Inferred consistently in provenance explanations. Observed SHALL mean an unmodified source report; Tracked SHALL mean recorded activity assigned to app periods; Inferred SHALL mean an app calculation or estimate. Tracked SHALL NOT imply Steam-only or exact measured playtime. The classification word SHALL NOT be printed beside individual figures.

#### Scenario: Remote lifetime counter
- **WHEN** a figure presents an unmodified Steam lifetime report
- **THEN** it is Observed and names Steam/freshness rather than implying a dated play distribution

#### Scenario: Mixed tracked period
- **WHEN** a period total includes counter-derived and shared-game presence activity
- **THEN** it is Tracked with a mechanism explaining the actual known mix

#### Scenario: Rule-derived counts
- **WHEN** the app counts quest-met days or achievements in computed rarity tiers
- **THEN** the counts are Inferred while the raw percentages remain source reports

#### Scenario: Figure seen on screen
- **WHEN** any covered figure is displayed
- **THEN** no Observed, Tracked, or Inferred word and no explanation icon appears beside it

### Requirement: Explanations are grounded in stored evidence
Provenance explanations SHALL use available evidence for the displayed data. Unknown/legacy mechanisms SHALL be described conservatively. Current game ownership or enabled cloud configuration SHALL NOT prove a historical session's source. Manual estimates SHALL be identified as user estimates.

#### Scenario: Borrowed becomes owned
- **WHEN** a game's current source is owned but old session source evidence is incomplete
- **THEN** the old amount is not relabelled as an exact Steam observation

#### Scenario: Proven cloud contribution
- **WHEN** a session has stored evidence of timing assistance or shared recovery
- **THEN** the explanation describes that contribution and retains its existing badge/reveal

#### Scenario: Unknown history
- **WHEN** a legacy session has no complete mechanism evidence
- **THEN** copy describes recorded activity and approximate boundaries without inventing cloud or Steam-only provenance

### Requirement: Provenance is disclosed per screen and reachable accessibly
Each screen with covered figures SHALL offer one accessible "About these numbers" action that opens one scrollable panel; a screen whose existing help action already explains its figures SHALL host the panel there instead of adding a second action. The panel SHALL group explanations by the screen's sections and give each distinct mechanism shown on the screen. Individual figures SHALL have no source badges or explanation actions. Qualifiers that change a figure's meaning SHALL remain as plain text beside it, legible in a screenshot and in its accessibility semantics. The player profile's "About stats" is this panel.

#### Scenario: Different mechanisms in one screen
- **WHEN** session counts and remote percentages appear on the same screen
- **THEN** the panel explains each mechanism under its own section rather than as one blanket disclaimer

#### Scenario: Meaning-changing qualifier
- **WHEN** a figure is an estimated start, a pending-date amount, a user estimate, a Steam snapshot, an HLTB estimate, includes an estimated portion, or has a non-obvious scope
- **THEN** that qualifier appears as plain text beside the figure, with no icon or tap target, and is announced with the figure

#### Scenario: Screen reader
- **WHEN** a reader focuses a covered figure
- **THEN** its value and any qualifier are announced together, and "About these numbers" is reachable as a separate named action

#### Scenario: Player wants to know where numbers come from
- **WHEN** the player activates "About these numbers"
- **THEN** one panel opens whose sections correspond to the screen's sections, and closing it returns to the same scroll position

#### Scenario: Shared card
- **WHEN** several figures on a screen share the exact same mechanism
- **THEN** the panel explains them once, under the section that contains them

#### Scenario: Screen already has an explanation action
- **WHEN** a screen already offers a help or details action that explains its figures
- **THEN** the provenance sections appear inside that action's panel and no second explanation action is added

#### Scenario: Screen-wide facts
- **WHEN** a fact applies to the whole screen, such as when Steam last synced the game or when its HLTB estimate was saved
- **THEN** it appears in the panel rather than beside each figure

#### Scenario: Player profile
- **WHEN** a player opens “About stats” from a synced profile
- **THEN** one panel explains the sources and calculations in groups that correspond to the profile’s stats

### Requirement: Timing disclosure describes current attribution limits
Time-of-day/session-shaped figures SHALL identify estimated boundaries and local-start attribution with an inline qualifier, and the screen's panel SHALL give a figure-specific caveat for delayed discovery. Explanations SHALL allow proven post-play/cloud assistance without asserting fixed timing tolerances or universal exactness.

#### Scenario: Play found after a long gap
- **WHEN** a Steam delta is attributed to an estimated earlier start
- **THEN** the time-of-day explanation states that timing may reflect the earlier check

#### Scenario: Improved boundary evidence
- **WHEN** cloud or post-play observations inform a session's boundary
- **THEN** the explanation acknowledges the evidence while retaining appropriate approximation

#### Scenario: Estimated start beside the figure
- **WHEN** a session start or time-of-day figure is shown
- **THEN** it carries a plain-text estimated-start qualifier without opening the panel

### Requirement: Confidence and provenance are complementary
Provenance SHALL preserve existing learning, reliable, and missing-estimate states. Personal Pace explanations SHALL name tracked activity/frequency, applicable HLTB remaining-work estimates, and deadline/capacity inputs where used. Confidence SHALL lead a combined legible message rather than being replaced by a generic derivation warning.

#### Scenario: Learning forecast
- **WHEN** recent tracking is insufficient for a reliable forecast
- **THEN** learning remains explicit and no definitive fit claim appears

#### Scenario: Reliable deadline forecast
- **WHEN** a complete forecast is shown
- **THEN** its derivation names remaining HLTB work, recent tracked pace, and time until deadline

#### Scenario: Missing estimate
- **WHEN** one or more applicable HLTB values are absent
- **THEN** missing inputs remain visible instead of being hidden by a provenance label

### Requirement: Disclosure preserves calculations and data lifecycle
The provenance change SHALL NOT alter persisted activity, quest outcomes, XP, period attribution, refresh traffic, cloud authorization, or source freshness. It SHALL describe current outputs using existing evidence.

#### Scenario: Marker selected
- **WHEN** a player opens a figure explanation
- **THEN** no refresh, recompute, or data write is triggered

#### Scenario: Cross-midnight session
- **WHEN** a session spans midnight
- **THEN** existing local-start attribution and displayed totals remain unchanged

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
