# Spec Delta

## ADDED Requirements

### Requirement: Analytics gives secondary insights clear scope
Analytics SHALL label windowed achievements and records with their selected-period scope and organize lifetime figures under a distinct heading. Secondary details SHALL be available through named accessible actions.

#### Scenario: Period and lifetime figures differ
- **WHEN** windowed achievement or record facts appear alongside lifetime streak or rarity figures
- **THEN** each identifies its actual scope, and the player can reach its supporting evidence without relying on color

#### Scenario: Estimates without usable timing evidence
- **WHEN** dated playtime exists but session timing or eligible finalized sessions are unavailable
- **THEN** the trend and rank retain supported playtime and the affected session or clock breakdown clearly indicates unavailable evidence

## MODIFIED Requirements

### Requirement: Analytics screen
The system SHALL provide an Analytics screen, reachable as a top-level destination, that
summarizes the player's tracked play over a user-selected window using a playtime trend, a streak
summary, session and timing insights, an achievement-rarity breakdown, and a ranked games list.

The window SHALL be selected at the screen level and SHALL consist of a length and an anchor
period. The offered lengths SHALL include at least two weeks, 30 days, one month, 90 days, and one
year, and SHALL always include two weeks so that a figure comparable to Steam's own two-week
playtime is always available. Calendar lengths — one month and one year — SHALL denote calendar
periods, and rolling lengths — two weeks, 30 days, and 90 days — SHALL denote durations counted back
from the anchor's end. The length selection SHALL make clear which lengths are calendar periods and
which are rolling durations, since 30 days and one month otherwise appear interchangeable while
stepping differently.

The anchor SHALL be movable to earlier periods so previous months and years are reachable, and
SHALL default to the period ending today. Moving the anchor SHALL step by one calendar period for a
calendar length and by the selected length for a rolling length. The anchor SHALL NOT be movable
earlier than the period containing the earliest eligible canonical dated activity, including
credited dated allocations that precede the first timestamped session, so periods that no data could
ever populate are unreachable.

The window SHALL apply to every selected-period figure. The playtime trend, most-played-games
list, and count of quest-met days SHALL derive from eligible canonical dated activity, including
credited dated allocations. The session-insights summary and time-of-day pattern SHALL derive only
from recorded sessions in the window; when eligible dated activity exists but no sessions do, those
session-only insights SHALL be marked unavailable rather than presented as zero-valued activity.
The current streak, the longest streak, and the achievement-rarity breakdown SHALL NOT follow the
window — they are player-level and all-time figures respectively — and the screen SHALL make that
distinction evident rather than presenting them as describing the selected period. Every
selected-period figure SHALL derive from the same represented activity bounds, clipped to today and
the earliest eligible canonical dated activity where applicable.

The daily chart SHALL offer omitting zero-minute dates as a display option. The screen SHALL render from locally stored state for offline use and SHALL present an empty-period state only when no eligible canonical dated activity exists in the window. Credited dated allocations count as activity even when no timestamped session exists. The 90-day trend SHALL use weekly aggregates and the year trend SHALL use monthly aggregates. Shorter trends SHALL use one bar per represented local day except when the active-days-only option is selected. A daily trend SHALL mark the configured daily-quest threshold as a reference line. Quest-met labels SHALL use stored daily outcomes. The window summary SHALL show its quest-met day count and the lifetime section SHALL show current and longest streaks. The session-insights summary SHALL show the session count, the
average session length, and the longest session within the window. The time-of-day pattern SHALL
group recorded session minutes by local start hour into morning, afternoon, evening, and night and SHALL highlight the peak
bucket. The achievement-rarity breakdown SHALL show the count of unlocked achievements per rarity
tier as a stacked bar with a per-tier legend. The most-played-games list SHALL rank games by
tracked minutes within the window, distinct from the Library's lifetime playtime ordering, and
SHALL show at most five entries.

#### Scenario: Viewing analytics with data
- **WHEN** the Analytics screen is shown and eligible canonical dated activity exists within the
  selected window
- **THEN** the screen presents a period-appropriate playtime trend, a streak summary, and a most-played-games
  list, each derived from locally stored state

#### Scenario: Dated allocations without sessions
- **WHEN** the selected window contains credited dated allocations but no recorded sessions
- **THEN** the trend and combined Most Played list include those visible dated minutes and the session-only insights identify timing as unavailable

#### Scenario: Daily playtime chart
- **WHEN** a daily trend is shown with tracked minutes on one or more represented days
- **THEN** the chart draws one bar per represented local day in the window, subject to the active-days-only display option, with the bar height proportional to
  that day's tracked minutes, and a horizontal reference line at the configured daily-quest
  threshold. The chart includes readable max, midpoint, and baseline labels, sparse date labels for
  the window endpoints, and a legend identifying the quest threshold

#### Scenario: Quest threshold reference line
- **WHEN** a daily trend is shown and the daily-quest threshold is greater than zero
- **THEN** the chart draws a reference line at that threshold value and uses stored outcomes to
  identify quest-met days, including when Focus-only credit or missing evidence differs from bar totals

#### Scenario: Readable chart scale
- **WHEN** the daily playtime window contains a high-minute outlier
- **THEN** the chart uses a rounded ceiling with visible max, midpoint, and baseline labels so the
  remaining bars can be compared without an arbitrary peak value, while preserving proportional bar
  heights

#### Scenario: Inspecting a chart day
- **WHEN** the user taps a day in the daily playtime chart
- **THEN** that bar is visually selected and the chart presents the day's date, tracked minutes, and
  whether the configured daily goal was met

#### Scenario: Inspected day broken down by game
- **WHEN** the user taps a day in the daily playtime chart that has tracked minutes
- **THEN** the screen additionally lists the games played on that day and each game's tracked
  minutes on that day, ordered by minutes descending

#### Scenario: Inspecting a day with no tracked minutes
- **WHEN** the user taps a day in the daily playtime chart that has no tracked minutes
- **THEN** the day's date and zero total are presented without a game breakdown, rather than an
  empty list

#### Scenario: Distinguishing the chart baseline
- **WHEN** the daily playtime chart is shown
- **THEN** the zero-minute baseline is rendered as a visible solid axis beneath the bars and remains
  visually distinct from the dashed daily-goal reference line

#### Scenario: Selecting a window length
- **WHEN** the user selects a window length
- **THEN** the period-appropriate trend, most-played games, session insights, quest-met day count, and
  time-of-day pattern all update to describe that length, without requiring a network call

#### Scenario: Two-week length always offered
- **WHEN** the window length options are presented
- **THEN** a two-week option is among them, whichever anchor period is selected

#### Scenario: Moving the anchor to an earlier period
- **WHEN** the user moves the window anchor to an earlier period
- **THEN** every windowed figure describes that earlier period, derived from locally stored
  sessions, without requiring a network call

#### Scenario: Calendar length steps by calendar period
- **WHEN** a calendar length is selected and the user moves the anchor one period earlier
- **THEN** the window describes the immediately preceding calendar period in full, whatever its day
  count, rather than a fixed number of days back

#### Scenario: Rolling length steps by its own duration
- **WHEN** a rolling length is selected and the user moves the anchor one period earlier
- **THEN** the window describes the duration of that length immediately preceding the previous
  window, with no gap and no overlap

#### Scenario: Similar lengths step differently
- **WHEN** the user steps a 30-day window and a one-month window back from the same anchor
- **THEN** the 30-day window moves back exactly 30 days and the one-month window moves to the
  previous calendar month, and the length selection distinguishes the two

#### Scenario: Calendar periods of differing lengths
- **WHEN** the user steps a one-month window across months with different day counts
- **THEN** each window covers its whole calendar month, and every windowed figure describes exactly
  that month

#### Scenario: Anchor bounded by available history
- **WHEN** an earlier period precedes the earliest eligible canonical dated activity
- **THEN** the anchor cannot be moved to that period, rather than presenting a period that no data
  could populate

#### Scenario: Allocation precedes the first session
- **WHEN** an eligible credited dated allocation precedes the earliest timestamped session
- **THEN** the anchor can reach the period containing that allocation and cannot move earlier than it

#### Scenario: Anchor with no sessions inside available history
- **WHEN** the selected anchor period lies within available history but contains no sessions or
  other eligible canonical dated activity
- **THEN** the screen presents its empty state for that period, and the anchor remains movable back
  to a period that has eligible activity

#### Scenario: Streak summary
- **WHEN** the Analytics screen is shown
- **THEN** current and longest streak are grouped as lifetime figures and the quest-met day count appears with the selected-period insights

#### Scenario: Streaks do not follow the window
- **WHEN** the user moves the anchor to an earlier period
- **THEN** the current and longest streak continue to report the player's present counters, and are
  presented so they are not read as describing the selected period, while the quest-met day count
  describes that period

#### Scenario: Most-played games
- **WHEN** the Analytics screen is shown and one or more games have tracked minutes in the window
- **THEN** up to five games are listed, ordered by tracked minutes in the window descending, each
  with its name, icon, tracked minutes, and share of visible dated minutes in the window

#### Scenario: Most-played games distinct from lifetime playtime
- **WHEN** a game's lifetime Steam playtime greatly exceeds its tracked minutes in the window
- **THEN** it is ranked by its tracked minutes in the window, not by its lifetime playtime

#### Scenario: Session insights
- **WHEN** the Analytics screen is shown and one or more sessions exist in the window
- **THEN** the session-insights summary shows the number of sessions, the average session length,
  and the longest session within the window

#### Scenario: Time-of-day pattern
- **WHEN** the Analytics screen is shown and one or more sessions exist in the window
- **THEN** the time-of-day pattern groups recorded minutes by local session start into morning, afternoon, evening, and
  night, and highlights the bucket with the most minutes as the peak time

#### Scenario: Achievement rarity breakdown
- **WHEN** the Analytics screen is shown and one or more achievements are unlocked
- **THEN** the rarity breakdown shows each rarity tier's unlocked count as a segment of a stacked
  bar with a per-tier legend, using the same tier colors as the game-detail screen

#### Scenario: Rarity breakdown does not follow the window
- **WHEN** the user selects any window length or anchor
- **THEN** the achievement-rarity breakdown continues to describe all unlocked achievements, and is
  presented so it is not read as describing the selected period

#### Scenario: No tracked sessions in the window
- **WHEN** the Analytics screen is shown and no eligible canonical dated activity exists within the
  selected window
- **THEN** the screen presents an empty state explaining that analytics appear after playing and
  syncing, rather than showing empty charts or session-only distributions

#### Scenario: Offline rendering
- **WHEN** the Analytics screen is shown without network
- **THEN** it renders from the last stored state without blocking

#### Scenario: Not configured
- **WHEN** Steam credentials are not configured
- **THEN** the Analytics screen presents a not-configured state rather than empty charts

### Requirement: Analytics chart inspection is accessible without precise touch
Every represented day SHALL be inspectable through explicit date navigation or the activity calendar and accessible semantics. The trend SHALL derive its highlight from the inspected date. In a daily trend with active-days-only enabled, an inspected zero-minute date SHALL retain its selection and show a labeled, accessible selected-gap marker on the filtered axis. Chart meaning SHALL also be available as text, including the selected bucket when grouped and the date, minutes, goal state, and per-game breakdown directly beneath the trend.

#### Scenario: Inspect next day
- **WHEN** the player activates the next-day control and a later represented date exists in the current group or daily navigation
- **THEN** the next represented date, including a quiet date, becomes selected and its date, minutes, goal state, and game breakdown are updated and announced

#### Scenario: Inspect previous day
- **WHEN** the player activates the previous-day control and an earlier represented date exists in the current group or daily navigation
- **THEN** the preceding represented date, including a quiet date, becomes selected and its details are updated and announced

#### Scenario: Selection reaches a boundary
- **WHEN** the selected day is the first or last date reachable by that control
- **THEN** the unavailable direction is disabled and its state is exposed to assistive technology

#### Scenario: Direct chart touch remains available
- **WHEN** the player taps a plotted day, week, or month
- **THEN** the tapped day, week, or month is selected with the same detail and announcement behavior as explicit navigation

#### Scenario: Inspect an August bucket from another month
- **WHEN** a selected year shows December day details and the player selects the August bucket by touch, keyboard, or an accessible control
- **THEN** August is highlighted, its range and total are shown near the chart, and the day inspector moves to an eligible August date immediately

#### Scenario: Calendar selects an exact date
- **WHEN** the player opens the on-demand calendar and selects a represented date, including a quiet date
- **THEN** the day details use that exact date and the calendar distinguishes active, quiet, and selected dates in text or accessible state
- **AND** the trend highlights its day or aggregate bucket when plotted, or shows its selected-gap marker when the daily filter hides it

#### Scenario: Day navigation traverses a gap
- **WHEN** next or previous day navigation reaches a quiet date in a filtered daily trend
- **THEN** the inspector selects that date, shows zero recorded time, and moves the selected-gap marker to it without highlighting a neighboring bar
- **AND** the controls continue through adjacent represented dates, with boundary availability based on those dates

#### Scenario: Toggling active days with a quiet date selected
- **WHEN** the player turns active-days-only off or on while inspecting a quiet date
- **THEN** the inspector retains the same date and details, and the selection moves between that date's zero-minute axis position and its selected-gap marker

#### Scenario: Selected snapshot refreshes
- **WHEN** figures for the same represented period update or the period is changed
- **THEN** the inspected date remains selected if valid for the new snapshot or moves to a valid date when it is no longer represented
- **AND** retained figures and selection stay scoped to their own snapshot while a replacement is loading

### Requirement: Analytics leads with an interpretable insight
Analytics SHALL show the compact period selector, one primary playtime summary for the selected period with a comparable change when supported, and the trend before secondary chart configuration and insights. It SHALL visually distinguish selected-window figures from all-time figures. Essential insight meaning and its actual displayed period SHALL be visible as text as well as accessible semantics. A featured game's identity and minutes SHALL be visibly scoped to that game, while whole-period totals SHALL be labelled as covering all eligible visible games. Artwork SHALL NOT imply that the featured game owns aggregate figures, is currently being played, or has been completed without evidence.

#### Scenario: Window contains activity
- **WHEN** Analytics has tracked activity in the selected window
- **THEN** the first analytical summary names the dominant useful fact from that window, such as total play, active-day pattern, leading game, or change from the immediately preceding comparable window

#### Scenario: Window contains no activity
- **WHEN** the selected window has no tracked activity
- **THEN** Analytics states that directly, retains period navigation, and does not present all-time achievements or streaks as if they described the empty window

#### Scenario: Featured game and aggregate totals
- **WHEN** the headline features the leading game with artwork and its minutes
- **THEN** visible text identifies its most-played role and displayed period, and the aggregate figures identify their all-games scope separately

#### Scenario: Current calendar period
- **WHEN** a current month or year is only partly elapsed
- **THEN** overview context identifies the represented dates through today without implying future days contributed to activity figures

#### Scenario: Window is changing
- **WHEN** the selected period changes while new figures are loading
- **THEN** retained figures, featured identity/artwork, and scope labels remain attached to the same prior snapshot with an updating state until the replacement snapshot is available

#### Scenario: Standard phone opens Analytics
- **WHEN** a selected period with activity opens at standard phone sizing and default text
- **THEN** the period control, primary playtime insight, and trend are visible in the first viewport
- **AND** the fixed-week Momentum card follows the selected-period overview and trend

#### Scenario: Narrow phone uses enlarged text
- **WHEN** Analytics is shown at 360 dp with 130% text
- **THEN** the period and chart controls use short labels and wrap or stack as needed while their actions, scope, and selected states remain readable and reachable

### Requirement: Analytics labels its denominators and date gaps
Analytics SHALL identify average playtime as an average per active day and label quest consistency with its evidenced denominator. Filtered chart days SHALL retain actual dates and disclose gaps visually on the time axis as well as accessibly.

#### Scenario: Current year or recent tracking start
- **WHEN** the selected calendar period contains future dates or dates before tracking began
- **THEN** windowed metrics use represented dates only and do not imply zero play or a failed quest on unsupported dates

#### Scenario: Active days only
- **WHEN** zero-minute dates are filtered between consecutive visible bars
- **THEN** the chart and accessible day inspection expose real dates and make the omitted interval apparent

#### Scenario: Estimate and coverage affect a metric
- **WHEN** a total includes estimated minutes, a quest metric has an outcome denominator, or a breakdown has insufficient evidence
- **THEN** an adjacent label marks included estimates, names the applicable quest scope and denominators, or states which evidence is unavailable
- **AND** the player can open accessible methodology or an estimate explanation for the qualified value

### Requirement: Analytics presents personal momentum with independent dated scope
Analytics SHALL present a compact personal momentum card after the selected-period trend and day details, explicitly describing recorded personal activity over the last seven completed local days versus the preceding seven. Both actual date ranges and the fixed scope's independence from the main Analytics period selector SHALL be understandable in visible text and semantics. The card SHALL use the eligibility, ranking, limit, and caveats of personal-play-momentum, and distinguish growth from newly recorded activity. It SHALL not replace the main selected-window headline, label personal momentum as Steam community growth, or duplicate a recent-play collection's membership view.

#### Scenario: Main period selector changes
- **WHEN** the player selects a different Analytics month, year, or rolling window
- **THEN** the personal card retains its own fixed dated comparison and clearly identifies that it describes the recent completed weeks

#### Scenario: Candidate inspected
- **WHEN** an eligible title appears
- **THEN** its current/baseline recorded minutes, growth amount or newly-recorded reason, and both period scopes are inspectable

#### Scenario: Learning or no qualifying increase
- **WHEN** history is insufficient or no title qualifies
- **THEN** the card shows the corresponding concise explanation without unsupported growth or community claims

#### Scenario: No Momentum result
- **WHEN** the independently scoped comparison has no qualifying result or lacks enough history
- **THEN** the short state explains why and leaves the selected-period overview in the leading position

### Requirement: Analytics offers accessible core play insights
Analytics SHALL present compact comparisons and core insights for play mix, variety, sessions, Focus and quest consistency. The activity calendar SHALL be an on-demand exact-date control with compact month navigation, textual date details, and the same selection as the trend and day details.

#### Scenario: Long selected range
- **WHEN** the player selects 90 days or a year
- **THEN** the primary trend uses weekly or monthly aggregates and the calendar still supports inspecting an exact local date and its game breakdown

#### Scenario: Alternative to precise touch
- **WHEN** the player navigates with accessibility actions or enlarged text
- **THEN** period and selected-day labels, values and interactions remain reachable without relying on color or chart geometry

#### Scenario: Selected period contains game and session insights
- **WHEN** the period contains enough evidence for the relevant metrics
- **THEN** one ranked list combines Most Played and play mix with aligned minutes, shares and the remaining share
- **AND** session counts and durations, duration distribution, and the weekday and time-of-day matrix are grouped, with matrix columns labeled where values are read
