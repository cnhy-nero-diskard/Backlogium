# Tasks

## 1. Placement rule for new increases

- [x] 1.1 Add the reporting-step check and the end and start bounds to `PlaytimeAttributionPlanner`, leaving `qualifiesForOrdinaryEstimate` unchanged. Update the `PlaytimeAttributionPlanTest` cases that pin the old limit, and verify new cases for every scenario of the three placement requirements, including 46 and 47 minutes in a 15-minute gap.
- [x] 1.2 Pass the game's earlier recorded play from `PlaytimeObservationCommitter`, and write a step placement and the evidence it touches as one session with two shares in `PlaytimeRecoveryCommitMapper`. Verify in `PlaytimeRecoveryCommitMapperTest` and `PlaytimeObservationCommitterRecoveryTest` that minutes are conserved, daily credit stays on the same date, and the 30-minute cloud-read decision is unchanged.
- [x] 1.3 Use the known end of play for after-quit checks, including retries. Verify in `PostPlaySyncWorkerTest` that a 30-minute increase on a late attempt ends at the known end, the existing 45-minute case still records no session, and short checks still don't read the cloud.
- [x] 1.4 Update the recovery paragraphs in `docs/architecture-map.md` and `docs/project-status.md`. Verify they match the delta specs.

## 2. Late evidence

- [x] 2.1 Re-place the minutes that late evidence doesn't cover with the same rule and in the same revision in `RecoveryPlacementReconciler`, and treat a result without evidence placements as no change. Verify in `RecoveryPlacementReconcilerTest` and `RecoveryPlacementReconcileUseCaseTest` that partial evidence leaves one 30-minute session and no estimate, and that repeating it creates no revision.

## 3. Estimated amounts

- [x] 3.1 Stop counting `ESTIMATE` session shares as estimated in `PlaytimeProvenance`. Verify with projector, History and Analytics tests that a mixed period counts only unknown-time minutes and that session starts keep the approximate-start qualifier.

## 4. Earlier estimates

- [x] 4.1 Add the query and use case that convert qualifying stored estimates. Verify with Room tests: fits, fits in part, doesn't fit, protected, multi-day, hidden game, interrupted between increases, and run twice.
- [x] 4.2 Run it from `SteamSyncWorker` before the new observation is committed. Verify in a worker test that it makes no extra request and leaves daily minutes, quests, streaks, XP and level unchanged with no progress event.
- [x] 4.3 Extend `BackupRecoveryRoundTripTest`. Verify that a session with two shares survives export and restore, that an older backup over converted data and a newer backup over unconverted data keep the same total without duplicate sessions, and that restored estimates convert on the next sync.

## 5. Integration

- [x] 5.1 Run `./gradlew :gamification:test :app:testDebugUnitTest` and the storage-import check from `CLAUDE.md`. Verify that both pass and that no file covered by the screenshot baselines changed.
- [ ] 5.2 Run the conversion on a private backup in a local, uncommitted test. Verify that estimated shares are about 40% for November and 9% for December 1–24, total minutes are unchanged, and no session overlaps another of the same game or exceeds its own length because of the conversion. Don't commit the backup or details from it.

## Workflow follow-up

- Comment on issue #244 with what this change covers and what remains, and leave the issue open.
