# Design

## Context

See [proposal.md](proposal.md) for the motivation. What shapes the approach:

- The ordinary short-gap estimate accepts an increase of at most the elapsed minutes plus one. `recover-missed-playtime` added that limit in v1.13.9. Earlier versions recorded larger increases as sessions, sometimes with more minutes than the session was long.
- Timing evidence is clipped to the time since the previous check. When Steam reports 30 minutes in a 15-minute gap, evidence can place 15 at most and the rest becomes an estimate, even when the cloud saw the whole session.
- Valve doesn't document the step. In a recent backup, 56 of the 99 increases found within 25 minutes of the previous check were 26 to 35 minutes. Among increases of that size that came within two hours of the game's previous one, the median spacing was 31 minutes.
- Since v2.10.0, a session share stored with `ESTIMATE` quality counts as estimated in History and Analytics. Without a label change, minutes placed by the new rule would still show as estimated.

## Goals / Non-Goals

**Goals:**

- One placement rule, used for new increases, late evidence and earlier estimates.
- Never create a session that overlaps the game's recorded play or holds more minutes than its length allows.
- Leave credited quantity, dates and progression untouched.

**Non-Goals:**

- The rest of issue #244: evidence retention, a shared reconciliation step, tolerance for cloud matching, and the "Reconcile playtime history" action.
- Joining back-to-back sessions. The app already splits long play this way, and joining it affects every session figure, so it needs its own change.
- Gaps over 30 minutes. Allowing the step there when play was already under way would lower the November and December shares by only about one more point.
- Checking for overlap with other games. Existing short-gap sessions don't either.

## Decisions

### 1. Add the rule to the shared planner, beside the ordinary estimate

`PlaytimeAttributionPlanner.datedPlan` applies the rule to whatever the ordinary estimate and `placeEvidence` leave over. New increases, late evidence and earlier estimates all reach that code, so they can't drift apart.

`qualifiesForOrdinaryEstimate` stays as it is. `shouldConsultPeriodicPlacement` uses it to decide whether to ask the cloud, and loosening it would skip reads that could supply real times.

*Alternative: raise the ordinary limit by 30 minutes.* Rejected because it reduces cloud reads and brings back sessions with more minutes than their length.

### 2. Work backwards from the best-known end

The planner picks the end, then goes back only as far as the minutes need, as the spec defines. "Earlier recorded play" means all of the game's stored sessions, funded or not, plus the spans already used by other increases. The committer already loads every session once per commit, so this adds no query there.

With evidence, the planner emits a `TimedPlacement` with `source = ESTIMATE` directly before the earliest evidence placement. Without evidence, it uses the existing session branch with the computed start, so an open session is extended as it is today. The stored evidence identity records the span actually placed.

A targeted check's retries move the previous observation past the end of play. The planner therefore accepts a known end up to 30 minutes before the previous observation, for this rule only. This replaces the earlier choice never to give an after-quit increase a start time, but only for short gaps.

### 3. One session for new increases, separate sessions for earlier ones

For a new increase, `PlaytimeRecoveryCommitMapper` writes a step placement and the evidence placement it touches as one session with two funded shares. The session is marked partly timing-informed. Late evidence that replaces a step session produces the same shape.

Earlier estimates are added as new sessions beside the recorded ones. Backups identify a session by game, start and end. Import can skip replaced sessions, but no app code records which ones were replaced. Changing a stored session's start would therefore let an older backup add the old copy again and count its minutes twice.

*Alternative: stretch the stored sessions and start recording the replaced ones.* It gives tidier past months, but adds restore risk to a change that is otherwise additive.

### 4. Count estimates by missing session times, not by stored quality

In `PlaytimeProvenance.timedSteam`, an `ESTIMATE` share contributes Steam-credited minutes and no estimated minutes. Unknown-time allocations still count as estimated. The stored quality stays `ESTIMATE`, so late evidence can still replace those minutes and backups are unaffected.

### 5. Late evidence re-places the remainder in the same revision

`RecoveryPlacementReconciler.computeContributionReplacement` already treats `ESTIMATE` shares as replaceable. The planner now returns a step placement for the minutes the evidence doesn't cover, so they no longer turn into an estimate. The reconciler's `publicationDelayConflict` flag keeps blocking the ordinary estimate, but not this rule.

The planner can return a step placement without any new evidence. A result with no evidence-sourced placement must therefore count as no change, or every read would create a revision.

### 6. Convert earlier estimates during a normal sync

The pass runs in `SteamSyncWorker`'s locked section, after pending work is finished and before the new observation is committed. It selects active, dated, unprotected single-day allocations whose window is at most 30 minutes.

- **Atomic:** each increase is converted in one transaction that writes the new revision, session, shares and journal, retires the old allocation and recipe, and checks conservation.
- **No recompute:** minutes and dates don't move, so the journal is written as finalized and no progress event can result.
- **No completion marker:** the stored rows decide what is left. Repeated runs do nothing, and estimates from a restored backup are picked up on the next sync.
- **End of play:** stored estimates don't keep a targeted check's known end, so without evidence these sessions end at the check itself.
- **No batch limit:** recovery has only existed since October 2026, so at most a few months of estimates can qualify.

*Alternative: a preview and confirmation in Settings, as the issue proposes for cloud repair.* Not needed here because no total, date or reward changes.

## Risks / Trade-offs

- [Session times can be off by up to about half an hour] → The approximate-start qualifier stays, and later evidence still replaces them.
- [Past months show more, shorter sessions] → In the same backup, November goes from 171 to 219 sessions and the average from 28 to 26 minutes. Totals don't change, and new increases don't have this effect.
- [Steam reports differently for other players or changes its step] → Larger increases keep today's fallback, and smaller steps already fit.
- [Repeated evidence keeps creating revisions] → The no-change guard in decision 5, with a test that reconciles the same evidence twice.
- [A session with two shares from one increase is new to backups] → A round-trip test through export, validation and restore.

## Migration Plan

No schema, backup-format or cloud change. Earlier estimates convert on the first sync after the update. An older app version reads the converted rows as ordinary approximate sessions, so a rollback needs no data repair.
