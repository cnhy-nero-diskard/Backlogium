package com.example.backlogium.domain

import com.example.backlogium.data.local.dao.AchievementCounts
import com.example.backlogium.data.local.dao.AchievementDao
import com.example.backlogium.data.local.dao.AchievementRarity
import com.example.backlogium.data.local.dao.AchievementUnlock
import com.example.backlogium.data.local.dao.DailyProgressDao
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.GameSessionCounts
import com.example.backlogium.data.local.dao.GameSessionInstant
import com.example.backlogium.data.local.dao.GameTrackedMinutes
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDataOrigin
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.RecoveredSharedPlayState
import com.example.backlogium.data.local.entity.TimingInformedSteamPlayState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * In-memory DAO stand-ins shared by the tests that drive [GamificationUpdater] — directly, or
 * through [UpdateRuleConfigUseCase]. Each implements only the surface the updater exercises;
 * the rest returns empty. The two stores the updater writes to count their upserts, so a
 * "computes without persisting" claim can be asserted rather than inferred.
 */

internal class FakeSessionDao(private val sessions: List<Session>) : SessionDao {
    override suspend fun insert(session: Session): Long = 0L
    override suspend fun insertOpenSessionIfAbsent(session: Session): Long = -1L
    override suspend fun tryOpenSession(
        appId: Long, startAt: Long, endAt: Long?, minutes: Int,
        recoveredSharedPlay: RecoveredSharedPlayState,
        timingInformedSteamPlay: TimingInformedSteamPlayState,
    ): Long = 0L
    override suspend fun update(session: Session) = Unit
    override suspend fun updateUnlessConflictingOpenSession(session: Session): Int =
        if (sessions.any { it.id == session.id }) 1 else 0
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun getOpenSession(appId: Long): Session? = null
    override suspend fun getAllOpenSessions(): List<Session> = emptyList()
    override fun observeSince(cutoff: Long): Flow<List<Session>> =
        flowOf(sessions.filter { it.startAt >= cutoff })

    override fun observeBetween(startInclusive: Long, endExclusive: Long): Flow<List<Session>> =
        flowOf(sessions.filter { it.startAt >= startInclusive && it.startAt < endExclusive })

    override fun observeOverlapping(startInclusive: Long, endExclusive: Long): Flow<List<Session>> =
        flowOf(sessions.filter { it.startAt < endExclusive && (it.endAt == null || it.endAt > startInclusive) })

    override fun observeClosedSince(cutoff: Long): Flow<List<Session>> =
        flowOf(sessions.filter { it.startAt >= cutoff && !it.open })
    override fun observeAllOpenSessions(): Flow<List<Session>> = flowOf(sessions.filter { it.open })
    override suspend fun getAll(): List<Session> = sessions
    override suspend fun sessionsForGame(appId: Long): List<Session> = sessions.filter { it.appId == appId }
    override suspend fun closedSessionsBefore(appId: Long, cutoff: Long): List<Session> = emptyList()
    override suspend fun timedPlacementsForClosedSessionsBefore(
        appId: Long,
        cutoff: Long,
    ): List<com.example.backlogium.data.local.entity.TimedContributionPlacement> = emptyList()
    override suspend fun sessionsByIds(sessionIds: List<Long>): List<Session> =
        sessions.filter { it.id in sessionIds.toSet() }
    override suspend fun sessionsBetweenSnapshot(startInclusive: Long, endExclusive: Long): List<Session> =
        sessions.filter { it.startAt >= startInclusive && it.startAt < endExclusive }
    override suspend fun closedSessionsSinceSnapshot(cutoff: Long): List<Session> =
        sessions.filter { it.startAt >= cutoff && !it.open }
    override suspend fun allOpenSessionsSnapshot(): List<Session> = sessions.filter { it.open }
    override suspend fun deleteAll() = Unit
    override fun observeEarliestSessionStart(): Flow<Long?> = flowOf(sessions.minOfOrNull { it.startAt })
    override fun observeEarliestVisibleSessionStart(): Flow<Long?> = flowOf(sessions.minOfOrNull { it.startAt })
    override suspend fun earliestVisibleSessionStartSnapshot(): Long? = sessions.minOfOrNull { it.startAt }
    override fun observeEarliestPositiveSessionStart(): Flow<Long?> =
        flowOf(sessions.filter { it.minutes > 0 }.minOfOrNull { it.startAt })
    override suspend fun earliestPositiveSessionStartSnapshot(): Long? =
        sessions.filter { it.minutes > 0 }.minOfOrNull { it.startAt }
    override fun observeFirstSessionStartByGame(): Flow<List<GameSessionInstant>> = flowOf(
        sessions.groupBy { it.appId }.map { (appId, rows) -> GameSessionInstant(appId, rows.minOf { it.startAt }) },
    )
    override suspend fun latestSessionInstantByGame(): List<GameSessionInstant> =
        sessions.groupBy { it.appId }.map { (appId, rows) -> GameSessionInstant(appId, rows.maxOf { it.endAt ?: it.startAt }) }
    override fun observeLatestMeaningfulSessionInstantByGame(fromInclusive: Long, throughInclusive: Long): Flow<List<GameSessionInstant>> = flowOf(
        sessions.filter { it.minutes > 0 && (it.endAt ?: it.startAt) in fromInclusive..throughInclusive }
            .groupBy { it.appId }.map { (appId, sessions) ->
            GameSessionInstant(appId, sessions.maxOf { it.endAt ?: it.startAt })
        },
    )

    override fun observeLatestSessionInstantByGame(): Flow<List<GameSessionInstant>> = flowOf(
        sessions.groupBy { it.appId }.map { (appId, rows) -> GameSessionInstant(appId, rows.maxOf { it.endAt ?: it.startAt }) },
    )
    override suspend fun findByNaturalKey(appId: Long, startAt: Long, endAt: Long?): Session? =
        sessions.firstOrNull { it.appId == appId && it.startAt == startAt && it.endAt == endAt }

    override suspend fun trackedMinutesByGame(): List<GameTrackedMinutes> =
        sessions.groupBy { it.appId }
            .map { (appId, group) -> GameTrackedMinutes(appId, group.sumOf { it.minutes }) }

    override fun observeTrackedMinutesByGame(): Flow<List<GameTrackedMinutes>> = flowOf(
        sessions.groupBy { it.appId }
            .map { (appId, group) -> GameTrackedMinutes(appId, group.sumOf { it.minutes }) },
    )

    override fun observeMinutesByGameSince(cutoff: Long): Flow<List<GameTrackedMinutes>> = flowOf(
        sessions.filter { it.startAt >= cutoff }
            .groupBy { it.appId }
            .map { (appId, group) -> GameTrackedMinutes(appId, group.sumOf { it.minutes }) },
    )

    override fun observeMinutesByGameBetween(
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<GameTrackedMinutes>> = flowOf(
        sessions.filter { it.startAt >= startInclusive && it.startAt < endExclusive }
            .groupBy { it.appId }
            .map { (appId, group) -> GameTrackedMinutes(appId, group.sumOf { it.minutes }) },
    )

    override fun observeSessionCountsByGame(): Flow<List<GameSessionCounts>> = flowOf(
        sessions.groupBy { it.appId }
            .map { (appId, group) -> GameSessionCounts(appId, group.size) },
    )

    override fun observeActiveRecoveryAllocations(): Flow<List<com.example.backlogium.data.local.entity.UnknownTimeAllocation>> =
        flowOf(emptyList())
    override suspend fun activeRecoveryAllocationsSnapshot(): List<com.example.backlogium.data.local.entity.UnknownTimeAllocation> =
        emptyList()
    override fun observeActiveRecoveryTimedPlacements(): Flow<List<com.example.backlogium.data.local.entity.TimedContributionPlacement>> =
        flowOf(emptyList())
    override suspend fun activeRecoveryTimedPlacementsSnapshot(): List<com.example.backlogium.data.local.entity.TimedContributionPlacement> =
        emptyList()
    override fun observeRecoveryProjectionInvalidation(): Flow<Long> = flowOf(0L)
    override fun observeAnalyticsSnapshotInvalidation(): Flow<Long> = flowOf(0L)
    override suspend fun positiveSessionBoundariesBefore(beforeMillis: Long): List<com.example.backlogium.data.local.dao.GameActivityInstants> = emptyList()
    override suspend fun positiveFrozenBoundariesBefore(beforeDate: String): List<com.example.backlogium.data.local.dao.GameActivityDates> = emptyList()
    override suspend fun hiddenAppIdsSnapshot(): List<Long> = emptyList()
    override fun observeActiveRecoveryRecipes(): Flow<List<com.example.backlogium.data.local.entity.UnknownTimeAllocationRecipe>> =
        flowOf(emptyList())
    override fun observeActiveRecoveryContributions(): Flow<List<com.example.backlogium.data.local.entity.PlaytimeContribution>> =
        flowOf(emptyList())
    override fun observeDatedAllocationsBetween(fromDate: String, toDateExclusive: String): Flow<List<com.example.backlogium.data.local.entity.UnknownTimeAllocation>> =
        flowOf(emptyList())
    override suspend fun datedAllocationsBetweenSnapshot(
        fromDate: String,
        toDateExclusive: String,
    ): List<com.example.backlogium.data.local.entity.UnknownTimeAllocation> = emptyList()
    override fun observeTimedPlacementsByDate(fromDate: String, toDateExclusive: String): Flow<List<com.example.backlogium.data.local.entity.TimedContributionPlacement>> =
        flowOf(emptyList())
    override suspend fun timedPlacementsByDateSnapshot(
        fromDate: String,
        toDateExclusive: String,
    ): List<com.example.backlogium.data.local.entity.TimedContributionPlacement> = emptyList()
    override fun observeHostSessionsForDates(fromDate: String, toDateExclusive: String): Flow<List<Session>> =
        flowOf(emptyList())
    override suspend fun hostSessionsForDatesSnapshot(fromDate: String, toDateExclusive: String): List<Session> =
        emptyList()
    override fun observeActiveTimedPlacementsForSessions(sessionIds: List<Long>): Flow<List<com.example.backlogium.data.local.entity.TimedContributionPlacement>> =
        flowOf(emptyList())
    override suspend fun activeTimedPlacementsForSessionsSnapshot(
        sessionIds: List<Long>,
    ): List<com.example.backlogium.data.local.entity.TimedContributionPlacement> = emptyList()
    override fun observeEarliestDatedAllocationDate(): Flow<String?> = flowOf(null)
    override suspend fun earliestDatedAllocationDateSnapshot(): String? = null
    override fun observeEarliestTimedShareDate(): Flow<String?> = flowOf(null)
    override suspend fun earliestTimedShareDateSnapshot(): String? = null
    override suspend fun activeRecoveryRecipesSnapshot(): List<com.example.backlogium.data.local.entity.UnknownTimeAllocationRecipe> =
        emptyList()
    override suspend fun activeRecoveryContributionsSnapshot(): List<com.example.backlogium.data.local.entity.PlaytimeContribution> =
        emptyList()
}

/**
 * HLTB stand-in. With no configured rows every lookup returns null, exercising the engine's
 * flat-rate fallback; [completionistByAppId] supplies a resolved completionist length for
 * specific games so the diminishing-returns taper can be exercised.
 */
internal class FakeHltbDataDao(
    private val completionistByAppId: Map<Long, Int> = emptyMap(),
    /** Rows visible only through the cache-over-dataset read, never through [getAll]/[getByAppId]. */
    private val datasetOnlyCompletionistByAppId: Map<Long, Int> = emptyMap(),
) : HltbDataDao {
    var getByAppIdCalls = 0
        private set
    var getAllCalls = 0
        private set

    override suspend fun upsert(data: HltbData) = Unit
    override suspend fun upsertAll(data: List<HltbData>) = Unit
    override suspend fun deleteDatasetRows() = Unit
    override suspend fun getByAppId(appId: Long): HltbData? {
        getByAppIdCalls++
        return completionistByAppId[appId]?.let { minutes -> hltbRow(appId, minutes) }
    }

    override fun observeAll(): Flow<List<HltbData>> = flowOf(cacheRows())
    override suspend fun getAll(): List<HltbData> = cacheRows()

    override fun observeAllWithDataset(): Flow<List<HltbData>> = flowOf(withDatasetRows())
    override suspend fun getAllWithDataset(): List<HltbData> {
        getAllCalls++
        return withDatasetRows()
    }

    override fun observeNeedsReview(): Flow<List<HltbData>> = flowOf(emptyList())
    override fun observeMatchCenter(): Flow<List<HltbData>> = flowOf(emptyList())
    override suspend fun getMatchCenter(): List<HltbData> = emptyList()
    override suspend fun markNeedsReviewWithBroaderCandidates(appId: Long, candidatesJson: String): Int = 0
    override suspend fun resolveMatchIfUnchanged(
        appId: Long,
        expectedMatchStatus: HltbMatchStatus,
        expectedFetchedAt: Long,
        expectedCandidatesJson: String?,
        hltbId: Long,
        mainStoryMinutes: Int?,
        mainExtraMinutes: Int?,
        completionistMinutes: Int?,
        allStylesMinutes: Int?,
    ): Int = 0

    private fun cacheRows(): List<HltbData> =
        completionistByAppId.map { (appId, minutes) -> hltbRow(appId, minutes) }

    private fun withDatasetRows(): List<HltbData> =
        cacheRows() + datasetOnlyCompletionistByAppId
            .filterKeys { it !in completionistByAppId }
            .map { (appId, minutes) -> hltbRow(appId, minutes, origin = HltbDataOrigin.DATASET) }

    private fun hltbRow(appId: Long, minutes: Int, origin: HltbDataOrigin = HltbDataOrigin.AUTOMATIC) =
        HltbData(
            appId = appId,
            completionistMinutes = minutes,
            fetchedAt = 0L,
            matchStatus = HltbMatchStatus.RESOLVED,
            origin = origin,
        )
}

/** Seeded game store; only [getAll] is exercised by the updater. */
internal class FakeGameDao(games: List<Game>) : GameDao {
    private val store = games.associateBy { it.appId }.toMutableMap()

    override suspend fun upsertAll(games: List<Game>) {
        games.forEach { store[it.appId] = it }
    }

    override suspend fun upsert(game: Game) {
        store[game.appId] = game
    }

    override suspend fun insertSteamGameIfMissing(appId: Long, name: String, iconUrl: String, playtimeForever: Int, playtime2Weeks: Int, lastPlaytime: Int, lastSyncedAt: Long, firstSeenAt: Long?, lastPlayedAt: Long?) {
        store.putIfAbsent(appId, Game(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, lastSyncedAt = lastSyncedAt, firstSeenAt = firstSeenAt, lastPlayedAt = lastPlayedAt))
    }

    override suspend fun updateSteamFields(appId: Long, name: String, iconUrl: String, playtimeForever: Int, playtime2Weeks: Int, lastPlaytime: Int, lastSyncedAt: Long, lastPlayedAt: Long?, returnedToPlayAt: Long?) {
        store[appId]?.let { store[appId] = it.copy(name = name, iconUrl = iconUrl, playtimeForever = playtimeForever, playtime2Weeks = playtime2Weeks, lastPlaytime = lastPlaytime, lastSyncedAt = lastSyncedAt, lastPlayedAt = lastPlayedAt ?: it.lastPlayedAt, returnedToPlayAt = returnedToPlayAt ?: it.returnedToPlayAt) }
    }

    override suspend fun updateRecencyFields(appId: Long, firstSeenAt: Long?, lastPlayedAt: Long?, returnedToPlayAt: Long?) {
        store[appId]?.let {
            store[appId] = it.copy(
                firstSeenAt = it.firstSeenAt ?: firstSeenAt,
                lastPlayedAt = lastPlayedAt,
                returnedToPlayAt = returnedToPlayAt ?: it.returnedToPlayAt,
            )
        }
    }

    override fun observeLibrary(): Flow<List<Game>> = flowOf(store.values.toList())
    override fun observeCachedLibraryCounts() = error("not used")
    override fun observeAllGames(): Flow<List<Game>> = flowOf(store.values.toList())
    override fun observeGoalGames(): Flow<List<Game>> = flowOf(emptyList())
    override fun observeBacklog(): Flow<List<Game>> = flowOf(emptyList())
    override suspend fun allAppIds(): List<Long> = store.keys.toList()
    override fun observeAppIds(): Flow<List<Long>> = flowOf(store.keys.toList())
    override suspend fun getAll(): List<Game> = store.values.toList()
    override suspend fun getById(appId: Long): Game? = store[appId]
    override suspend fun setGoal(appId: Long, isGoal: Boolean, targetMinutes: Int?) {
        store[appId]?.let { store[appId] = it.copy(isGoal = isGoal, targetMinutes = targetMinutes) }
    }

    override suspend fun setGoalFlag(appId: Long, isGoal: Boolean) {
        store[appId]?.let { store[appId] = it.copy(isGoal = isGoal) }
    }
    override suspend fun count(): Int = store.size
    override suspend fun deleteAll() = store.clear()
    override suspend fun setBackfillMinutes(appId: Long, minutes: Int) {
        store[appId]?.let { store[appId] = it.copy(backfillMinutes = minutes) }
    }
    override suspend fun decrementImportedBalanceIfEnough(appId: Long, minutes: Int): Int {
        val game = store[appId]?.takeIf { it.source == GameSource.STEAM_OWNED } ?: return 0
        if (minutes <= 0 || game.backfillMinutes < minutes) return 0
        store[appId] = game.copy(backfillMinutes = game.backfillMinutes - minutes)
        return 1
    }
    override suspend fun restoreImportedBalanceDelta(appId: Long, minutes: Int): Int {
        val game = store[appId]?.takeIf { it.source == GameSource.STEAM_OWNED } ?: return 0
        if (minutes <= 0 || game.backfillMinutes > Int.MAX_VALUE - minutes) return 0
        store[appId] = game.copy(backfillMinutes = game.backfillMinutes + minutes)
        return 1
    }
    override suspend fun setRecencyFromBackup(appId: Long, firstSeenAt: Long?, lastPlayedAt: Long?, returnedToPlayAt: Long?) {
        store[appId]?.let { store[appId] = it.copy(firstSeenAt = firstSeenAt ?: it.firstSeenAt, lastPlayedAt = lastPlayedAt ?: it.lastPlayedAt, returnedToPlayAt = returnedToPlayAt ?: it.returnedToPlayAt) }
    }

    override suspend fun insertSharedGameIfMissing(appId: Long, name: String, iconUrl: String, admittedAt: Long): Long {
        val prior = store.putIfAbsent(
            appId,
            Game(appId, name, iconUrl, 0, 0, 0, lastSyncedAt = admittedAt, source = GameSource.FAMILY_SHARED),
        )
        return if (prior == null) 1L else -1L
    }

    override suspend fun ownedGamesForDiffing(): List<Game> =
        store.values.filter { it.source == GameSource.STEAM_OWNED }

    override suspend fun sharedGames(): List<Game> =
        store.values.filter { it.source == GameSource.FAMILY_SHARED }

    override suspend fun convertSharedToOwned(appId: Long, playtimeForever: Int, playtime2Weeks: Int, convertedAt: Long): Int {
        val existing = store[appId]?.takeIf { it.source == GameSource.FAMILY_SHARED } ?: return 0
        // Mirror GameDao.convertSharedToOwned: fold the credited manual estimate into backfill
        // (always 0 while shared) so XP credit survives, clamped to Int.MAX_VALUE in 64-bit.
        val preservedBackfill = (existing.backfillMinutes.toLong() + existing.manualSharedMinutes.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        store[appId] = existing.copy(
            source = GameSource.STEAM_OWNED,
            playtimeForever = playtimeForever,
            playtime2Weeks = playtime2Weeks,
            lastPlaytime = playtimeForever,
            backfillMinutes = preservedBackfill,
            manualSharedMinutes = 0,
            lastSyncedAt = convertedAt,
        )
        return 1
    }

    override suspend fun deleteSharedGame(appId: Long): Int =
        if (store[appId]?.source == GameSource.FAMILY_SHARED) {
            store.remove(appId)
            1
        } else {
            0
        }

    override suspend fun setManualSharedMinutes(appId: Long, minutes: Int) {
        store[appId]?.takeIf { it.source == GameSource.FAMILY_SHARED }?.let {
            store[appId] = it.copy(manualSharedMinutes = minutes)
        }
    }
}

internal class FakeDailyProgressDao(
    initial: List<DailyProgress>,
    private val beforeGetAllOrdered: (suspend () -> Unit)? = null,
) : DailyProgressDao {
    private val store = linkedMapOf<String, DailyProgress>()

    /** Counts writes, so `compute()` can be asserted to make none. */
    var upsertCount = 0
        private set

    var questUpdateCount = 0
        private set

    init {
        initial.forEach { store[it.date] = it }
    }

    override suspend fun upsert(day: DailyProgress) {
        upsertCount++
        store[day.date] = day
    }

    override suspend fun ensureDate(date: String) {
        store.putIfAbsent(date, DailyProgress(date))
    }

    override suspend fun addMinutes(date: String, minutesPlayed: Int, goalMinutesPlayed: Int) {
        val day = store[date] ?: DailyProgress(date)
        store[date] = day.copy(minutesPlayed = day.minutesPlayed + minutesPlayed, goalMinutesPlayed = day.goalMinutesPlayed + goalMinutesPlayed)
    }

    override suspend fun setMinutes(date: String, minutesPlayed: Int, goalMinutesPlayed: Int) {
        val day = store[date] ?: DailyProgress(date)
        store[date] = day.copy(minutesPlayed = minutesPlayed, goalMinutesPlayed = goalMinutesPlayed)
    }

    override suspend fun applyMinutesDelta(date: String, minutesDelta: Int, goalDelta: Int) {
        val day = store[date] ?: DailyProgress(date)
        store[date] = day.copy(
            minutesPlayed = day.minutesPlayed + minutesDelta,
            goalMinutesPlayed = day.goalMinutesPlayed + goalDelta,
        )
    }

    override suspend fun updateQuestMet(date: String, questMet: Boolean) {
        questUpdateCount++
        val day = store[date] ?: DailyProgress(date)
        store[date] = day.copy(questMet = questMet)
    }

    override suspend fun getByDate(date: String): DailyProgress? = store[date]
    override fun observeAll(): Flow<List<DailyProgress>> =
        flowOf(store.values.sortedByDescending { it.date })

    override suspend fun getAllOrdered(): List<DailyProgress> {
        val snapshot = store.values.sortedBy { it.date }
        beforeGetAllOrdered?.invoke()
        return snapshot
    }

    override suspend fun deleteAll() = store.clear()
    override suspend fun deleteByDate(date: String) { store.remove(date) }
}

/**
 * Profile store backed by a [MutableStateFlow], so [observe] reflects writes that land *after* a
 * consumer subscribed — the difference between a test that can observe an in-flight transition and
 * one that silently sees a stale snapshot forever.
 */
internal class FakePlayerProfileDao(initial: PlayerProfile? = null) : PlayerProfileDao {
    private val state = MutableStateFlow(initial)

    /** Counts writes, so `compute()` can be asserted to make none. */
    var upsertCount = 0
        private set

    override suspend fun upsert(profile: PlayerProfile) {
        upsertCount++
        state.value = profile
    }

    override suspend fun insertIfMissing() {
        if (state.value == null) state.value = PlayerProfile()
    }

    override fun observe(): Flow<PlayerProfile?> = state.asStateFlow()
    override fun observeSteamLibraryStats() = flowOf(null)
    override suspend fun get(): PlayerProfile? = state.value
    override suspend fun resetForAccountChange(steamId: String) {
        state.value = (state.value ?: PlayerProfile()).copy(steamId = steamId)
    }

    override suspend fun updateSyncStatus(lastSyncAt: Long, lastSyncError: String?) {
        state.value = (state.value ?: PlayerProfile()).copy(lastSyncAt = maxOf(state.value?.lastSyncAt ?: 0L, lastSyncAt), lastSyncError = lastSyncError)
    }

    override suspend fun updateSteamIdentity(steamId: String, steamLevel: Int, personaName: String?, avatarUrl: String?, storeRegion: String?) {
        state.value = (state.value ?: PlayerProfile()).copy(steamId = steamId, steamLevel = steamLevel, personaName = personaName, avatarUrl = avatarUrl, storeRegion = storeRegion)
    }

    override suspend fun storeRegion(): String? = state.value?.storeRegion

    override suspend fun lastSuccessfulWishlistReadAt(): Long? = state.value?.lastSuccessfulWishlistReadAt

    override suspend fun updateLastSuccessfulWishlistReadAt(readAt: Long) {
        state.value = (state.value ?: PlayerProfile()).copy(
            lastSuccessfulWishlistReadAt = maxOf(state.value?.lastSuccessfulWishlistReadAt ?: 0L, readAt),
        )
    }

    override suspend fun clearLastSuccessfulWishlistReadAt() {
        state.value = (state.value ?: PlayerProfile()).copy(lastSuccessfulWishlistReadAt = null)
    }

    override suspend fun updateHeaderIdentity(personaName: String?, avatarUrl: String?, storeRegion: String?) {
        state.value = (state.value ?: PlayerProfile()).copy(personaName = personaName, avatarUrl = avatarUrl, storeRegion = storeRegion)
    }

    override suspend fun updateGamification(totalXp: Long, level: Int, currentStreak: Int, longestStreak: Int, gamificationConfigVersion: Long) {
        state.value = (state.value ?: PlayerProfile()).copy(totalXp = totalXp, level = level, currentStreak = currentStreak, longestStreak = maxOf(state.value?.longestStreak ?: 0, longestStreak), gamificationConfigVersion = gamificationConfigVersion, pendingImportRecompute = false, pendingXpIntegrityCorrection = false)
    }

    override suspend fun updatePlaytimeBackfilled(playtimeBackfilled: Boolean) {
        state.value = (state.value ?: PlayerProfile()).copy(playtimeBackfilled = playtimeBackfilled)
    }

    override suspend fun updateLastSyncError(message: String) {
        state.value = (state.value ?: PlayerProfile()).copy(lastSyncError = message)
    }

    override suspend fun recordHistoryConsent(account: String, requestId: String, generation: Long) {
        error("History consent is outside this fixture")
    }

    override suspend fun markHistoryImportCaptured(account: String, requestId: String) {
        error("History capture is outside this fixture")
    }

    override suspend fun finishHistoryImport(account: String, requestId: String) {
        error("History finalization is outside this fixture")
    }

    override suspend fun markPendingImportRecompute() {
        state.value = (state.value ?: PlayerProfile()).copy(pendingImportRecompute = true)
    }

    override suspend fun raiseLongestStreak(longestStreak: Int) {
        state.value = (state.value ?: PlayerProfile()).copy(
            longestStreak = maxOf(state.value?.longestStreak ?: 0, longestStreak),
        )
    }
}

/** Seeded, read-only stand-in: only [getAllUnlocked] is exercised by the updater. */
internal class FakeAchievementDao(private val achievements: List<Achievement>) : AchievementDao {
    override suspend fun upsertAll(achievements: List<Achievement>) = Unit
    override fun observeForGame(appId: Long): Flow<List<Achievement>> = flowOf(emptyList())
    override suspend fun getForGame(appId: Long): List<Achievement> = emptyList()
    override suspend fun deleteAll() = Unit
    override suspend fun getOne(appId: Long, apiName: String): Achievement? =
        achievements.firstOrNull { it.appId == appId && it.apiName == apiName }
    override fun observeCounts(): Flow<List<AchievementCounts>> = flowOf(emptyList())
    override suspend fun getAllUnlocked(): List<Achievement> = achievements.filter { it.unlocked }
    override fun observeUnlockedRarity(): Flow<List<AchievementRarity>> = flowOf(
        achievements.filter { it.unlocked }.map { AchievementRarity(it.appId, it.snapshotPercent) },
    )
    override fun observeUnlockedSince(cutoff: Long): Flow<List<AchievementUnlock>> = flowOf(
        achievements.filter { it.unlocked && (it.unlockedAt ?: 0L) >= cutoff }
            .map { AchievementUnlock(it.appId, it.iconUrl, it.unlockedAt ?: 0L) },
    )
}

internal fun testSession(minutes: Int, appId: Long = 1L) = Session(
    appId = appId,
    startAt = 0L,
    endAt = 0L,
    minutes = minutes,
    open = false,
)

internal fun testGame(
    appId: Long,
    backfillMinutes: Int = 0,
    source: GameSource = GameSource.STEAM_OWNED,
    manualSharedMinutes: Int = 0,
) = Game(
    appId = appId,
    name = "Game $appId",
    iconUrl = "",
    playtimeForever = 0,
    playtime2Weeks = 0,
    lastPlaytime = 0,
    backfillMinutes = backfillMinutes,
    source = source,
    manualSharedMinutes = manualSharedMinutes,
)

/**
 * In-memory stand-ins for the hidden set, shared by the tests of every repository that now
 * excludes hidden games. Observable, so a test can hide a game and assert the surfaces react
 * rather than only asserting a fixed starting state.
 */
internal class FakeHiddenGameDao(hidden: Set<Long> = emptySet()) : HiddenGameDao {
    private val rows = MutableStateFlow(
        hidden.associateWith { HiddenGame(appId = it, hiddenAt = 0L) },
    )

    override suspend fun upsertAll(hidden: List<HiddenGame>) {
        rows.value = rows.value + hidden.associateBy { it.appId }
    }

    override fun observeAll(): Flow<List<HiddenGame>> =
        rows.map { it.values.sortedByDescending(HiddenGame::hiddenAt) }

    override suspend fun getAll(): List<HiddenGame> =
        rows.value.values.sortedByDescending(HiddenGame::hiddenAt)

    override suspend fun hiddenAppIds(): List<Long> = rows.value.keys.toList()

    override suspend fun isHidden(appId: Long): Boolean = appId in rows.value

    override suspend fun delete(appIds: List<Long>) {
        rows.value = rows.value - appIds.toSet()
    }

    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }
}
