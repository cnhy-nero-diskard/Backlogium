# steam-sync

## Purpose

Defines Steam integration for the Android app: polling the Steam Web API on a
periodic background schedule using configured credentials, synthesizing play
sessions by diffing reported playtime across polls, establishing a baseline on
first sync so historical playtime is not misread as new sessions, and surfacing
sync failures without discarding the last good data.

## Requirements

### Requirement: Steam credential configuration
The system SHALL read the Steam Web API key and SteamID64 from an encrypted in-app credential
store (populated by the in-app onboarding flow), expose them through a credentials repository, and
SHALL NOT hardcode or commit these values. On first access, when the store is empty and
`BuildConfig` carries non-blank values, the system SHALL seed the store from `BuildConfig` once;
after seeding the encrypted store is the source of truth. All Steam requests SHALL obtain the key
and SteamID from the credentials repository rather than reading `BuildConfig` directly.

#### Scenario: Credentials present
- **WHEN** the encrypted store holds a Steam API key and SteamID64
- **THEN** the values are exposed through the credentials repository and used for all Steam requests

#### Scenario: Credentials seeded from build config
- **WHEN** the store is empty and `steam.apiKey`/`steam.steamId` were provided at build time
- **THEN** the values are imported into the encrypted store once and used thereafter as the stored
  credentials

#### Scenario: Credentials missing
- **WHEN** no credentials are stored and none can be seeded
- **THEN** the app treats itself as not configured and presents the onboarding flow instead of
  crashing

### Requirement: Periodic Steam poll
The system SHALL poll the Steam Web API on a periodic background schedule using
WorkManager with a minimum interval of 15 minutes, requiring network connectivity,
and SHALL reschedule itself across app restarts and device reboots.

#### Scenario: Scheduled poll succeeds
- **WHEN** the periodic worker runs with network available and valid credentials
- **THEN** it fetches `GetOwnedGames` (with app info and played free games) and `GetSteamLevel`, and persists the results to the local database

#### Scenario: No network
- **WHEN** the worker runs without connectivity
- **THEN** the run is deferred by WorkManager and the last synced data remains intact

#### Scenario: Manual sync
- **WHEN** the user triggers "Sync now"
- **THEN** a one-time expedited poll is enqueued and executes independently of the periodic schedule

### Requirement: Bounded inline sync work
A periodic or manual sync SHALL perform only a bounded amount of network work inline, proportional
to recent play activity rather than to library size, so that sync duration does not grow with the
number of games owned and cannot approach the platform's background execution limit.

#### Scenario: Sync duration independent of library size
- **WHEN** a sync runs for a player with a large library and little recent play activity
- **THEN** the number of requests it issues is proportional to recently played games, not to the
  library

#### Scenario: Library-scale work is deferred
- **WHEN** work covering the whole library is due
- **THEN** it is performed by a separate deferred pass rather than inline in the sync

#### Scenario: Manual sync stays responsive
- **WHEN** the player triggers "Sync now"
- **THEN** it completes without waiting for library-scale work

#### Scenario: A library with no stored derived data does not force a sweep
- **WHEN** a sync runs against a library for which no per-game achievement data has been stored yet,
  as on a first install or after a restore from backup
- **THEN** it still issues only a bounded number of requests, and the uncovered games are left to
  subsequent syncs and to the deferred pass rather than fetched in one inline sweep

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

### Requirement: Play deltas available to dependent work
The sync SHALL make the per-game playtime deltas it computes available to work that depends on
knowing which games were played, so that information is derived once per run rather than
rediscovered by refetching.

#### Scenario: Deltas passed to achievement refresh
- **WHEN** a sync computes which games' playtime increased
- **THEN** that set is used to select which games' achievements to refresh, without additional
  requests to determine it

#### Scenario: Baseline sync yields no deltas
- **WHEN** the sync is the first one and establishes a baseline
- **THEN** no playtime deltas are reported, and no achievement refresh is triggered by play evidence
  in that run

### Requirement: Prior session state read in bulk
The sync SHALL read the prior open-session state it needs for playtime diffing in a bounded number
of database queries rather than one query per owned game.

#### Scenario: Reconstructing diff state
- **WHEN** a sync reconstructs prior session state before writing new playtime
- **THEN** the open sessions are retrieved in bulk, and the number of queries does not grow with the
  size of the library

#### Scenario: Diff results unchanged
- **WHEN** prior session state is read in bulk instead of per game
- **THEN** the synthesized sessions are identical to those produced by the per-game reads

### Requirement: First-sync baselining
The system SHALL treat the first successful poll as a baseline, recording current
playtime totals without creating any historical sessions or unknown-time allocations. A baseline poll SHALL NOT record an
arrival time for any game it observes, so that the games a player already owned are never
presented as newly acquired.

#### Scenario: Initial install poll
- **WHEN** the first successful poll completes and no prior playtime is stored
- **THEN** each game's `playtime_forever` is stored as the baseline and zero sessions or unknown-time allocations are created

#### Scenario: Deltas after baseline
- **WHEN** subsequent polls observe playtime increases beyond the baseline
- **THEN** only those post-baseline deltas are credited through sessions or unknown-time allocations

#### Scenario: Baseline records no arrivals
- **WHEN** the baseline poll stores a library of any size
- **THEN** no game is given an arrival time and no acquisition is announced

#### Scenario: Baseline still records last-played times
- **WHEN** the baseline poll observes games with last-played times reported by Steam
- **THEN** those times are stored, since they describe existing history rather than a change

### Requirement: Persist player identity on sync
The sync SHALL persist the player's Steam persona name and avatar URL alongside the existing
profile aggregates, so identity is available to the UI without a network call. The summary's
`loccountrycode` SHALL NOT be stored as a store region: it is the public profile location, not the
payment-derived Steam Store Country. An explicitly configured store region SHALL be retained until
that setting changes.

#### Scenario: Identity captured during sync
- **WHEN** a sync completes successfully
- **THEN** the player's current persona name and avatar URL are stored locally

#### Scenario: Identity refreshed on change
- **WHEN** a later sync observes a different persona name or avatar
- **THEN** the stored values are updated to the newer ones

#### Scenario: Identity unavailable
- **WHEN** the player summary cannot be retrieved or exposes no identity fields
- **THEN** any previously stored identity is left intact and the sync does not fail

#### Scenario: Profile location is not a store region
- **WHEN** the player summary exposes a country
- **THEN** it is not stored as a store region, and any explicitly configured region is left intact

### Requirement: Sync failure surfacing
The system SHALL surface sync failures while retaining the last good data. It SHALL distinguish an explicitly confirmed empty owned library from a privacy error or an unconfirmed empty response.

#### Scenario: Private profile or empty response
- **WHEN** a poll returns an unconfirmed empty response or an authorization/privacy error
- **THEN** the app retains the last synced data and exposes a recoverable error state indicating the profile may be private

#### Scenario: Confirmed empty response
- **WHEN** an explicitly confirmed zero-game response is accepted and committed
- **THEN** the poll reports a successful empty baseline

### Requirement: Library polls expose attributable operation results
Each library poll SHALL expose whether it committed, did not perform the operation, or failed with a recoverable reason. The result SHALL belong to the exact operation and admitted account. Scheduler success alone SHALL NOT establish a library commit.

#### Scenario: No library commit
- **WHEN** a poll is refused at account admission, has no credentials, or receives an unreadable library response
- **THEN** its result explains the unsuccessful operation without borrowing another poll's result

#### Scenario: Worker stops after committing
- **WHEN** an accepted library transaction commits before the worker is interrupted while publishing its result
- **THEN** recovery can attribute that commit to the exact operation and account from durable evidence

#### Scenario: Parallel library polls
- **WHEN** overlapping manual and periodic polls observe the same increase
- **THEN** each result describes its own operation and the increase is credited once

### Requirement: Confirmed library baseline readiness is durable and account-scoped
The system SHALL record evidence of a confirmed owned-library baseline for the admitted account in the transaction that accepts the response, including a confirmed zero-game response. Account reset SHALL invalidate the prior account's evidence. A failed refresh SHALL preserve the last valid confirmation.

#### Scenario: Library transaction rolls back
- **WHEN** an initial library transaction is interrupted before commit
- **THEN** it leaves no independent confirmation record

#### Scenario: Legacy or restored library lacks provenance
- **WHEN** local rows or a sync timestamp exist without trusted confirmation for the active account
- **THEN** readiness remains unconfirmed until a valid owned-library poll commits

#### Scenario: Later refresh fails
- **WHEN** a refresh fails after the active account has a confirmed baseline
- **THEN** the prior confirmation remains usable

#### Scenario: Account replacement
- **WHEN** account replacement is pending or has completed
- **THEN** the previous account's confirmation cannot grant readiness to the replacement account

### Requirement: A game has at most one open session
The system SHALL ensure that no game can have two open sessions stored at the same time,
whichever mechanism synthesized them. This SHALL hold when two observations for the same game
are derived concurrently and commit in either order, and SHALL NOT depend on process-scoped
mutual exclusion for its correctness, because observations reach the session ledger from paths
that do not share a lock.

Where an observation would open a session for a game that already has one open, the system
SHALL treat that observation as an extension of the existing session rather than as a new
session, or SHALL reject it — never append a second open row.

The consequence this prevents is not a transient duplicate but a permanent one. Once two open
rows exist for one game, a query for "the" open session returns an arbitrary one of them: one
row can remain orphaned open indefinitely, session counts are doubled in history and
analytics, and subsequent extension and close actions land on whichever row the unordered
query happened to return. There is no external source of session boundaries to reconcile
against afterwards, so the duplicate cannot be resolved after the fact.

#### Scenario: Two concurrent observations for the same game
- **WHEN** two observations for a game with no open session are derived concurrently, and both
  reach the write boundary before either has committed
- **THEN** exactly one open session exists for that game afterwards, and the other observation
  either extends it or is rejected

#### Scenario: Commit order does not matter
- **WHEN** two concurrent observations for the same game commit in either order
- **THEN** the resulting stored state is the same, and contains one open session

#### Scenario: Correctness does not rest on a process lock
- **WHEN** the guarantee is exercised with any process-scoped sync coordination disabled
- **THEN** it still holds, because the paths that write sessions do not all take the same lock

#### Scenario: Different games are unaffected
- **WHEN** two different games each have an open session at the same time
- **THEN** both are valid, because the constraint is per game and not global

#### Scenario: Natural-key lookups stay tolerant
- **WHEN** the backup/restore merge engine looks up a session by its game, start, and end
  timestamps
- **THEN** that lookup remains tolerant of a real-world collision among closed sessions, and a
  collision there does not fail a sync or an import

### Requirement: A synthesized session interval is never inverted
A stored session SHALL NOT have an end timestamp earlier than its start timestamp. When an
observation's timestamp precedes the interval it would open or extend — as happens when the
device wall clock moves backwards between polls — the system SHALL NOT store the inverted
interval. It SHALL either refuse the action or clamp the boundary so the interval remains
non-inverted, and the refusal or clamp SHALL be recorded rather than discarded silently.

The guarantee SHALL apply to every emission site on the playtime-diffing path, both the action
that opens a session and the action that extends one, since both derive a boundary from the
current clock reading.

Tracked minutes are unaffected by this requirement: they come from Steam's reported delta and
remain correct across a clock change. What a rollback corrupts is session history and recency,
for which the device clock is the only source — so an impossible interval that reaches storage
cannot be repaired from anywhere.

#### Scenario: Clock moves backwards while a session is open
- **WHEN** a game has an open session and the next observation reporting a playtime increase
  arrives with a timestamp earlier than that session's start
- **THEN** no stored session has an end earlier than its start

#### Scenario: Rollback while opening a session
- **WHEN** an observation would open a session whose derived start is later than its derived
  end, because the clock moved backwards between the previous poll and this one
- **THEN** the inverted interval is not stored

#### Scenario: Rewound boundary does not survive into a close
- **WHEN** a session's boundary was subject to a backwards clock movement and a later
  observation reporting no increase closes it
- **THEN** the closed session's interval is still non-inverted

#### Scenario: Tracked minutes are preserved
- **WHEN** a backwards clock movement causes an action to be refused or clamped
- **THEN** the playtime delta Steam reported is still accounted for, because it does not
  depend on the device clock

#### Scenario: Forward clock jumps remain ordinary
- **WHEN** the device clock moves forward between polls
- **THEN** sessions extend normally, because a forward jump produces no inverted interval

### Requirement: Concurrent polls cannot double-count
A playtime increase SHALL be recorded exactly once no matter how many polls observe it. The
system SHALL guarantee this by deriving each poll's committed delta from baselines read within
the same transaction that commits it, so a poll committing after another has already advanced
a baseline records nothing further. This guarantee SHALL NOT depend on scheduling behaviour,
work-request identity, or the two polls running in the same process.

Additionally, a manual request made while a poll is already running SHOULD be absorbed rather
than starting redundant remote work, and the interface SHALL reflect that rather than
appearing to do nothing.

#### Scenario: Manual request during a running poll
- **WHEN** the user requests a sync while a scheduled poll is already running
- **THEN** the observed playtime increase is recorded exactly once

#### Scenario: Two polls commit the same observed increase
- **WHEN** two polls both observe the same playtime increase and both reach their commit
- **THEN** the second commit derives its delta from the already-advanced baseline and records
  no additional session and no additional minutes

#### Scenario: Manual request while idle
- **WHEN** the user requests a sync and no poll is running
- **THEN** a poll begins promptly

#### Scenario: Interface reflects an absorbed request
- **WHEN** a manual request is absorbed because a poll is already in flight
- **THEN** the interface indicates that a sync is in progress rather than leaving the
  request without visible effect

#### Scenario: Daily totals are not double-credited
- **WHEN** two poll requests overlap in time for the same playtime increase
- **THEN** the day's recorded minutes increase by that increase once, not twice

### Requirement: A poll's raw persistence is atomic
The raw data a poll produces — synthesized sessions, recovery snapshots, funded contributions, unknown-time allocations, per-game playtime baselines, daily
progress, and player profile fields — SHALL be committed as one unit that either applies
completely or not at all. A playtime baseline SHALL NOT be advanced unless the progress that
advance represents is committed with it.

Derived gamification values are written separately, immediately afterwards, through the
existing recoverable protocol that spans the database and settings storage. They are excluded
from this unit because that protocol cannot execute inside a database transaction, and because
derived values can be regenerated from committed raw data whereas raw data cannot be
regenerated from anything.

#### Scenario: Interruption during persistence
- **WHEN** a poll's persistence is interrupted partway through
- **THEN** no part of it has been applied, and the stored baseline still reflects the
  state before the poll, so the same increase is observed again on the next poll

#### Scenario: Baseline and credited progress move together
- **WHEN** a poll advances a game's playtime baseline
- **THEN** the daily progress crediting that advance is committed in the same unit, so
  no observed minutes can be stranded behind a moved baseline

#### Scenario: Network work precedes persistence
- **WHEN** a poll needs remote data to compute what it will persist
- **THEN** all such data is fetched before persistence begins, so no remote call occurs
  partway through a commit

#### Scenario: Failure preserves last-good data
- **WHEN** a poll fails at any point
- **THEN** previously stored data is unchanged, and the failure is surfaced rather than
  partially applied

#### Scenario: Interruption between raw and derived writes
- **WHEN** a poll commits its raw data and is interrupted before derived values are written
- **THEN** the raw data remains committed, the incomplete derived write is detected on the next
  attempt, and derived values are regenerated from the committed raw data

#### Scenario: Recovery baseline and allocation commit together
- **WHEN** a poll advances a recovery baseline and authorizes unknown-time minutes
- **THEN** the snapshot, contribution, allocation and raw daily credit commit as one unit
- **AND** derived-state materialization remains recoverable through the existing protocol

### Requirement: The sync writes only Steam-owned fields
When persisting a poll, the system SHALL update only those per-game fields for which
Steam is the authority — name, icon, total and recent playtime, the last-played time, the diff
baseline, and the sync timestamp. Fields the app owns — focus tagging, target minutes, and imported
history offsets — SHALL NOT be written by a poll, so that a concurrent user action or
import cannot be reverted by it.

The time a game first appeared in the library is written by a poll exactly once, when that poll
observes a game not previously stored and is not establishing the library baseline. A poll SHALL
NOT write it for a game that already has one, and SHALL NOT write it for any game during a baseline
poll.

A poll that observes a play increase SHALL evaluate, before overwriting the game's stored last-played
time, whether the play it observed followed a dormant period, and SHALL record a return where it
did. This evaluation SHALL happen within the poll because the value it depends on is destroyed by the
poll's own update.

The evaluation SHALL be expressed in event time. The path that commits an observation SHALL accept
the time the play occurred as an input supplied by its caller, and SHALL NOT substitute the time of
the commit for it, so that a delayed poll cannot report a gap or a return that the play times do not
support.

#### Scenario: Focus toggled during a poll
- **WHEN** the user changes a game's focus flag while a poll is in progress
- **THEN** that change survives the poll's persistence

#### Scenario: History import during a poll
- **WHEN** an imported history offset is written for a game while a poll is in progress
- **THEN** that offset survives the poll's persistence

#### Scenario: A newly owned game
- **WHEN** a poll observes a game not previously stored
- **THEN** the game is created with Steam-owned fields populated and app-owned fields at
  their documented defaults

#### Scenario: Arrival time stamped once
- **WHEN** a non-baseline poll observes a game not previously stored
- **THEN** its arrival time is set to the time of that poll and is never changed by a later poll

#### Scenario: Last-played time is Steam-owned
- **WHEN** a poll observes an owned game
- **THEN** its stored last-played time is updated from Steam's reported value

#### Scenario: Last-played time absent from the payload
- **WHEN** Steam's response omits a last-played time for a game
- **THEN** that game's stored last-played time is left unknown and the poll does not fail

#### Scenario: Return evaluated before the overwrite
- **WHEN** a poll observes a play increase for a game
- **THEN** it evaluates dormancy against the previously stored last-played time before replacing it

#### Scenario: The play time is supplied, not assumed
- **WHEN** a poll commits an observation for a game
- **THEN** it supplies the time that play occurred, taken from the newly reported last-played time,
  rather than the commit path reading a clock

#### Scenario: A poll delayed by a long offline period
- **WHEN** a poll runs after the system has been unable to observe for a long time
- **THEN** the returns and gaps it records reflect the play times reported by Steam, not the length
  of the gap in observation

#### Scenario: Return recorded in the same commit
- **WHEN** a poll records a return for a game
- **THEN** the return is committed in the same unit as the playtime baseline and last-played time it
  was derived from, so no combination of the three can be observed partially applied

### Requirement: Derived values record and verify the configuration that produced them
Rule configuration SHALL carry a version that changes whenever the configuration changes, and
SHALL be read together with that version. Before derived values are written, the system SHALL
verify that the version is still current and SHALL refuse the write if it is not. Stored
derived values SHALL record the version that produced them, so persisted rules and persisted
derived state can be compared rather than assumed to agree.

Because rule configuration and derived values are held in separate stores that cannot commit
together, this requirement is satisfied by detecting and refusing a superseded write, not by
making the two writes atomic.

#### Scenario: Rules changed during a poll
- **WHEN** the user changes rule configuration after a poll has computed derived values but
  before that poll writes them
- **THEN** the poll does not write those derived values, and a recomputation under the current
  configuration follows

#### Scenario: Raw data survives a refused derived write
- **WHEN** a derived write is refused because the configuration changed
- **THEN** the poll's observed sessions, playtime baselines, and daily progress are still
  committed, because that data is unrecoverable and does not depend on configuration

#### Scenario: Version is recorded with the values
- **WHEN** derived values are written
- **THEN** the configuration version that produced them is stored with them

#### Scenario: Disagreement is detectable
- **WHEN** stored derived values and the current configuration are compared
- **THEN** a mismatch is identifiable from the stored version rather than being invisible

#### Scenario: Configuration unchanged
- **WHEN** the configuration is unchanged between computation and writing
- **THEN** the derived values are written and stamped with that version

### Requirement: Profile fields are written by their owning domain only
Each writer of the player profile SHALL update only the fields it owns — sync status,
Steam identity, gamification aggregates, or history-import state — rather than replacing
the whole record, so that concurrent writers in different domains cannot overwrite each
other's fields.

#### Scenario: Concurrent writes in different domains
- **WHEN** one operation updates gamification aggregates and another updates sync status
- **THEN** both updates are present afterwards

#### Scenario: Recording a sync failure
- **WHEN** a poll fails and records the failure on the profile
- **THEN** only the failure-reporting fields change, leaving identity and aggregates
  untouched
### Requirement: Playtime is attributed to a session's start date
Timestamped session minutes SHALL be credited to the local date on which that session began, rather than the poll date, and a timestamped session SHALL remain atomic across midnight. Multiple timestamped sessions SHALL be attributed independently by start date.

Unknown-time play SHALL instead be credited to its explicit frozen allocation dates under playtime-recovery. An unknown-time allocation SHALL NOT acquire a synthetic session-start timestamp to satisfy this rule. One increase SHALL be able to credit multiple dates through independent sessions and/or day allocations. Crediting or moving minutes on a previously evaluated date SHALL re-evaluate that date's quest, including a change from met to unmet after placement correction.

#### Scenario: Session crossing midnight
- **WHEN** a session begins before local midnight and continues after it
- **THEN** all of its minutes are credited to the date on which it began

#### Scenario: Open session extended past midnight
- **WHEN** an already-open session accumulates further minutes on a poll occurring on a
  later date
- **THEN** those minutes are credited to the date the session began, not the date of the
  poll

#### Scenario: One poll spanning two dates
- **WHEN** a single poll observes minutes for one session that began yesterday and another
  that began today
- **THEN** both dates receive their respective minutes

#### Scenario: One increase credited to several dates
- **WHEN** one observed increase is written as several sessions that began on different dates
- **THEN** each date receives the minutes of the sessions that began on it
- **AND** no session's minutes are divided between them

#### Scenario: Crediting a past date reopens its evaluation
- **WHEN** minutes are credited to a date whose quest was previously evaluated
- **THEN** that date's quest status is re-evaluated, and a change from unmet to met is
  persisted

#### Scenario: Attribution does not depend on poll timing
- **WHEN** the same credited activity has the same usable timing evidence or frozen allocation dates
- **THEN** every surface uses those dates independently of when a later poll or render occurs

#### Scenario: Unknown-time allocation date
- **WHEN** recovered play is allocated to Wednesday without session timing
- **THEN** Wednesday receives that credit without creating a session start

#### Scenario: Correction re-evaluates the date losing minutes
- **WHEN** a placement-only correction moves qualifying minutes away from a previously met date
- **THEN** that date's daily total and quest are re-evaluated, including persisting a met-to-unmet change
- **AND** the same correction re-evaluates the receiving dates without changing the game's credited quantity



### Requirement: A playtime baseline is only diffed against the same account
The system SHALL NOT compare a stored playtime baseline against a poll for a different Steam
account. Session synthesis SHALL be possible only where the baseline and the observed playtime
originate from the same account, so that neither a fabricated session nor a suppressed one can
result from an account change.

#### Scenario: Poll following an account change
- **WHEN** the first poll after a confirmed account change occurs
- **THEN** it is treated as a first sync and establishes new baselines, synthesizing no sessions

#### Scenario: Higher totals on the new account
- **WHEN** the new account's total playtime for a game exceeds the stored baseline from the
  previous account
- **THEN** no session is synthesized from that difference

#### Scenario: Lower totals on the new account
- **WHEN** the new account's total playtime for a game is below the stored baseline from the
  previous account
- **THEN** the baseline is re-established from the new account's value, so subsequent genuine
  playtime is recorded rather than suppressed

#### Scenario: Same account across polls
- **WHEN** consecutive polls are for the same account
- **THEN** session synthesis by playtime diffing behaves exactly as specified for normal

#### Scenario: A game without Steam-reported playtime is not diffed
- **WHEN** a tracked game is absent from the player's Steam library
- **THEN** it is excluded from playtime diffing entirely, and no session for it is created or
  closed by this mechanism
  operation

### Requirement: Play-triggered targeted playtime fetch
When an observed play session ends, the system SHALL fetch the stopped game's playtime from Steam
without waiting for the next periodic poll. The fetch SHALL be scoped to that one game, so its cost
is independent of library size, and SHALL request no data other than playtime. Scoping is a
constraint on attribution and on request cost, not a claim about response shape: the request MAY
retrieve a bounded recent-game window and select the stopped game's observation from it.

#### Scenario: Session ends
- **WHEN** presence observation reports that a game which was running is no longer running
- **THEN** a targeted playtime fetch is scheduled for that game

#### Scenario: Fetch is scoped to one game
- **WHEN** a targeted playtime fetch runs
- **THEN** it requests a bounded recent-game window, selects only the stopped game's
  observation, and its request count does not grow with the size of the library

#### Scenario: Periodic cadence unchanged
- **WHEN** a targeted playtime fetch is scheduled, running, or exhausted
- **THEN** the periodic poll continues on its existing schedule, unchanged

#### Scenario: Session start is not a trigger
- **WHEN** presence observation reports that a game has started running
- **THEN** no targeted playtime fetch is scheduled

#### Scenario: Presence change that leaves the game running
- **WHEN** the player's presence state changes while the same game is still running
- **THEN** no targeted playtime fetch is scheduled

#### Scenario: Response for an unexpected game
- **WHEN** a targeted playtime fetch's response carries playtime for games other than the one
  that stopped, which a bounded recent-game window is expected to do
- **THEN** those observations are discarded and no playtime is attributed for them, so only
  the stopped game can be committed by this mechanism

### Requirement: Targeted fetch retries on a bounded schedule
Because Steam does not publish a game's updated playtime at the instant that game exits, the system
SHALL retry a targeted playtime fetch on a bounded schedule. The schedule SHALL stop at the first
observation showing an increase over the stored baseline, SHALL be exhausted after a bounded number
of attempts, and SHALL treat exhaustion as an ordinary outcome rather than a failure.

#### Scenario: Increase observed on a later attempt
- **WHEN** an attempt observes playtime greater than the stored baseline for that game
- **THEN** the observation is applied and no further attempts are made

#### Scenario: Increase observed immediately
- **WHEN** the first attempt already observes an increase
- **THEN** the observation is applied and exactly one request was issued for that session

#### Scenario: Schedule exhausted
- **WHEN** every attempt in the schedule observes no increase
- **THEN** the schedule ends without being retried or extended, and the periodic poll remains
  responsible for observing the increase whenever Steam publishes it

#### Scenario: Session too short to register
- **WHEN** a game runs for less time than Steam records as playtime
- **THEN** the schedule is exhausted, nothing is recorded, and this is not surfaced as a failure

#### Scenario: Request cost is bounded per session
- **WHEN** one play session ends
- **THEN** the targeted fetch issues no more than its bounded attempt count of requests for that
  session

#### Scenario: Same game stopped twice within the window
- **WHEN** a game is started and stopped again while an earlier schedule for it is still pending
- **THEN** the later schedule replaces the earlier one rather than both running

#### Scenario: A different game stopped while a schedule is pending
- **WHEN** a second game stops while a schedule for a first game is still pending
- **THEN** both games' schedules proceed independently

#### Scenario: Fetch fails
- **WHEN** a targeted playtime fetch fails for network or API reasons
- **THEN** previously stored data is unchanged and the schedule continues or ends without affecting
  the periodic poll

### Requirement: Schedule generations own targeted work
Each play-triggered schedule SHALL have a monotonically increasing generation persisted per app id.
The generation, app id, attempt index, and triggering session end SHALL be carried in every attempt's
WorkManager input. Starting a new schedule SHALL advance the generation before enqueueing its first
attempt. Generation advancement, active-generation checks, observation commits, and successor
enqueues SHALL be serialized per app id by one coordinator; WorkManager cancellation SHALL be
treated as cleanup, not as the correctness guard.

Before committing an observation or enqueueing a successor, an attempt SHALL re-read the persisted
generation while holding that coordinator's critical section. If its input generation is not active,
the attempt SHALL succeed as a no-op: it SHALL neither commit playtime nor enqueue a successor.

#### Scenario: A newer session supersedes a running attempt
- **WHEN** generation A is mid-flight, a new session end advances the app to generation B and
  replaces the WorkManager chain, then generation A resumes
- **THEN** generation A records no playtime and enqueues no successor, while generation B remains the
  only active schedule

#### Scenario: A stale attempt observes an increase
- **WHEN** an attempt from a superseded generation returns an increase after generation B became
  active
- **THEN** the increase is discarded, including its old session-end event time, and the ordinary
  commit path is not called

#### Scenario: A stale attempt observes no increase
- **WHEN** an attempt from a superseded generation reaches its no-increase path after generation B
  became active
- **THEN** it does not append a successor to either chain

### Requirement: Targeted fetches commit through the ordinary poll path
A targeted playtime fetch SHALL apply its observation through the same credited-activity synthesis and
persistence path as a periodic poll, deriving its committed delta from baselines read within the
committing transaction. It SHALL NOT synthesize sessions or allocations, credit daily progress, or author derived
values by any separate route.

#### Scenario: Same increase observed by both sources
- **WHEN** a targeted fetch and a periodic poll both observe the same playtime increase
- **THEN** the increase is recorded exactly once, and the second to commit records no additional
  session and no additional minutes

#### Scenario: Records are indistinguishable by source
- **WHEN** a targeted fetch and a periodic poll supply equivalent quantity and timing evidence
- **THEN** their credited activity, quantity baseline and daily progress are equivalent
- **AND** targeted evidence of a known play instant is retained when a later fetch observes the total

#### Scenario: The observation carries the time the play ended
- **WHEN** a targeted fetch commits an observation
- **THEN** it supplies the session end that triggered its schedule as the time the play occurred,
  rather than the time the attempt ran

#### Scenario: A later attempt does not report a later play
- **WHEN** the increase is observed by a late attempt of the schedule rather than the first
- **THEN** the time the play occurred is the same session end, so the record does not drift later
  with the attempt that happened to see it

#### Scenario: Steam-owned fields are not locally authored
- **WHEN** a targeted fetch commits an observation and its response carries no last-played time
- **THEN** it leaves the stored last-played time unchanged for the next periodic poll to set,
  rather than writing a locally-derived value into a Steam-owned field

#### Scenario: Derived values keep one author
- **WHEN** a targeted fetch commits an observation
- **THEN** derived values are written by the existing on-device path, and no second derivation is
  performed

#### Scenario: Playtime decrease
- **WHEN** a targeted fetch observes playtime lower than the stored baseline
- **THEN** no session is emitted and no negative playtime is produced

#### Scenario: Concurrency with a running poll
- **WHEN** a targeted fetch runs while a periodic poll is already in flight
- **THEN** exactly-once crediting still holds, and the targeted fetch neither fails nor is skipped
  on account of the overlap

### Requirement: A targeted fetch survives the app being closed
The schedule for a targeted playtime fetch SHALL be durable, so that a session ending immediately
before the app is backgrounded or its process ends is still collected.

#### Scenario: App closed after quitting a game
- **WHEN** the player quits a game and then leaves the app, and the app's process ends
- **THEN** the remaining scheduled attempts still run and the session is recorded

#### Scenario: Device restarted mid-schedule
- **WHEN** the device restarts while a schedule is pending
- **THEN** either the remaining attempts run or the schedule ends cleanly, and in both cases the
  periodic poll still observes the increase

### Requirement: Steam and achievement operations report measured progress
Each observable Steam sync and achievement refresh operation SHALL expose its current phase and operation identity. It SHALL report processed items and a total where work is enumerated, and an indeterminate phase otherwise.

#### Scenario: Enumerable achievement work
- **WHEN** the operation has selected the games it will process in a phase
- **THEN** progress reflects completed attempts against the selected set, including unsuccessful or skipped items

#### Scenario: Unknown duration or count
- **WHEN** the operation is fetching a library list or waiting for a response with no known item total
- **THEN** progress states the phase without a synthetic percentage

#### Scenario: Operation changes
- **WHEN** an account changes or a later attempt starts
- **THEN** counts and results from the earlier operation are not displayed for the current operation

### Requirement: Progress outcomes describe the actual operation
An operation SHALL distinguish queued, constraint wait, running, retry backoff, cancelled, succeeded, partially succeeded, and failed when the execution state supports those distinctions. Terminal summaries SHALL report available processed, updated, skipped, and failed counts without treating successful fetches as changes.

#### Scenario: Mixed results
- **WHEN** a refresh completes with both successful and failed item processing
- **THEN** the view identifies partial success and retains the available result counts

#### Scenario: Unknown scheduling cause
- **WHEN** the operation is queued and a specific blocker is unavailable
- **THEN** the status remains queued rather than claiming network wait or retry backoff
