package com.example.backlogium.data.backup

import com.example.backlogium.data.local.dao.AchievementDao
import com.example.backlogium.data.local.dao.CollectionDao
import com.example.backlogium.data.local.dao.DeadlineArchiveDao
import com.example.backlogium.data.repo.deadlineIdentity
import com.example.backlogium.data.repo.toDomain
import com.example.backlogium.data.repo.toRow
import com.example.backlogium.data.local.dao.ExcludedSharedGameDao
import com.example.backlogium.data.local.dao.DailyProgressDao
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.GameAchievementSyncDao
import com.example.backlogium.data.local.dao.GamePreferenceDao
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.local.entity.GamePreference
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.ExcludedSharedGame
import com.example.backlogium.data.local.entity.CollectionMember
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameAchievementSync
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDataOrigin
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.RecoveredSharedPlayState
import com.example.backlogium.data.local.entity.TimingInformedSteamPlayState
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionTimeBasis
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.RecomputeSource
import com.example.backlogium.domain.DailyProgressBackfillUseCase
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.UnknownTimeMaterializer
import com.example.backlogium.work.SteamSyncCoordinator
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.defaultSort
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.JevAnswer
import com.example.backlogium.data.repo.JevAnswerCodec
import com.example.backlogium.data.repo.TAG_REFRESH_MILLIS
import com.example.backlogium.gamification.RuleConfig
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Merges an imported/restored [BackupFile] into the local database (design.md decision 2):
 * natural-key upsert per data type, never a blind table replace, never an additive sum.
 * Aggregates (`totalXp`, `level`, `currentStreak`) are always recomputed from the merged raw
 * data afterward via [GamificationUpdater] — this engine never writes them directly from the
 * file. `longestStreak` is protected as the max of the stored, imported, and recomputed values.
 *
 * Used by both a manually imported file and a restored automatic snapshot — there is only one
 * merge code path (tasks.md 2.3, design.md decision 4).
 *
 * The raw-data writes below run inside one [transaction] (auditfix-backup-integrity design.md
 * decision 2): every table commits together, or none does. The gamification recompute runs
 * strictly after that transaction commits, never inside it — [GamificationUpdater.persist]
 * suspends on `DataStore` and owns a non-reentrant coordinator, and nesting either inside a Room
 * transaction risks deadlock. [PlayerProfileDao.markPendingImportRecompute] is written as the
 * transaction's last step so a crash between the merge commit and the recompute is detected on
 * the next launch rather than left as a silent stale-aggregate state.
 */
@Singleton
class BackupMergeEngine @Inject constructor(
    private val gameDao: GameDao,
    private val sessionDao: SessionDao,
    private val dailyProgressDao: DailyProgressDao,
    private val hltbDataDao: HltbDataDao,
    private val achievementDao: AchievementDao,
    private val gameAchievementSyncDao: GameAchievementSyncDao,
    private val playerProfileDao: PlayerProfileDao,
    private val collectionDao: CollectionDao,
    private val excludedSharedGameDao: ExcludedSharedGameDao,
    private val hiddenGameDao: HiddenGameDao,
    private val gamificationUpdater: GamificationUpdater,
    private val time: TimeProvider,
    private val derivedStateWrites: DerivedStateWriteCoordinator = DerivedStateWriteCoordinator(),
    private val transaction: DatabaseTransactionScope = PassThroughTransactionScope,
    private val gamePreferenceDao: GamePreferenceDao,
    /**
     * The recovery graph's read/write seam (recover-missed-playtime, design.md Decision 10).
     * Defaulted to the no-op store so a test that does not exercise recovery stays constructible;
     * production binds [DaoRecoveryBackupStore].
     */
    private val recoveryStore: RecoveryBackupStore = NoopRecoveryBackupStore,
    /**
     * Resolves the configured SteamID64 for the recovery merge, mirroring the export mapper's
     * account resolution. Nullable so a plain JVM test can omit it; production injects the bound
     * [com.example.backlogium.data.repo.CredentialsProvider].
     */
    private val credentials: CredentialsProvider? = null,
    /** Serializes raw merge with Steam/account-reset commits; the Room transaction remains authority. */
    private val syncCoordinator: SteamSyncCoordinator = SteamSyncCoordinator(),
    /** Canonical daily raw projection after recovery-aware restore; optional for unrelated JVM tests. */
    private val dailyProgressBackfill: DailyProgressBackfillUseCase? = null,
    /** Drains bounded compact-recipe slices before restored derived state is recomputed. */
    private val unknownTimeMaterializer: UnknownTimeMaterializer? = null,
    private val deadlineArchiveDao: DeadlineArchiveDao? = null,
    private val gameTagCacheDao: GameTagCacheDao? = null,
) {
    /**
     * [config] is the app's currently active [RuleConfig] — never the file's own `ruleConfig`,
     * which is export-time-only (see [BackupFile.ruleConfig]'s doc). Passed in rather than read
     * internally so this engine stays a plain, JVM-testable class, mirroring [GamificationUpdater].
     */
    suspend fun merge(file: BackupFile, config: RuleConfig, configVersion: Long = 0L): RecoveryMergeSummary =
        syncCoordinator.withLock {
            derivedStateWrites.withLock {
                mergeContents(file, config, configVersion)
            }
        }

    /** Called by [BackupRepository] while it owns the shared rule/write coordinator. */
    internal suspend fun mergeWithLockHeld(
        file: BackupFile,
        config: RuleConfig,
        configVersion: Long,
    ): RecoveryMergeSummary {
        val summary = mergeRawWithLockHeld(file)
        recomputeAfterMerge(file, config, configVersion)
        return summary
    }

    /**
     * The atomic raw-data unit alone, without the gamification recompute. Called by
     * [BackupRepository] inside [LiveStatusRepository.mutateHiddenSetAndReconcile] so the
     * authoritative hidden-set replacement commits while holding the visibility ordering —
     * otherwise an older live projection holding that ordering could emit a stale visible state
     * after the restore's hidden row lands. Must be called with the derived-state coordinator
     * already held, and must not be followed by anything inside the visibility ordering except
     * the reconciliation that [mutateHiddenSetAndReconcile] performs: the recompute below stays
     * outside it (see [recomputeAfterMerge]).
     */
    internal suspend fun mergeRawWithLockHeld(file: BackupFile): RecoveryMergeSummary {
        require(BackupValidator.preferenceProblems(file).isEmpty()) { "Invalid game preferences" }
        require(deadlineArchiveProblems(file).isEmpty()) { "Invalid deadline archive or collection identity" }
        val importedLongestStreak = file.playerProfile.longestStreak
        val importedBackfilled = file.playerProfile.playtimeBackfilled

        val activeAccount = credentials?.currentCredentials()?.steamId?.takeIf { it.isNotBlank() }
            ?: playerProfileDao.get()?.steamId?.takeIf { it.isNotBlank() }

        // Every raw-data write commits as one unit (design.md decision 2). No suspension besides
        // these DAO calls happens in here — no settings, no file access, nothing that hops
        // threads — so the transaction cannot deadlock or be left holding a connection open.
        val sessionIdByKey = mutableMapOf<RecoverySessionKey, Long>()
        var plan: RecoveryMergePlan? = null
        transaction.runDeadlineEvidence {
            val incomingArchives = file.deadlineArchives.orEmpty()
            val localArchives = if (incomingArchives.isNotEmpty() || file.collections.isNotEmpty()) {
                deadlineArchiveDao?.archives().orEmpty().map { it.toDomain() }.associateBy { it.identity }
            } else emptyMap()
            incomingArchives.forEach { archive ->
                val stored = localArchives[archive.identity]
                if (stored != null && stored != archive) throw BackupDeadlineConflict(stored.name)
            }
            val localCollections = if (file.collections.isNotEmpty() || incomingArchives.isNotEmpty()) {
                collectionDao.getAll().associateBy { it.deadlineIdentity() }
            } else emptyMap()
            incomingArchives.forEach { archive ->
                if (archive.identity !in localArchives) requireNotNull(deadlineArchiveDao).insert(archive.toRow())
                localCollections[archive.identity]?.let { collectionDao.delete(it.id) }
            }
            // Snapshot local recovery only after the raw Room transaction begins. A concurrent
            // Steam commit is serialized by Room and this prevents planning against a stale graph
            // captured before that commit.
            val localRecovery = activeAccount?.let { recoveryStore.read(it) }
            // Portable session tombstones (a retired synthetic's natural key) suppress the same
            // synthetic coming back from an older backup; they travel in the journal's free JSON.
            val tombstonedSessions = sessionTombstones(file.recovery?.replacements.orEmpty()) +
                sessionTombstones(localRecovery?.replacements.orEmpty())
            file.gamePreferences?.forEach { incoming ->
                val prior = gamePreferenceDao.get(incoming.appId) ?: GamePreference(incoming.appId, false)
                gamePreferenceDao.upsert(prior.copy(
                    isFavorite = incoming.isFavorite,
                    artworkVariant = if (incoming.artwork != null) incoming.artwork.variant else prior.artworkVariant,
                ))
            }
            file.excludedSharedGames.forEach { mergeExcludedSharedGame(it) }
            // Games first: Session/Achievement/HltbData all carry a FOREIGN KEY on games.appId, so
            // a fresh-install restore (no games synced yet) needs the skeleton row to exist first.
            file.games.forEach { mergeGame(it) }
            file.sessions.forEach { mergeSession(it, tombstonedSessions, sessionIdByKey) }
            // The recovery graph commits inside the same transaction as every other raw write, so
            // an interrupted version 3 import rolls observations, contribution revisions,
            // placements and replacements back together (backup-restore "Interrupted import").
            val recoveryPlan = mergeRecoveryPlan(file.recovery, localRecovery, activeAccount)
            recoveryStore.apply(recoveryPlan, time.nowMillis(), linkedSessionIds(recoveryPlan, sessionIdByKey))
            // Keep the legacy detector pair honest: Game.lastPlaytime follows the authoritative
            // recovery high-water so the next Steam read cannot re-credit imported quantity.
            syncGamesWithObservations(recoveryPlan)
            plan = recoveryPlan

            file.dailyProgress.forEach { mergeDailyProgress(it) }
            file.hltbData.forEach { mergeHltbData(it) }
            file.achievements.forEach { mergeAchievement(it) }
            // Another account's backup is no exception: Jev judged the games and not the player.
            file.jevAnswers.forEach { mergeJevAnswer(it) }
            // These observations belong to the source account; a warned cross-account merge must
            // not relabel them as evidence about the configured player.
            if (activeAccount != null && file.identity.steamId64 == activeAccount) {
                file.achievementCompletions.forEach { mergeAchievementCompletion(it.appId, it.completedAt) }
            }
            val remappedCollections = mutableMapOf<Long, Long?>()
            file.collections.forEach { collection ->
                val identity = collection.deadlineIdentity()
                remappedCollections[collection.id] = if (identity in localArchives) {
                    null
                } else mergeCollection(collection, localCollections[identity])
            }
            file.collectionMembers.forEach { member ->
                require(remappedCollections.containsKey(member.collectionId)) { "Missing backup collection" }
                remappedCollections[member.collectionId]?.let { mergeCollectionMember(member, it) }
            }
            // Applied before the recompute below, so the restored XP already excludes the games the
            // file records as hidden rather than briefly counting them and then correcting.
            mergeHiddenGames(file.hiddenGames)
            // A restore can add games or show hidden ones again. The next sync would ask Jev about them
            // and spend money that the player never confirmed. Holding them in this transaction leaves no
            // moment in which that could happen, even if the app is closed right after it. They are held
            // whichever source is chosen, because the player can choose Jev while this is running. With
            // another source the hold has no effect, and choosing Jev later ends it.
            gameTagCacheDao?.holdDueForJev(time.nowMillis() - TAG_REFRESH_MILLIS)

            // A fresh install may not yet have admitted the credential SteamID into the singleton
            // profile. The raw backup sections have already passed the receiving-account warning
            // policy; admit only when the profile has no identity, never overwrite a different
            // nonblank local identity here.
            val beforeProfile = playerProfileDao.get()
            if (beforeProfile == null) playerProfileDao.insertIfMissing()
            val profileAfterEnsure = playerProfileDao.get()
            if (activeAccount != null && profileAfterEnsure?.steamId.isNullOrBlank()) {
                val profile = profileAfterEnsure ?: com.example.backlogium.data.local.entity.PlayerProfile()
                playerProfileDao.updateSteamIdentity(
                    steamId = activeAccount,
                    steamLevel = profile.steamLevel,
                    personaName = profile.personaName,
                    avatarUrl = profile.avatarUrl,
                    storeRegion = profile.storeRegion,
                )
            }

            // The incoming daily rows are a snapshot from one side of the merge. Re-project the
            // canonical merged activity before commit so a recovered union share does not inherit a
            // stale/partial rollup from either backup. Compact recipe tails are drained after the
            // raw transaction, before the gamification compute below.
            dailyProgressBackfill?.computeCorrections(activeAccount).orEmpty().forEach { correction ->
                dailyProgressDao.ensureDate(correction.date)
                dailyProgressDao.setMinutes(
                    date = correction.date,
                    minutesPlayed = correction.correctedMinutes,
                    goalMinutesPlayed = correction.correctedGoalMinutes,
                )
            }

            // playtimeBackfilled is a historical fact ("has this account ever backfilled"), not a
            // derivation — folded in like longestStreak, as a one-way OR rather than a replace, so
            // an import can never un-flag an import that already happened locally.
            val storedProfile = playerProfileDao.get()
            if (storedProfile == null) playerProfileDao.insertIfMissing()
            if (importedBackfilled && storedProfile?.playtimeBackfilled != true) {
                playerProfileDao.updatePlaytimeBackfilled(true)
            }

            // Also a historical fact, and durable here rather than only in the recompute below:
            // the recompute cannot reconstruct a record the current rules no longer produce, so
            // a crash before it runs would otherwise lose the imported high-water mark for good.
            playerProfileDao.raiseLongestStreak(importedLongestStreak)

            // Last write in the transaction: commits atomically with the merged data, so a crash
            // before the recompute below is detectable on the next launch
            // (PendingImportRecomputeUseCase) instead of leaving aggregates silently stale.
            playerProfileDao.markPendingImportRecompute()
        }
        return requireNotNull(plan).toSummary()
    }

    /**
     * The post-commit recompute for a restore. Must be called with the derived-state coordinator
     * already held, strictly after [mergeRawWithLockHeld] commits and strictly outside the
     * visibility ordering — persist() suspends on DataStore and owns a non-reentrant coordinator
     * that neither a Room transaction nor the live-state mutex may wrap (design.md decision 2).
     */
    internal suspend fun recomputeAfterMerge(
        file: BackupFile,
        config: RuleConfig,
        configVersion: Long,
    ) {
        val importedLongestStreak = file.playerProfile.longestStreak
        val recoveryAccount = credentials?.currentCredentials()?.steamId?.takeIf { it.isNotBlank() }
            ?: playerProfileDao.get()?.steamId?.takeIf { it.isNotBlank() }
        if (recoveryAccount != null) {
            unknownTimeMaterializer?.materializeAll(recoveryAccount, time.nowMillis())
        }
        // Outside the transaction by construction: persist() suspends on DataStore and owns a
        // coordinator that a Room transaction must never wrap (design.md decision 2).
        val result = gamificationUpdater.compute(time.today(), config)
        gamificationUpdater.persist(
            result.copy(longestStreak = maxOf(result.longestStreak, importedLongestStreak)),
            RecomputeSource.RESTORE,
            configVersion,
        )
    }

    private suspend fun mergeContents(
        file: BackupFile,
        config: RuleConfig,
        configVersion: Long,
    ): RecoveryMergeSummary {
        val summary = mergeRawWithLockHeld(file)
        recomputeAfterMerge(file, config, configVersion)
        return summary
    }

    /** Pure planning + in-transaction application of the recovery section (design.md Decision 10). */
    private suspend fun mergeRecoveryPlan(
        imported: BackupRecovery?,
        local: BackupRecovery?,
        activeAccount: String?,
    ): RecoveryMergePlan {
        val plan = RecoveryBackupMergePlanner.plan(local, imported, activeAccount)
        check(plan.contributions.all { conserve(it) }) {
            "a merge plan must not commit a non-conserving contribution graph"
        }
        return plan
    }

    private fun conserve(graph: RecoveryContributionGraph): Boolean {
        return recoveryGraphConserves(graph)
    }

    /**
     * Resolves every plan timed share's portable session key to the session row this import
     * inserted/upserted, falling back to a locally existing session with the same natural key. A
     * share with no resolvable portable host remains a detached timed share on its frozen credited
     * date; it is still the same funded quantity, not an additional allocation.
     */
    private suspend fun linkedSessionIds(
        plan: RecoveryMergePlan,
        sessionIdByKey: MutableMap<RecoverySessionKey, Long>,
    ): Map<RecoverySessionKey, Long> {
        plan.contributions.flatMap { it.timedPlacements }.forEach { placement ->
            val key = placement.sessionKey() ?: return@forEach
            if (key !in sessionIdByKey) {
                sessionDao.findByNaturalKey(key.appId, key.startAt ?: return@forEach, key.endAt)
                    ?.let { sessionIdByKey[key] = it.id }
            }
        }
        return sessionIdByKey
    }

    /** Game.lastPlaytime follows the adopted recovery high-water so the legacy diff pair stays coherent. */
    private suspend fun syncGamesWithObservations(plan: RecoveryMergePlan) {
        plan.observations.forEach { observation ->
            val game = gameDao.getById(observation.appId) ?: return@forEach
            gameDao.updateSteamFields(
                appId = game.appId,
                name = game.name,
                iconUrl = game.iconUrl,
                playtimeForever = game.playtimeForever,
                playtime2Weeks = game.playtime2Weeks,
                lastPlaytime = observation.highWaterMinutes
                    .coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                lastSyncedAt = observation.lastObservationAt?.iso8601ToEpochMilli() ?: time.nowMillis(),
                lastPlayedAt = game.lastPlayedAt,
                returnedToPlayAt = game.returnedToPlayAt,
            )
        }
    }

    private fun sessionTombstones(replacements: List<BackupReplacement>): Set<RecoverySessionKey> {
        val keys = replacements.flatMap {
            RecoveryBackupSessionTombstones.decode(it.payloadJson) +
                RecoveryBackupSessionTombstones.decode(it.replacedRecipeJson)
        }
        return keys.mapNotNull { key ->
            val startAt = key.startAt?.iso8601ToEpochMilli() ?: return@mapNotNull null
            RecoverySessionKey(key.appId, startAt, key.endAt?.iso8601ToEpochMilli())
        }.toSet()
    }

    private fun BackupTimedPlacement.sessionKey(): RecoverySessionKey? {
        val startAt = sessionStartAt?.iso8601ToEpochMilli() ?: return null
        val endAt = sessionEndAt?.iso8601ToEpochMilli()
        return RecoverySessionKey(appId, startAt, endAt)
    }

    private fun RecoveryMergePlan.toSummary() = RecoveryMergeSummary(
        conflicts = conflicts,
        warnings = warnings,
        importedObservations = observations.size,
        importedContributions = contributions.size,
    )

    /**
     * Restore one game's app-owned state.
     *
     * **The insert path must not stamp an arrival**, and this is the sharpest edge in the recency
     * work: the natural implementation of "insert a game that isn't there" is exactly the thing
     * that must not happen here, because a restore of 300 games is not 300 acquisitions. What the
     * row carries is whatever the *backup* recorded — a value, or an explicit absence — and nothing
     * this method has access to could stand in for one.
     *
     * It likewise runs no dormancy evaluation. Restoring play history is not observing play, so
     * there is no observation to evaluate and no return to record. Nor can it produce an
     * acquisition announcement: that state is a poll's, and this engine has no dependency through
     * which to reach it — structural rather than remembered.
     */
    private suspend fun mergeGame(backupGame: BackupGame) {
        val existing = gameDao.getById(backupGame.appId)
        if (existing == null) {
            // Minimal skeleton row: the rest of the game's Steam-fetchable fields (icon,
            // playtime, ...) are re-populated by the next sync, not by this restore.
            val resolvedSource = backupGame.source.toGameSource(GameSource.STEAM_OWNED)
            gameDao.upsert(
                Game(
                    appId = backupGame.appId,
                    name = backupGame.name,
                    iconUrl = "",
                    playtimeForever = 0,
                    playtime2Weeks = 0,
                    lastPlaytime = 0,
                    isGoal = backupGame.isGoal,
                    backfillMinutes = backupGame.backfillMinutes,
                    source = resolvedSource,
                    firstSeenAt = backupGame.firstSeenAt?.iso8601ToEpochMilli(),
                    lastPlayedAt = backupGame.lastPlayedAt?.iso8601ToEpochMilli(),
                    returnedToPlayAt = backupGame.returnedToPlayAt?.iso8601ToEpochMilli(),
                    // Preflight owns the range check, so this path assumes validity and
                    // re-derives nothing. An owned result still forces 0: the manual estimate
                    // is only ever meaningful for FAMILY_SHARED.
                    manualSharedMinutes = if (resolvedSource == GameSource.STEAM_OWNED) {
                        0
                    } else {
                        backupGame.manualSharedMinutes ?: 0
                    },
                ),
            )
        } else {
            val targetSource = backupGame.source?.toGameSource(existing.source) ?: existing.source
            if (targetSource == GameSource.STEAM_OWNED) {
                // Source-aware restore: the manual estimate is only ever meaningful for
                // FAMILY_SHARED, so an owned result must carry 0. This cannot go through
                // setManualSharedMinutes below -- its SQL is guarded to shared rows and
                // would no-op after the source flip, leaving a stale estimate that
                // GamificationUpdater would sum into XP. Fold the flip and the clear
                // into one atomic upsert instead.
                if (existing.source != GameSource.STEAM_OWNED || existing.manualSharedMinutes != 0) {
                    gameDao.upsert(
                        existing.copy(
                            source = GameSource.STEAM_OWNED,
                            manualSharedMinutes = 0,
                        ),
                    )
                }
            } else {
                backupGame.source?.let { source ->
                    gameDao.upsert(existing.copy(source = source.toGameSource(existing.source)))
                }
                // Null means an older backup predates this field, same as source/recency above -- the
                // locally set estimate is left alone rather than zeroed by a backup that has no
                // opinion on it. The range check lives in preflight alone, so a carried value
                // is applied as-is here.
                backupGame.manualSharedMinutes
                    ?.let { gameDao.setManualSharedMinutes(backupGame.appId, it) }
            }
            gameDao.setGoalFlag(backupGame.appId, backupGame.isGoal)
            gameDao.setBackfillMinutes(backupGame.appId, backupGame.backfillMinutes)
            gameDao.setRecencyFromBackup(
                appId = backupGame.appId,
                firstSeenAt = backupGame.firstSeenAt?.iso8601ToEpochMilli(),
                lastPlayedAt = backupGame.lastPlayedAt?.iso8601ToEpochMilli(),
                returnedToPlayAt = backupGame.returnedToPlayAt?.iso8601ToEpochMilli(),
            )
        }
    }

    private suspend fun mergeExcludedSharedGame(row: BackupExcludedSharedGame) {
        excludedSharedGameDao.upsert(
            ExcludedSharedGame(
                appId = row.appId,
                name = row.name,
                excludedAt = row.excludedAt.iso8601ToEpochMilli(),
            ),
        )
    }

    private suspend fun mergeSession(
        backupSession: BackupSession,
        tombstonedSessions: Set<RecoverySessionKey>,
        sessionIdByKey: MutableMap<RecoverySessionKey, Long>,
    ) {
        val startAt = backupSession.startAt.iso8601ToEpochMilli()
        val endAt = backupSession.endAt?.iso8601ToEpochMilli()
        val key = RecoverySessionKey(backupSession.appId, startAt, endAt)
        if (key in tombstonedSessions) {
            // This synthetic session's row was retired by a recovery replacement. Re-creating it
            // next to the upgraded placement would resurrect the old full-width record (double
            // XP); it stays suppressed on both insert and update.
            return
        }
        val existing = sessionDao.findByNaturalKey(backupSession.appId, startAt, endAt)
        val recovered = backupSession.cloudContribution?.recoveredSharedPlay?.name
            ?.let(RecoveredSharedPlayState::valueOf)
        val timing = backupSession.cloudContribution?.timingInformedSteamPlay?.name
            ?.let(TimingInformedSteamPlayState::valueOf)
        val id = if (existing != null) {
            sessionDao.update(existing.copy(
                minutes = backupSession.minutes,
                recoveredSharedPlay = recovered ?: existing.recoveredSharedPlay,
                timingInformedSteamPlay = timing ?: existing.timingInformedSteamPlay,
            ))
            existing.id
        } else {
            sessionDao.insert(
                Session(
                    appId = backupSession.appId,
                    startAt = startAt,
                    endAt = endAt,
                    minutes = backupSession.minutes,
                    // A merged session is, by construction, a completed historical record —
                    // never the one currently-open session a live sync is still extending.
                    open = false,
                    recoveredSharedPlay = recovered
                        ?: RecoveredSharedPlayState.UNKNOWN,
                    timingInformedSteamPlay = timing
                        ?: TimingInformedSteamPlayState.UNKNOWN,
                ),
            )
        }
        sessionIdByKey[key] = id
    }

    private suspend fun mergeDailyProgress(backupDay: BackupDailyProgress) {
        dailyProgressDao.upsert(
            DailyProgress(
                date = backupDay.date,
                minutesPlayed = backupDay.minutesPlayed,
                goalMinutesPlayed = backupDay.goalMinutesPlayed,
                // Recomputed unconditionally right after the merge — see GamificationUpdater —
                // so whatever is written here is immediately superseded if it disagrees.
                questMet = backupDay.questMet,
            ),
        )
    }

    private suspend fun mergeHltbData(backupHltb: BackupHltbData) {
        hltbDataDao.upsert(
            HltbData(
                appId = backupHltb.appId,
                hltbId = backupHltb.hltbId,
                mainStoryMinutes = backupHltb.mainStoryMinutes,
                mainExtraMinutes = backupHltb.mainExtraMinutes,
                completionistMinutes = backupHltb.completionistMinutes,
                allStylesMinutes = backupHltb.allStylesMinutes,
                fetchedAt = backupHltb.fetchedAt,
                // Audited against tasks.md 3.6: forward-compatible tolerance for an enum name the
                // preflight validator does not check (2.2's categories are dates, timestamps,
                // appIds, references, and ranges — never enum-name spelling), so this stays a
                // fallback rather than a preflight bug surfacing.
                matchStatus = runCatching { HltbMatchStatus.valueOf(backupHltb.matchStatus) }
                    .getOrDefault(HltbMatchStatus.UNMATCHED),
                candidatesJson = null,
                origin = runCatching { HltbDataOrigin.valueOf(backupHltb.origin) }
                    .getOrDefault(HltbDataOrigin.AUTOMATIC),
            ),
        )
    }

    /**
     * Rarity-snapshot rule (backup-restore spec, "Achievement rarity snapshot is protected during
     * import"): once frozen locally, a snapshot is retained unless the import carries its own
     * snapshot for the same achievement that wins under [importedWins] — the earlier unlock is by
     * definition nearer the true first unlock, and comparing timestamps rather than trusting
     * whichever side merges first is what makes import order not matter.
     */
    private suspend fun mergeAchievement(backupAchievement: BackupAchievement) {
        val existing = achievementDao.getOne(backupAchievement.appId, backupAchievement.apiName)
        val importedUnlockedAt = backupAchievement.unlockedAt?.iso8601ToEpochMilli()

        if (existing?.snapshotPercent != null) {
            // Nothing to compare against without an imported snapshot of its own: the local
            // freeze stands untouched.
            val importedSnapshot = backupAchievement.snapshotPercent ?: return
            if (!importedWins(importedUnlockedAt, importedSnapshot, existing)) return
        }

        // Carry the stored row forward rather than rebuilding it: `description`, `hidden`, and
        // especially `retired` have no representation in the backup format, and defaulting them
        // would resurrect a retired achievement into the unlocked/XP queries (which filter on
        // `retired = 0`) until a reconciliation pass happened to repair it.
        val merged = existing?.copy(
            displayName = backupAchievement.displayName ?: existing.displayName,
            unlocked = true,
            unlockedAt = importedUnlockedAt,
            snapshotPercent = backupAchievement.snapshotPercent,
        ) ?: Achievement(
            appId = backupAchievement.appId,
            apiName = backupAchievement.apiName,
            displayName = backupAchievement.displayName,
            iconUrl = null,
            unlocked = true,
            unlockedAt = importedUnlockedAt,
            globalPercent = null,
            snapshotPercent = backupAchievement.snapshotPercent,
            fetchedAt = time.nowMillis(),
        )
        achievementDao.upsertAll(listOf(merged))
    }

    /** The later answer wins, and a tie keeps this phone's. */
    private suspend fun mergeJevAnswer(incoming: BackupJevAnswer) {
        val dao = requireNotNull(gameTagCacheDao)
        val answeredAt = incoming.answeredAt.iso8601ToEpochMilli()
        val existingAt = dao.find(TagSource.JEV.key, incoming.appId)?.answeredAt
        if (existingAt != null && existingAt >= answeredAt) return
        val answer = JevAnswer(incoming.model, incoming.questionListVersion, incoming.probabilities)
        dao.saveAnswer(TagSource.JEV.key, incoming.appId, JevAnswerCodec.encode(answer), answeredAt)
    }

    /** Retain the earliest supported first-observation date; absent evidence never clears it. */
    private suspend fun mergeAchievementCompletion(appId: Long, completedAt: String) {
        val importedAt = completedAt.iso8601ToEpochMilli()
        val existing = gameAchievementSyncDao.get(appId)
        val retainedAt = existing?.completedAt?.let { minOf(it, importedAt) } ?: importedAt
        if (existing?.completedAt == retainedAt) return
        gameAchievementSyncDao.upsert(
            existing?.copy(completedAt = retainedAt) ?: GameAchievementSync(
                appId = appId,
                playerStateFetchedAt = null,
                schemaFetchedAt = null,
                hasAchievements = null,
                checkedAt = 0L,
                completedAt = retainedAt,
            ),
        )
    }

    /**
     * Whether an imported snapshot displaces the locally frozen one.
     *
     * Primary rule is the earlier unlock. Equal unlock timestamps are a real case, not a
     * degenerate one — two devices can observe the same Steam `unlockedAt` yet freeze different
     * percentages, because each captures rarity when *it* first sees the unlock.
     *
     * The tie is broken on the lower percentage as a **canonical choice, not as evidence of which
     * observation came first**: global rarity is a ratio, so it can fall as the player population
     * grows even while more players unlock the achievement, and the two timestamps here are equal
     * by definition. What matters is that the rule is total and deterministic — that is what makes
     * the merge order-independent, which is the whole reason for earlier-unlock-wins.
     */
    private fun importedWins(
        importedUnlockedAt: Long?,
        importedSnapshot: Double,
        existing: Achievement,
    ): Boolean {
        val existingSnapshot = existing.snapshotPercent ?: return true
        // An import with no unlock time carries no evidence of being earlier.
        if (importedUnlockedAt == null) return false
        val existingUnlockedAt = existing.unlockedAt ?: return true
        return when {
            importedUnlockedAt < existingUnlockedAt -> true
            importedUnlockedAt > existingUnlockedAt -> false
            else -> importedSnapshot < existingSnapshot
        }
    }

    private suspend fun mergeCollection(backupCollection: BackupCollection, existing: Collection?): Long {
        val mode = runCatching { CollectionMode.valueOf(backupCollection.mode) }
            .getOrDefault(CollectionMode.BASIC)
        val sort = runCatching { CollectionSort.valueOf(backupCollection.sort) }
            .getOrNull()
            ?.takeUnless { it == CollectionSort.UNAVAILABLE }
            ?: mode.defaultSort()
        val accent = CollectionAccent.parse(backupCollection.accent)
        val timeBasis = runCatching { CollectionTimeBasis.valueOf(backupCollection.timeBasis) }
            .getOrDefault(CollectionTimeBasis.COMPLETIONIST)
        val displayOrder = backupCollection.displayOrder
            ?: existing?.displayOrder
            ?: (collectionDao.getAll().maxOfOrNull { it.displayOrder }?.plus(1) ?: 0)
        val availableId = existing?.id ?: backupCollection.id.takeIf { collectionDao.getById(it) == null }
        val collection = Collection(
            id = availableId ?: 0L,
            name = backupCollection.name,
            mode = mode,
            sort = sort,
            targetDate = backupCollection.targetDate,
            accent = accent,
            timeBasis = timeBasis,
            createdAt = backupCollection.createdAt,
            description = backupCollection.description,
            displayOrder = displayOrder,
            deadlineZone = if (mode == CollectionMode.DEADLINE_GOAL) {
                backupCollection.deadlineZone ?: existing?.deadlineZone ?: time.zone().id
            } else null,
            originId = backupCollection.deadlineIdentity().originId.takeUnless { it == availableId },
        )
        if (availableId == null) return collectionDao.insert(collection)
        collectionDao.upsert(collection)
        return availableId
    }

    /**
     * Replace, not union: the backup's hidden set is authoritative, so restoring a backup taken
     * before anything was hidden leaves nothing hidden (hidden-games spec, "Restore from a backup
     * with none hidden" → "no game is hidden"). The clear-and-insert runs inside the same
     * transaction as every other raw-data write, so a crash between the two cannot leave a
     * half-merged hidden set.
     */
    private suspend fun mergeHiddenGames(hidden: List<BackupHiddenGame>) {
        hiddenGameDao.deleteAll()
        if (hidden.isEmpty()) return
        val rows = hidden.map {
            HiddenGame(
                appId = it.appId,
                hiddenAt = it.hiddenAt.iso8601ToEpochMilli(),
                fromBulkAction = it.fromBulkAction,
            )
        }
        hiddenGameDao.upsertAll(rows)
    }

    private suspend fun mergeCollectionMember(backupMember: BackupCollectionMember, collectionId: Long) {
        collectionDao.upsertMember(
            CollectionMember(
                collectionId = collectionId,
                appId = backupMember.appId,
                orderIndex = backupMember.orderIndex,
                done = backupMember.done,
            ),
        )
    }
}

/** Overflow-safe conservation guard shared by merge planning/application tests. */
internal fun recoveryGraphConserves(graph: RecoveryContributionGraph): Boolean {
    val authorized = graph.contribution.authorizedMinutes
    return try {
        val timed = graph.timedPlacements.fold(0L) { total, row -> Math.addExact(total, row.minutes) }
        val allocated = if (graph.recipe != null && !graph.recipe.pending) {
            Math.addExact(
                Math.multiplyExact(graph.recipe.quotient ?: 0L, graph.recipe.eligibleCount.toLong()),
                graph.recipe.remainderCount ?: 0L,
            )
        } else {
            graph.unknownAllocations.fold(0L) { total, row -> Math.addExact(total, row.minutes) }
        }
        Math.addExact(timed, allocated) == authorized
    } catch (_: ArithmeticException) {
        false
    }
}
private fun String?.toGameSource(fallback: GameSource): GameSource =
    this?.let { runCatching { GameSource.valueOf(it) }.getOrDefault(fallback) } ?: fallback
