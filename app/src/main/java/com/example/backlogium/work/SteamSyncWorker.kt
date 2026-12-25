package com.example.backlogium.work

import com.example.backlogium.domain.EarlierEstimatePlacementUseCase
import com.example.backlogium.domain.OperationCounts
import com.example.backlogium.domain.OperationPhase
import com.example.backlogium.domain.OperationProgress
import com.example.backlogium.domain.OperationStatus

import android.content.Context
import androidx.hilt.work.HiltWorker
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import androidx.work.Data
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.backlogium.data.backup.ScheduledBackupGateway
import com.example.backlogium.data.credentials.AccountChangeMarkerStore
import com.example.backlogium.data.diagnostics.SyncOutcome
import com.example.backlogium.data.diagnostics.SyncRunRecorder
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.RecoveryReadStatusStore
import com.example.backlogium.data.local.dao.AchievementAdmissionDao
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.entity.LibraryPollCommit
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.AchievementAdmissionWork
import com.example.backlogium.data.repo.AchievementLibraryFetch
import com.example.backlogium.data.repo.CloudPresencePlacementReader
import com.example.backlogium.data.repo.readOrNull
import com.example.backlogium.data.repo.CloudReadTrigger
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.data.remote.dto.lastPlayedAtMillis
import com.example.backlogium.data.remote.dto.isConfirmedOwnedEnvelope
import com.example.backlogium.data.remote.dto.validatedOwnedGames
import com.example.backlogium.data.remote.dto.validatedPlaytime2Weeks
import com.example.backlogium.data.remote.dto.validatedPlaytimeForever
import com.example.backlogium.data.repo.AchievementRepository
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.CloudPresencePlaytimePlacement
import com.example.backlogium.domain.CloudReaderIdentity
import com.example.backlogium.domain.LibraryRecency
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.PlaytimeObservationCommitter
import com.example.backlogium.domain.RecoveryDerivedFinalizer
import com.example.backlogium.domain.RecoveryPlacementReconcileUseCase
import com.example.backlogium.domain.UnknownTimeMaterializer
import com.example.backlogium.domain.PlayerIdentity
import com.example.backlogium.domain.RecomputeSource
import com.example.backlogium.domain.SessionDiffer
import com.example.backlogium.domain.SharedGameConverter
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.mergePlayerIdentity
import com.example.backlogium.domain.persistVersionChecked
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Keep the owned-games poll independent from the optional fine-grained presence decision. A
 * worker can discover a game while backgrounded, but its callback can only record that a start was
 * not attempted; the Steam data fetch must still be allowed to complete and determine the worker's
 * own result.
 */
internal suspend fun <T> fetchOwnedGamesAfterPresenceDecision(
    gameDetected: Boolean,
    recordPresenceNotAttempted: suspend () -> Unit,
    fetchOwnedGames: suspend () -> T,
): kotlin.Result<T> {
    if (gameDetected) {
        try {
            recordPresenceNotAttempted()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Presence is best-effort; the owned-games poll is the sync's source of truth.
        }
    }

    return try {
        kotlin.Result.success(fetchOwnedGames())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        kotlin.Result.failure(error)
    }
}

/**
 * What one poll writes for one observed game's three recency columns.
 *
 * A null [returnedToPlayAt] means "record nothing and leave any stored return alone", not "clear
 * it" — the write path's `COALESCE` enforces that. A null [firstSeenAt] likewise means "do not
 * stamp an arrival", which for an inserted row is the positive statement that the game was already
 * here (a baseline poll) rather than a missing value.
 */
internal data class RecencyPollWrite(
    val firstSeenAt: Long?,
    val lastPlayedAt: Long?,
    val returnedToPlayAt: Long?,
)

/**
 * One observed game's recency writes, resolved before any of them is stored.
 *
 * Every input is supplied: this reads no clock and no database, which is what makes the poll's
 * ordering hazard testable. The hazard is that [storedLastPlayedAt] and [mostRecentSessionEndAt]
 * both describe the state *before* this poll — the caller must read them ahead of both its session
 * writes and its `lastPlayedAt` update, because each of those destroys the evidence that there was
 * a gap at all.
 *
 * @param isBaseline whether this poll is establishing the library rather than observing a change to
 *   one — meaning it found no stored library and no completed sync exists yet. Deliberately not
 *   simply "is this the first sync": an upgrade and a restore both leave a known library behind, and
 *   neither may present the games it already contains as newly acquired while still stamping genuine
 *   new ones.
 * @param observedPlayAt when the play happened, as the caller knows it — Steam's newly reported
 *   last-played time for a periodic poll, or an event time supplied by a post-play caller. A caller
 *   with no event-time estimate passes null. Never derived here: see [LibraryRecency.evaluateReturn].
 */
internal fun recencyPollWrite(
    isBaseline: Boolean,
    isNewToLibrary: Boolean,
    hadPlayIncrease: Boolean,
    storedLastPlayedAt: Long?,
    mostRecentSessionEndAt: Long?,
    reportedPlayAt: Long?,
    observedPlayAt: Long?,
    now: Long,
): RecencyPollWrite = RecencyPollWrite(
    // A baseline poll stamps nothing: the library it is discovering is one the player already
    // owned, and presenting it as newly acquired is the exact failure this rule exists to prevent.
    // Existing rows are never reached at all — the insert is `INSERT OR IGNORE`.
    firstSeenAt = now.takeIf { !isBaseline && isNewToLibrary },
    // Steam-owned, so written on every poll including a baseline: a last-played time describes
    // history that already happened rather than a change, and null is a faithful "unknown".
    lastPlayedAt = reportedPlayAt,
    returnedToPlayAt = if (isBaseline || !hadPlayIncrease) {
        null
    } else {
        LibraryRecency.evaluateReturn(
            previousLastPlayedAt = storedLastPlayedAt,
            mostRecentSessionEndAt = mostRecentSessionEndAt,
            observedPlayAt = observedPlayAt,
            now = now,
        )
    },
)
internal fun isLibraryBaseline(existingGameCount: Int, lastSyncAt: Long): Boolean =
    existingGameCount == 0 && lastSyncAt <= 0L

/**
 * Whether an owned-games response may be persisted as a library snapshot.
 *
 * Steam answers a private/unreadable profile with an empty `response` envelope and no `game_count`;
 * only a present nonnegative count confirms the endpoint answered a library question. An empty list
 * is therefore a successful snapshot only when that count is explicitly zero. A positive count with
 * no games, a zero count with games present, and a negative or absent count are all contradictory
 * or unconfirmed and must leave last-good data in place. Per-game omissions are handled separately:
 * an absent game never becomes a zero reading merely because the library envelope was confirmed.
 */
internal fun shouldPersistOwnedGamesPoll(gameCount: Int?, gamesAreEmpty: Boolean): Boolean =
    isConfirmedOwnedEnvelope(gameCount, gamesAreEmpty)

/**
 * Runs one Steam poll: fetch -> diff into sessions -> persist -> recompute gamification.
 * Fully self-contained and idempotent enough to run on WorkManager's periodic schedule or
 * as an expedited "Sync now". Never discards last-good data on failure.
 */
@HiltWorker
class SteamSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val steamApi: SteamApi,
    private val settings: SettingsDataStore,
    private val credentials: CredentialsProvider,
    private val database: BacklogiumDatabase,
    private val gameDao: GameDao,
    private val hiddenGameDao: HiddenGameDao,
    private val sessionDao: SessionDao,
    private val profileDao: PlayerProfileDao,
    private val differ: SessionDiffer,
    private val gamificationUpdater: GamificationUpdater,
    private val achievementRepository: AchievementRepository,
    private val backupRepository: Lazy<ScheduledBackupGateway>,
    private val genreEnrichmentScheduler: GenreEnrichmentScheduler,
    private val reviewEnrichmentScheduler: ReviewEnrichmentScheduler,
    private val gameTags: GameTagRepository,
    private val presenceServiceStarter: PresenceServiceStarter,
    private val diagnostics: SyncRunRecorder,
    private val time: TimeProvider,
    private val syncCoordinator: SteamSyncCoordinator,
    private val accountChangeMarker: AccountChangeMarkerStore,
    private val derivedStateWrites: DerivedStateWriteCoordinator,
    private val committer: PlaytimeObservationCommitter,
    private val cloudPresencePlacementReader: CloudPresencePlacementReader,
    private val sharedGameConverter: SharedGameConverter,
    private val unknownTimeMaterializer: UnknownTimeMaterializer,
    private val recoveryDerivedFinalizer: RecoveryDerivedFinalizer,
    private val recoveryPlacementReconciler: RecoveryPlacementReconcileUseCase,
    private val earlierEstimatePlacement: EarlierEstimatePlacementUseCase,
    private val recoveryReadStatus: RecoveryReadStatusStore,
    private val achievementAdmissionScheduler: AchievementAdmissionWorkScheduler,
    private val achievementAdmissionDao: AchievementAdmissionDao,
    private val progressAlerts: com.example.backlogium.data.notifications.ProgressAlerts,
    private val operationReports: OperationReportStore = OperationReportStore(appContext),
) : CoroutineWorker(appContext, params) {

    private data class DiffPreview(
        val lastSyncAt: Long,
        val diff: SessionDiffer.DiffResult,
        val consultPlacement: Boolean,
    )

    private data class RawCommitResult(
        val arrivedAppIds: Set<Long>,
        val admittedAppIds: Set<Long>,
        val finalizationOperationId: String?,
        val creditedIncreaseAppIds: Set<Long>,
        val baselineEstablishedAppIds: Set<Long>,
        val achievementUpdated: Int,
    )

    private val trigger = inputData.getString(KEY_TRIGGER) ?: TRIGGER_PERIODIC
    private val operationSource = if (trigger == TRIGGER_PERIODIC) OperationSource.PERIODIC else OperationSource.MANUAL
    private val workId = id.toString()
    private val operationId = if (trigger == TRIGGER_MANUAL) workId else UUID.randomUUID().toString()
    private var accountGeneration: Long? = null
    private var executionId: String? = null
    private var executionStartedAt: Long? = null
    private var operationUpdated: Int? = null
    private var admittedSteamId: String? = null

    private val operationReporter = OperationReporter()
    private var operationPhase = OperationPhase.PREPARING
    private var operationCounts: OperationCounts? = null

    private suspend fun report(phase: OperationPhase, counts: OperationCounts? = null) {
        operationPhase = phase
        operationCounts = counts
        operationReporter.report(phase, counts) {
            setProgress(operationData(
                workId, accountGeneration ?: 0L, phase, counts,
                executionId = executionId, startedAt = executionStartedAt,
                attempt = runAttemptCount,
            ))
        }
    }

    override suspend fun doWork(): Result {
        val admission = syncCoordinator.withLock {
            accountChangeMarker.withAccountState {
                if (accountChangeMarker.pendingSteamId() != null) return@withAccountState null
                val generation = accountChangeMarker.generation()
                if (inputData.getLong(KEY_ACCOUNT_GENERATION, generation) != generation) {
                    return@withAccountState null
                }
                generation to credentials.currentCredentials()
            }
        } ?: return setupSkipped("An account change is still in progress. Retry when it finishes.")
        accountGeneration = admission.first
        admittedSteamId = admission.second?.steamId
        val execution = accountChangeMarker.withAccountState {
            if (accountChangeMarker.pendingSteamId() != null || accountChangeMarker.generation() != admission.first ||
                credentials.currentCredentials()?.steamId != admission.second?.steamId
            ) null else operationReports.begin(
                OperationChannel.STEAM, operationSource, workId, admission.first,
                retry = runAttemptCount > 0, attempt = runAttemptCount,
            )
        } ?: return setupSkipped("The Steam account changed before the sync could start.")
        executionId = execution.progress.id
        executionStartedAt = execution.startedAt
        return doWorkUnlocked(admission.second)
    }

    private suspend fun doWorkUnlocked(creds: CredentialsState.Configured?): Result {
        val scope = diagnostics.begin(trigger = trigger, attempt = runAttemptCount)
        var outcome = SyncOutcome.FAILED
        var error: String? = null
        var examined = 0
        var updated = 0
        var workerSteamId: String? = null
        return try {
            if (creds == null) {
                recordErrorIfAccountActive(null, "Steam not configured")
                outcome = SyncOutcome.SKIPPED_NO_CREDENTIALS
                return setupSkipped("Connect your Steam account before syncing your library.")
            }
            val apiKey = creds.apiKey
            val steamId = creds.steamId
            workerSteamId = steamId
            report(OperationPhase.PREPARING)
            val storedSteamId = profileDao.get()?.steamId?.takeIf { it.isNotBlank() }
            if (!canDiffAgainstAccount(storedSteamId, steamId)) {
                recordErrorIfAccountActive(
                    steamId,
                    "Stored library belongs to a different Steam account; confirm the account change first",
                )
                outcome = SyncOutcome.SKIPPED_ACCOUNT_MISMATCH
                return setupSkipped("The stored library belongs to a different Steam account.")
            }
            var committed: LibraryPollCommit? = null
            val recoveryReady = syncCoordinator.withLock {
                if (!isAccountActive(steamId)) {
                    false
                } else {
                    val resumeAt = time.nowMillis()
                    unknownTimeMaterializer.materializeAll(steamId, resumeAt)
                    recoveryDerivedFinalizer.resumePending(steamId, resumeAt)
                    val commits = database.libraryPollCommitDao()
                    committed = if (trigger == TRIGGER_MANUAL) {
                        commits.get(operationId, steamId)
                    } else {
                        commits.unfinalized(workId, steamId)
                    }
                    committed?.takeUnless { it.finalized }?.let { receipt ->
                        persistDerived(time.today(), settings.ruleConfigWithVersionFlow.first())
                        commits.finalize(receipt.operationId)
                    }
                    true
                }
            }
            if (!recoveryReady) {
                outcome = SyncOutcome.SKIPPED_ACCOUNT_MISMATCH
                return setupSkipped("The Steam account changed before the sync could finish.")
            }
            committed?.let { receipt ->
                if (achievementAdmissionDao.hasPendingForCommit(
                        steamId,
                        checkNotNull(accountGeneration),
                        receipt.committedAt,
                    )
                ) {
                    // Retry the durable receipt with an unconditional append; recovery alone can
                    // mistake a finishing drain for one that will observe the new admission.
                    achievementAdmissionScheduler.enqueue(steamId, checkNotNull(accountGeneration))
                }
                achievementAdmissionScheduler.recoverPending()
                examined = receipt.gameCount
                operationCounts = receipt.achievementCounts()
                operationUpdated = receipt.achievementUpdated
                updated = receipt.gameCount
                outcome = SyncOutcome.SUCCESS
                return committedResult(receipt.operationId, steamId)
            }

            // This durable worker is the independent retry path for admission rows whose producer
            // could not hand them to WorkManager.
            achievementAdmissionScheduler.recoverPending()

            // Presence first, before any library-scale work. This one request carries both the
            // running game and the profile header identity; best-effort, so a failure yields null
            // and mergePlayerIdentity below keeps the stored values.
            report(OperationPhase.FETCHING_LIBRARY)
            val summary = runCatching {
                steamApi.getPlayerSummaries(apiKey, steamId, scope = scope).response.players.firstOrNull()
            }.getOrNull()

            // The detection path for a game that started while the app was never opened: record
            // that the foreground-only start was not attempted. Deliberately ahead of
            // getOwnedGames — presence doesn't depend on the owned-games list, so neither a
            // private library nor a failure later in this run may cost the player detection.
            val owned = fetchOwnedGamesAfterPresenceDecision(
                gameDetected = !summary?.gameId.isNullOrBlank(),
                recordPresenceNotAttempted = {
                    // Presence decisions are account-owned diagnostics: the reset clears them, so
                    // an admitted old run that reaches this point after a reset must not recreate
                    // them. Revalidate under the same barrier that serializes the reset.
                    syncCoordinator.withLock {
                        if (isAccountActive(steamId)) {
                            presenceServiceStarter.recordNotAttempted(trigger = "sync")
                        }
                    }
                    Unit
                },
                fetchOwnedGames = {
                    try {
                        steamApi.getOwnedGames(apiKey, steamId, scope = scope)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        syncCoordinator.withLock {
                            if (isAccountActive(steamId)) {
                                recoveryReadStatus.unavailable(steamId, time.nowMillis())
                            }
                        }
                        throw failure
                    }
                },
            ).getOrThrow()
            val games = owned.response.games

            if (!shouldPersistOwnedGamesPoll(owned.response.gameCount, games.isEmpty())) {
                // An unconfirmed empty envelope usually means a private profile. Keep last-good
                // data; an explicit `game_count: 0` continues through persistPoll so the completed
                // empty-library baseline is durable.
                recordErrorIfAccountActive(
                    steamId,
                    "No games returned — your Steam profile may be private",
                )
                syncCoordinator.withLock {
                    if (isAccountActive(steamId)) recoveryReadStatus.unavailable(steamId, time.nowMillis())
                }
                outcome = SyncOutcome.SKIPPED_EMPTY_OWNED_GAMES
                return setupSkipped("Steam did not return a readable library. Check your profile privacy, then retry.")
            }

            // Per-game trust, applied once at the envelope boundary: positive identity, a usable
            // cumulative total, and no conflicting duplicate app rows. Rows that fail (an omitted
            // playtime field, a duplicate that disagrees) keep their stored baseline and metadata;
            // the confirmed library as a whole still syncs.
            val trustedGames = games.validatedOwnedGames()

            val steamLevel = runCatching {
                steamApi.getSteamLevel(apiKey, steamId, scope).response.playerLevel
            }.getOrDefault(profileDao.get()?.steamLevel ?: 0)

            val committedPoll = persistPoll(trustedGames, games.size, apiKey, steamId, steamLevel, summary, scope)
            if (committedPoll == null) {
                outcome = SyncOutcome.SKIPPED_ACCOUNT_MISMATCH
                return setupSkipped("The Steam account changed before the sync could finish.")
            }
            examined = games.size
            updated = games.size
            operationUpdated = committedPoll.achievementUpdated
            outcome = SyncOutcome.SUCCESS
            committedResult(operationId, steamId)
        } catch (e: CancellationException) {
            if (outcome != SyncOutcome.SUCCESS) outcome = SyncOutcome.INCOMPLETE
            throw e
        } catch (e: Exception) {
            if (e is retrofit2.HttpException && e.code() in setOf(401, 403)) {
                outcome = SyncOutcome.SKIPPED_EMPTY_OWNED_GAMES
                val reason = "Steam did not allow access to the library. Check your API key and profile privacy."
                recordErrorIfAccountActive(workerSteamId, reason)
                return setupSkipped(reason)
            }
            // Network / transient error: surface it, keep data, let WorkManager back off.
            // Guarded like every other unlocked account-owned write: an admitted old run that
            // fails after a reset completed must not stamp its error onto the new account.
            recordErrorIfAccountActive(workerSteamId, e.message ?: "Sync failed")
            error = e.message ?: "Sync failed"
            setProgress(Data.Builder().putAll(operationData(
                workId, accountGeneration ?: 0L, operationPhase, operationCounts,
                executionId = executionId, startedAt = executionStartedAt,
                attempt = runAttemptCount,
            ))
                .putString(KEY_POLL_RESULT, POLL_FAILED).putString(KEY_POLL_OPERATION, operationId).build())
            persistOperationReport(OperationStatus.RETRYING)
            Result.retry()
        } finally {
            // NonCancellable: once cancelled, a plain suspend call here would throw at its first
            // suspension point and never persist the record — the exact case the INCOMPLETE
            // outcome above exists to make visible.
            withContext(NonCancellable) {
                if (outcome == SyncOutcome.INCOMPLETE) {
                    runCatching { persistOperationReport(OperationStatus.RUNNING, interrupted = true) }
                }
                runCatching {
                    syncCoordinator.withLock {
                        if (isAccountActive(workerSteamId)) {
                            diagnostics.finish(scope, outcome, error, examined, updated)
                        }
                    }
                }
            }
        }
    }

    private suspend fun persistPoll(
        games: List<com.example.backlogium.data.remote.dto.OwnedGameDto>,
        observedGameCount: Int,
        apiKey: String,
        steamId: String,
        steamLevel: Int,
        summary: com.example.backlogium.data.remote.dto.PlayerSummaryDto?,
        scope: SyncRunRecorder.RunScope,
    ): RawCommitResult? {
        val now = time.nowMillis()
        val today = time.today()
        // Only games Steam actually reported a cumulative total for may enter the diff. An absent
        // or negative `playtime_forever` is not a reading of zero: excluding it here keeps the
        // game's stored baseline at last-good instead of flattening it, and the same filter is
        // applied to the committed observations below.
        val polls = games.mapNotNull { dto ->
            dto.validatedPlaytimeForever?.let { SessionDiffer.PollGame(dto.appid, it) }
        }
        val configAtCompute = settings.ruleConfigWithVersionFlow.first()
        val (preview, trackedByAppId, sharedGames) = syncCoordinator.withLock {
            Triple(
                readAndComputeDiff(polls, now),
                sessionDao.trackedMinutesByGame().associate { it.appId to it.minutes },
                gameDao.sharedGames(),
            )
        }
        val provisionalDiff = preview.diff
        val placementSnapshot = if (preview.consultPlacement) {
            cloudPresencePlacementReader.readOrNull(CloudReadTrigger.SYNC, preview.lastSyncAt, now)
        } else {
            null
        }
        val placement = placementSnapshot?.let {
            CloudPresencePlaytimePlacement.Input(it.intervals, it.readerIdentity)
        }

        // Achievement requests are part of fetch, never the Room commit. Their payload is merged
        // below only after the raw playtime transaction has acquired its database boundary.
        //
        // Achievement progress on a borrowed game is recorded against the player's own account, so
        // a family-shared game belongs in this scope exactly like an owned one — GetPlayerAchievements
        // keys on app id, not on ownership. Its tiering input is the playtime the app actually knows
        // (tracked session minutes), since Steam reports none — but that local figure can be zero
        // for a game played or even completed before the app ever observed it, so it is tagged
        // FAMILY_SHARED rather than trusted the way an owned game's Steam-reported total is:
        // AchievementFreshness never excludes a shared game from missing-data eligibility on the
        // strength of zero tracked minutes alone (fix-shared-game-achievement-visibility).

        val achievementScope = games.mapNotNull { dto ->
            val playtimeForever = dto.validatedPlaytimeForever ?: return@mapNotNull null
            com.example.backlogium.data.achievement.AchievementFreshness.OwnedGame(
                appId = dto.appid,
                playtimeForever = playtimeForever.toLong(),
                playtime2Weeks = (dto.validatedPlaytime2Weeks ?: 0).toLong(),
                source = com.example.backlogium.domain.GameSource.STEAM_OWNED,
            )
        } + sharedGames.map { shared ->
            com.example.backlogium.data.achievement.AchievementFreshness.OwnedGame(
                appId = shared.appId,
                playtimeForever = (trackedByAppId[shared.appId] ?: 0).toLong(),
                playtime2Weeks = 0L,
                source = com.example.backlogium.domain.GameSource.FAMILY_SHARED,
            )
        }
        val achievementFetch = achievementRepository.fetchLibraryGames(
            apiKey = apiKey,
            steamId = steamId,
            ownedGames = achievementScope,
            playtimeDeltaByAppId = provisionalDiff.playedDeltaByAppId,
            scope = scope,
            onAttempts = { if (it.total > 0) report(OperationPhase.ACHIEVEMENTS, it) },
        )
        operationCounts = operationCounts ?: OperationCounts()
        val achievementCounts = operationCounts
        report(OperationPhase.SAVING, achievementCounts)
        scope.recordTiers(
            hot = achievementFetch.selection.hot.size,
            warm = achievementFetch.selection.warm.size,
            cold = achievementFetch.selection.cold.size,
            never = achievementFetch.selection.never.size,
        )

        // The account/sync barrier spans both commits. Releasing it between raw Room persistence
        // and the durable corrective/earned stages lets another worker commit fresh play or
        // achievements first; a corrective recompute can then silently reseed marks past that
        // not-yet-finalized earned transition. Steam/network acquisition remains above and outside
        // this critical section.
        return withContext(NonCancellable) {
            syncCoordinator.withLock {
                if (!isAccountActive(steamId)) return@withLock null

                // The startup pass precedes network acquisition, so an operation can become
                // pending while this worker is fetching. Drain that journal immediately before
                // authorizing another raw observation as well; the held barrier prevents a stale
                // corrective stage from reading the new operation's inputs.
                unknownTimeMaterializer.materializeAll(steamId, now)
                recoveryDerivedFinalizer.resumePending(steamId, now)

                val rawCommit = committer.withValidatedPlacement(placement) { validatedPlacement, pruningIdentity ->
                    val lateEvidence = committer.recoveryEvidenceForReconciliation(
                        account = steamId,
                        placement = validatedPlacement,
                        activeReaderIdentity = pruningIdentity,
                        observedAt = now,
                    )
                    if (lateEvidence.isNotEmpty()) {
                        games.map { it.appid }.distinct().forEach { appId ->
                            recoveryPlacementReconciler.reconcileDelayedEvidenceWhileLocked(
                                account = steamId,
                                appId = appId,
                                evidence = lateEvidence,
                                activeReaderIdentity = pruningIdentity,
                            )
                        }
                    }
                    // After late evidence, which can supply real times, and before this poll's own
                    // sessions, which must see what these minutes already occupy.
                    earlierEstimatePlacement.placeWhileLocked(steamId)
                    accountChangeMarker.withAccountState {
                        if (!isAccountActive(steamId)) return@withAccountState null
                        RoomDatabaseTransactionScope(database, time).runDeadlineEvidence {
                            commitRawPoll(
                                games = games,
                                observedGameCount = observedGameCount,
                                steamId = steamId,
                                steamLevel = steamLevel,
                                summary = summary,
                                now = now,
                                placement = validatedPlacement,
                                pruningIdentity = pruningIdentity,
                                achievementFetch = achievementFetch,
                                ruleConfig = configAtCompute.config,
                                ruleConfigVersion = configAtCompute.version,
                                scope = scope,
                            )
                        }
                    }
                } ?: return@withLock null

                // The arrivals the commit itself stamped, carried out rather than queried again: a
                // second read would have to guess which games now carrying `firstSeenAt` this poll
                // wrote. These are separate-store writes, but remain behind the same account
                // barrier as the Room commit and finalization.
                if (rawCommit.arrivedAppIds.isNotEmpty()) {
                    runCatching { settings.setAcquiredGames(rawCommit.arrivedAppIds, now) }
                }
                // Append for admissions committed by this poll even if an older drain is just
                // finishing its empty-queue check. Recovery remains the fallback for missed wakes.
                if (rawCommit.admittedAppIds.isNotEmpty()) {
                    achievementAdmissionScheduler.enqueue(steamId, checkNotNull(accountGeneration))
                }
                achievementAdmissionScheduler.recoverPending()
                runCatching {
                    recoveryReadStatus.successfulRead(
                        account = steamId,
                        observedAt = now,
                        creditedIncreaseAppIds = rawCommit.creditedIncreaseAppIds,
                        baselineEstablishedAppIds = rawCommit.baselineEstablishedAppIds,
                    )
                }

                // Store metadata is a separately scheduled best-effort concern: never await it or
                // make an otherwise-valid owned-games poll fail because the public Store is
                // unavailable. The chains remain independent, and tags are only looked up while
                // the player has chosen a source for them.
                runCatching { genreEnrichmentScheduler.ensureEnqueued() }
                runCatching { reviewEnrichmentScheduler.ensureEnqueued() }
                runCatching { gameTags.lookUpAfterSync() }

                // Complete durable recipe pages and every journal produced by this operation
                // before another raw observation can change the inputs. The normal earned-only
                // path is persisted here too, still under the account/sync barrier.
                unknownTimeMaterializer.materializeAll(steamId, now)
                recoveryDerivedFinalizer.resumePending(steamId, now)
                if (rawCommit.finalizationOperationId == null) {
                    persistDerived(today, configAtCompute)
                }
                database.libraryPollCommitDao().finalize(operationId)

                rawCommit
            }
        }
    }

    private suspend fun isAccountActive(expectedSteamId: String?): Boolean =
        accountChangeMarker.generation() == accountGeneration && isSyncForActiveAccount(
            markerSteamId = accountChangeMarker.pendingSteamId(),
            currentSteamId = credentials.currentCredentials()?.steamId,
            expectedSteamId = expectedSteamId,
        )

    private suspend fun persistOperationReport(status: OperationStatus, interrupted: Boolean = false) {
        val generation = accountGeneration ?: return
        val id = executionId ?: return
        val startedAt = executionStartedAt ?: return
        syncCoordinator.withLock {
            accountChangeMarker.withAccountState {
                if (isAccountActive(admittedSteamId)) {
                    val report = StoredOperationReport(
                        workId, generation, startedAt,
                        OperationProgress(id, status, operationPhase, operationCounts, operationUpdated),
                        operationSource,
                        attempt = runAttemptCount,
                    )
                    if (interrupted) {
                        operationReports.saveInterrupted(OperationChannel.STEAM, report) {
                            isAccountActive(admittedSteamId)
                        }
                    } else {
                        operationReports.save(OperationChannel.STEAM, report)
                    }
                }
            }
        }
    }

    /**
     * Failure reporting outside the raw-commit transaction. The profile error column is
     * account-owned and the reset clears it, so revalidate under the coordinator barrier: an
     * admitted old run that fails after the reset must leave the new account untouched.
     */
    private suspend fun recordErrorIfAccountActive(expectedSteamId: String?, message: String) {
        syncCoordinator.withLock {
            if (isAccountActive(expectedSteamId)) {
                recordError(message)
            }
        }
    }

    private suspend fun readAndComputeDiff(
        polls: List<SessionDiffer.PollGame>,
        now: Long,
    ): DiffPreview {
        val profile = profileDao.get()
        val lastSyncAt = profile?.lastSyncAt ?: 0L
        val existingGames = gameDao.ownedGamesForDiffing().associateBy { it.appId }
        val openSessionsByAppId = sessionDao.getAllOpenSessions().associateBy { it.appId }
        val diff = diffAgainst(polls, existingGames, openSessionsByAppId, lastSyncAt, now)
        return DiffPreview(
            lastSyncAt = lastSyncAt,
            diff = diff,
            consultPlacement = committer.shouldConsultPeriodicPlacement(
                polls, lastSyncAt, now, diff.playedDeltaByAppId.isNotEmpty(),
            ),
        )
    }

    /**
     * The only raw-write boundary. Every baseline read used here is intentionally fresh.
     *
     * Returns the app ids this poll stamped as arrivals, so the acquisition announcement is driven
     * by what the commit actually wrote.
     */
    private suspend fun commitRawPoll(
        games: List<com.example.backlogium.data.remote.dto.OwnedGameDto>,
        observedGameCount: Int,
        steamId: String,
        steamLevel: Int,
        summary: com.example.backlogium.data.remote.dto.PlayerSummaryDto?,
        now: Long,
        placement: CloudPresencePlaytimePlacement.Input?,
        pruningIdentity: CloudReaderIdentity?,
        achievementFetch: AchievementLibraryFetch,
        ruleConfig: com.example.backlogium.gamification.RuleConfig,
        ruleConfigVersion: Long,
        scope: SyncRunRecorder.RunScope,
    ): RawCommitResult {
        val profileBefore = profileDao.get()
        // Admit the identity in this same raw transaction before any account-scoped baseline
        // writes. The outer credential/account fence still owns admission; rollback is atomic.
        if (profileBefore == null) profileDao.insertIfMissing()
        val identityBeforeCommit = profileDao.get() ?: PlayerProfile()
        val admittedIdentity = mergePlayerIdentity(
            summary,
            PlayerIdentity(identityBeforeCommit.personaName, identityBeforeCommit.avatarUrl,
                identityBeforeCommit.storeRegion),
        )
        profileDao.updateSteamIdentity(
            steamId = steamId, steamLevel = steamLevel,
            personaName = admittedIdentity.personaName, avatarUrl = admittedIdentity.avatarUrl,
            storeRegion = admittedIdentity.storeRegion,
        )
        val gameIdsBeforeCommit = gameDao.allAppIds().toSet()
        // A shared game the player has since bought converts before the diff reads its baseline,
        // so the poll that first reports it as owned already sees the fresh baseline and produces
        // no session from a lifetime total that was earned while borrowing.
        sharedGameConverter.convertNewlyOwned(games, now)
        // Only games Steam reports playtime for are diffed. The partition between the two session
        // mechanisms is this query, not a check inside either mechanism.
        val existingGames = gameDao.ownedGamesForDiffing().associateBy { it.appId }
        val lastSyncAt = profileBefore?.lastSyncAt ?: 0L
        // The recency baseline is "tracking has not begun", which is a different question from the
        // session differ's playtime baseline (also keyed on `lastSyncAt`).
        //
        // An empty stored library is a baseline only when no successful sync has committed yet.
        // Once an empty poll commits, `lastSyncAt` makes that known-empty result durable and a later
        // acquisition is genuine. A non-empty stored library is always known, keeping upgrade and
        // restore behavior unchanged: existing app ids are never arrivals, while an app id missing
        // from a restore is a genuine acquisition and is announced even when restored `lastSyncAt`
        // is zero.
        val isLibraryBaseline = isLibraryBaseline(
            existingGameCount = existingGames.size,
            lastSyncAt = lastSyncAt,
        )
        // Read before `applySessionActions`, deliberately. Both of this poll's own writes — the
        // session it is about to open or extend, and the `lastPlayedAt` it is about to overwrite —
        // destroy the only evidence that the play it observed followed a dormant period. Reading
        // either afterwards would compare the new play against itself.
        val sessionInstantBefore = sessionDao.latestSessionInstantByGame()
            .associate { it.appId to it.at }
        val committed = committer.commit(
            observed = games.mapNotNull { dto ->
                // Same trust filter as the diff preview in persistPoll: a game whose cumulative
                // field Steam omitted or malformed is left at last-good, never committed as a zero.
                val playtimeForever = dto.validatedPlaytimeForever ?: return@mapNotNull null
                PlaytimeObservationCommitter.ObservedGame(
                    appId = dto.appid,
                    name = dto.name,
                    iconUrl = SteamIconMapper.iconUrl(dto.appid, dto.imgIconUrl),
                    playtimeForever = playtimeForever,
                    // An absent recent-window field is genuine "not played recently" (zero); a
                    // negative one is malformed and keeps the stored recent-play metadata instead.
                    playtime2Weeks = dto.validatedPlaytime2Weeks
                        ?: existingGames[dto.appid]?.playtime2Weeks
                        ?: 0,
                )
            },
            observedPlayAt = now,
            syncedAt = now,
            placement = placement,
            pruningIdentity = pruningIdentity,
            expectedAccount = steamId,
            ruleConfig = ruleConfig,
            ruleConfigVersion = ruleConfigVersion,
            earnedAchievements = achievementRepository.freshUnlockSnapshots(achievementFetch.refreshes),
        )
        committed.clockRollbacks.forEach { scope.recordClockRollback() }

        val arrivedAppIds = mutableSetOf<Long>()
        val admissionAppIds = mutableSetOf<Long>()
        // Recency is only stamped for games whose cumulative reading was trusted above: a game
        // Steam reported nothing usable for was never committed, so stamping an arrival or recency
        // on it would announce a row that does not exist and could never be diffed.
        games.forEach { dto ->
            if (dto.validatedPlaytimeForever == null) return@forEach
            val reportedPlayAt = dto.lastPlayedAtMillis
            val recency = recencyPollWrite(
                isBaseline = isLibraryBaseline,
                isNewToLibrary = dto.appid !in existingGames,
                hadPlayIncrease = (committed.playedDeltaByAppId[dto.appid] ?: 0) > 0,
                storedLastPlayedAt = existingGames[dto.appid]?.lastPlayedAt,
                mostRecentSessionEndAt = sessionInstantBefore[dto.appid],
                reportedPlayAt = reportedPlayAt,
                // This is a periodic poll. If Steam omitted its event timestamp, do not turn the
                // observation instant into a fabricated return or a badge-window start.
                observedPlayAt = reportedPlayAt,
                now = now,
            )
            if (recency.firstSeenAt != null) {
                arrivedAppIds += dto.appid
                if (!isLibraryBaseline && dto.appid !in gameIdsBeforeCommit) admissionAppIds += dto.appid
            }
            gameDao.updateRecencyFields(
                appId = dto.appid,
                firstSeenAt = recency.firstSeenAt,
                lastPlayedAt = recency.lastPlayedAt,
                returnedToPlayAt = recency.returnedToPlayAt,
            )
        }

        // Daily progress for this poll's actions is credited inside the committer above
        // (PlaytimeObservationCommitter), which excludes hidden games there — crediting here as
        // well would count every hidden and visible minute twice.
        if (profileBefore == null) profileDao.insertIfMissing()
        val currentProfile = profileDao.get() ?: PlayerProfile()
        val identity = mergePlayerIdentity(
            summary,
            PlayerIdentity(
                currentProfile.personaName,
                currentProfile.avatarUrl,
                currentProfile.storeRegion,
            ),
        )
        profileDao.updateSteamIdentity(
            steamId = steamId,
            steamLevel = steamLevel,
            personaName = identity.personaName,
            avatarUrl = identity.avatarUrl,
            storeRegion = identity.storeRegion,
        )
        profileDao.updateSyncStatus(lastSyncAt = now, lastSyncError = null)

        if (admissionAppIds.isNotEmpty()) {
            database.achievementAdmissionDao().insertAll(admissionAppIds.map { appId ->
                AchievementAdmissionWork(
                    steamId = steamId,
                    accountGeneration = checkNotNull(accountGeneration),
                    appId = appId,
                    admittedAt = now,
                )
            })
        }

        admissionAppIds.forEach { appId ->
            progressAlerts.admission(steamId, checkNotNull(accountGeneration), appId,
                gameDao.getById(appId)?.name ?: "App $appId", shared = false)
        }

        // This is the only achievement write path for an inline poll, and it is deliberately
        // called while the same transaction still owns the raw commit.
        val achievementUpdated = achievementRepository.applyRefreshesCountingChanges(achievementFetch.refreshes)
        database.libraryPollCommitDao().insert(
            LibraryPollCommit(
                operationId = operationId,
                workId = workId,
                steamId = steamId,
                committedAt = now,
                gameCount = observedGameCount,
                accountGeneration = accountGeneration,
                executionId = executionId,
                executionStartedAt = executionStartedAt,
                achievementProcessed = operationCounts?.processed,
                achievementTotal = operationCounts?.total,
                achievementSkipped = operationCounts?.skipped,
                achievementFailed = operationCounts?.failed,
                achievementUpdated = achievementUpdated,
            ),
        )

        return RawCommitResult(
            arrivedAppIds = arrivedAppIds,
            admittedAppIds = admissionAppIds,
            finalizationOperationId = committed.finalizationOperationId,
            creditedIncreaseAppIds = committed.playedDeltaByAppId
                .filterValues { it > 0 }
                .keys,
            baselineEstablishedAppIds = committed.baselineEstablishedAppIds,
            achievementUpdated = achievementUpdated,
        )
    }

    private fun diffAgainst(
        polls: List<SessionDiffer.PollGame>,
        existingGames: Map<Long, com.example.backlogium.data.local.entity.Game>,
        openSessionsByAppId: Map<Long, com.example.backlogium.data.local.entity.Session>,
        lastSyncAt: Long,
        now: Long,
    ): SessionDiffer.DiffResult {
        val priorStates = existingGames.mapValues { (appId, game) ->
            val open = openSessionsByAppId[appId]
            SessionDiffer.GameDiffState(
                lastPlaytime = game.lastPlaytime,
                openSession = open?.let {
                    SessionDiffer.OpenSession(
                        startAt = it.startAt,
                        minutes = it.minutes,
                        lastIncreaseAt = it.endAt ?: it.startAt,
                    )
                },
            )
        }
        return if (lastSyncAt == 0L) {
            differ.baseline(polls)
        } else {
            differ.diff(
                polls = polls,
                priorStates = priorStates,
                now = now,
                previousPollAt = lastSyncAt,
            )
        }
    }

    private suspend fun persistDerived(
        today: java.time.LocalDate,
        initialConfig: com.example.backlogium.domain.VersionedRuleConfig,
    ) {
        persistVersionChecked(
            initial = initialConfig,
            readCurrent = { settings.ruleConfigWithVersionFlow.first() },
            compute = { config -> gamificationUpdater.compute(today, config) },
            persist = { result, version ->
                gamificationUpdater.persist(result, RecomputeSource.SYNC, version)
            },
            coordinator = derivedStateWrites,
        )
    }

    private suspend fun recordError(message: String) {
        profileDao.insertIfMissing()
        profileDao.updateLastSyncError(message)
    }

    private suspend fun setupSkipped(reason: String): Result {
        persistOperationReport(OperationStatus.FAILED)
        return Result.success(Data.Builder().putAll(operationData(
            workId, accountGeneration ?: 0L, operationPhase, operationCounts,
            failed = true, executionId = executionId, startedAt = executionStartedAt,
            attempt = runAttemptCount,
        )).putAll(workDataOf(
                KEY_SETUP_FAILURE to reason,
                KEY_POLL_RESULT to POLL_NOT_PERFORMED,
                KEY_POLL_OPERATION to operationId,
            )).build())
    }

    private suspend fun committedResult(committedOperationId: String, steamId: String): Result {
        val partial = (operationCounts?.failed ?: 0) > 0
        persistOperationReport(if (partial) OperationStatus.PARTIAL else OperationStatus.SUCCEEDED)
        try {
            backupRepository.get().afterSuccessfulSync(steamId) { isAccountActive(steamId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The poll is already durable. Backup storage reports its own outcome.
        }
        return Result.success(Data.Builder().putAll(operationData(
            workId, accountGeneration ?: 0L, operationPhase, operationCounts,
            updated = operationUpdated, executionId = executionId, startedAt = executionStartedAt,
            attempt = runAttemptCount,
            partial = partial,
        )).putString(KEY_POLL_RESULT, POLL_COMMITTED)
            .putString(KEY_POLL_OPERATION, committedOperationId).build())
    }

    companion object {
        internal const val KEY_ACCOUNT_GENERATION = "account_generation"
        const val KEY_SETUP_FAILURE = "setup_failure"
        const val KEY_POLL_RESULT = "poll_result"
        const val KEY_POLL_OPERATION = "poll_operation"
        const val POLL_COMMITTED = "committed"
        const val POLL_NOT_PERFORMED = "not_performed"
        const val POLL_FAILED = "failed"
        const val UNIQUE_PERIODIC_NAME = "steam_sync_periodic"
        const val ONE_TIME_NAME = "steam_sync_now"
        /** Input key carrying the scheduler trigger; retries never overwrite it. */
        const val KEY_TRIGGER = "trigger"
        const val TRIGGER_PERIODIC = "periodic"
        const val TRIGGER_MANUAL = "manual"
    }
}

/** A stored playtime baseline is usable only for the same configured Steam account. */
internal fun canDiffAgainstAccount(storedSteamId: String?, pollSteamId: String): Boolean =
    storedSteamId.isNullOrBlank() || storedSteamId == pollSteamId

/**
 * Whether an admitted sync for [expectedSteamId] may still commit account-owned writes.
 *
 * The durable marker being clear proves no reset is in flight, and the current credentials still
 * naming the admitted account proves no reset has completed since admission. Both halves are
 * required: the marker alone is already clear again once a reset finishes, and the credentials
 * alone still name the old account while a reset waits on the process lock.
 */
internal fun isSyncForActiveAccount(
    markerSteamId: String?,
    currentSteamId: String?,
    expectedSteamId: String?,
): Boolean = markerSteamId == null && currentSteamId == expectedSteamId

private fun LibraryPollCommit.achievementCounts(): OperationCounts? = achievementTotal?.let { total ->
    OperationCounts(
        processed = achievementProcessed ?: 0,
        total = total,
        skipped = achievementSkipped ?: 0,
        failed = achievementFailed ?: 0,
    )
}
