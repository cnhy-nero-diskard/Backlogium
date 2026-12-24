package com.example.backlogium.ui.gamedetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.backlogium.data.achievement.AchievementRecomputeRecovery
import com.example.backlogium.data.agent.AgentRepository
import com.example.backlogium.data.agent.LaunchPresence
import com.example.backlogium.data.backup.PassThroughTransactionScope
import com.example.backlogium.data.credentials.AccountChangeMarkerStore
import com.example.backlogium.data.credentials.CloudCredentialsStore
import com.example.backlogium.data.hltb.HltbCandidate
import com.example.backlogium.data.hltb.HltbDataSource
import com.example.backlogium.data.hltb.HltbDirectLookupResult
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.dao.CachedLibraryCountsRow
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDataOrigin
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.repo.*
import com.example.backlogium.domain.*
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.SteamSyncCoordinator
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GameDetailViewModelTest {
    @get:Rule val settingsFiles = SettingsDataStoreRule()

    @Test fun taggingCommitsDespiteLookupFailureAndSecondTapRemovesTag() = withDetail { model, games, lookup ->
        model.toggleFocus()
        runCurrent()
        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(FocusChange.IDLE, model.uiState.value.focusChange)
        assertEquals(listOf("Portal"), lookup.queries)

        model.toggleFocus()
        runCurrent()
        assertFalse(model.uiState.value.summary.isGoal)
        assertEquals(listOf(true, false), games.writes)
    }

    @Test fun focusWriteIsSingleFlight() = withDetail { model, games, _ ->
        val write = CompletableDeferred<Unit>()
        games.beforeWrite = { write.await() }
        model.toggleFocus()
        runCurrent()
        assertEquals(FocusChange.PENDING, model.uiState.value.focusChange)
        assertFalse(model.uiState.value.summary.isGoal)
        model.toggleFocus()
        runCurrent()
        assertEquals(listOf(true), games.writes)

        write.complete(Unit)
        runCurrent()
        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(FocusChange.IDLE, model.uiState.value.focusChange)
    }

    @Test fun failedFocusWriteKeepsPriorStateAndCanRetry() = withDetail { model, games, _ ->
        model.toggleFocus()
        runCurrent()
        games.beforeWrite = { throw IOException("Fixture write failed") }
        model.toggleFocus()
        runCurrent()
        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(FocusChange.FAILED, model.uiState.value.focusChange)

        games.beforeWrite = {}
        model.toggleFocus()
        runCurrent()
        assertFalse(model.uiState.value.summary.isGoal)
        assertEquals(FocusChange.IDLE, model.uiState.value.focusChange)
    }

    @Test fun resolvedMappingWithoutLengthsCanBeRetriedExplicitly() = withDetail { model, _, lookup ->
        lookup.upsert(HltbData(10, hltbId = 99, fetchedAt = 1, matchStatus = HltbMatchStatus.RESOLVED))
        lookup.searchResult = { listOf(HltbCandidate(1, "Portal", mainStoryMinutes = 180)) }
        model.findCompletionTime()
        runCurrent()
        assertEquals(180, model.uiState.value.summary.mainStoryMinutes)
        assertEquals(CompletionTimeActionState(), model.uiState.value.completionTime)
        model.findCompletionTime()
        runCurrent()
        assertEquals(listOf("Portal"), lookup.queries)
    }

    @Test fun lookupThenFocusShareOneLookupAndKeepTheFirstPersistedResult() = withDetail { model, games, lookup ->
        val firstResult = CompletableDeferred<List<HltbCandidate>>()
        lookup.searchResult = {
            if (lookup.queries.size == 1) firstResult.await()
            else listOf(HltbCandidate(3, "Conflicting confident result", mainStoryMinutes = 240))
        }
        model.beginVisit("overlay-visit")
        model.findCompletionTime()
        runCurrent()
        model.toggleFocus()
        runCurrent()

        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(listOf(true), games.writes)
        assertEquals(listOf("Portal"), lookup.queries)

        firstResult.complete(listOf(HltbCandidate(1, "Portal"), HltbCandidate(2, "Portal")))
        runCurrent()
        assertEquals(listOf("Portal"), lookup.queries)
        assertEquals(HltbMatchStatus.NEEDS_REVIEW, lookup.getByAppId(10)?.matchStatus)
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
    }

    @Test fun focusThenLookupShareOneLookupAndKeepTheFirstPersistedResult() = withDetail { model, _, lookup ->
        val firstResult = CompletableDeferred<List<HltbCandidate>>()
        lookup.searchResult = {
            if (lookup.queries.size == 1) firstResult.await()
            else emptyList()
        }
        model.beginVisit("overlay-visit")
        model.toggleFocus()
        runCurrent()
        model.findCompletionTime()
        runCurrent()
        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(listOf("Portal"), lookup.queries)

        firstResult.complete(listOf(HltbCandidate(1, "Portal", mainStoryMinutes = 180)))
        runCurrent()
        assertEquals(listOf("Portal"), lookup.queries)
        assertEquals(180, model.uiState.value.summary.mainStoryMinutes)
        assertNull(model.uiState.value.completionTime.openMatchCenter)
    }

    @Test fun detailLookupUsesAStoredCacheHitWithoutASecondRequest() = withDetail { model, _, lookup ->
        lookup.upsert(HltbData(10, hltbId = 1, mainStoryMinutes = 180, fetchedAt = 1,
            matchStatus = HltbMatchStatus.RESOLVED))
        model.findCompletionTime()
        runCurrent()
        assertEquals(180, model.uiState.value.summary.mainStoryMinutes)
        assertTrue(lookup.queries.isEmpty())
    }

    @Test fun detailLookupUsesDatasetCoverageBeforeTheLiveSource() = withDetail(
        datasetLookup = HltbDatasetLookup {
            HltbData(10, hltbId = 1, mainStoryMinutes = 180, fetchedAt = 1,
                matchStatus = HltbMatchStatus.RESOLVED, origin = HltbDataOrigin.DATASET)
        },
    ) { model, _, lookup ->
        model.findCompletionTime()
        runCurrent()
        assertEquals(180, model.uiState.value.summary.mainStoryMinutes)
        assertTrue(lookup.queries.isEmpty())
    }

    @Test fun ambiguousLookupRequestsScopedMatchCenter() = withDetail { model, _, lookup ->
        lookup.searchResult = { listOf(HltbCandidate(1, "Portal"), HltbCandidate(2, "Portal")) }
        model.findCompletionTime()
        runCurrent()
        assertEquals(HltbMatchStatus.NEEDS_REVIEW, lookup.getByAppId(10)?.matchStatus)
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
    }

    @Test fun unmatchedLookupRequestsScopedMatchCenter() = withDetail { model, _, lookup ->
        lookup.searchResult = { emptyList() }
        model.findCompletionTime()
        runCurrent()
        assertEquals(HltbMatchStatus.UNMATCHED, lookup.getByAppId(10)?.matchStatus)
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
    }

    @Test fun existingReviewOpensWithoutLookupAndRequestCanBeConsumed() = withDetail { model, _, lookup ->
        lookup.upsert(HltbData(10, fetchedAt = 1, matchStatus = HltbMatchStatus.NEEDS_REVIEW))
        model.findCompletionTime()
        runCurrent()
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
        assertTrue(lookup.queries.isEmpty())

        model.consumeOpenMatchCenter(10)
        runCurrent()
        assertEquals(CompletionTimeActionState(), model.uiState.value.completionTime)
    }

    @Test fun lookupFailureCanRetryWithoutCreatingAReviewEntry() = withDetail { model, _, lookup ->
        model.findCompletionTime()
        runCurrent()
        assertEquals(CompletionTimeActionState(CompletionTimeLookup.FAILED), model.uiState.value.completionTime)
        assertNull(lookup.getByAppId(10))

        lookup.searchResult = { listOf(HltbCandidate(1, "Portal", mainStoryMinutes = 180)) }
        model.findCompletionTime()
        runCurrent()
        assertEquals(180, model.uiState.value.summary.mainStoryMinutes)
    }

    @Test fun lookupIsSingleFlightUntilTheResultArrives() = withDetail { model, _, lookup ->
        val result = CompletableDeferred<List<HltbCandidate>>()
        lookup.searchResult = { result.await() }
        model.findCompletionTime()
        model.findCompletionTime()
        runCurrent()
        assertEquals(CompletionTimeLookup.IN_PROGRESS, model.uiState.value.completionTime.lookup)
        model.findCompletionTime()
        runCurrent()
        assertEquals(listOf("Portal"), lookup.queries)

        result.complete(emptyList())
        runCurrent()
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
    }

    @Test fun retainedOverlayDropsOldVisitNavigationButKeepsItsStoredMatch() = withDetail { model, _, lookup ->
        val result = CompletableDeferred<List<HltbCandidate>>()
        lookup.searchResult = { result.await() }
        model.beginVisit("dismissed-overlay")
        model.findCompletionTime()
        runCurrent()

        model.endPresentation()
        result.complete(listOf(HltbCandidate(1, "Portal"), HltbCandidate(2, "Portal")))
        runCurrent()
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)

        model.beginVisit("reopened-overlay")
        runCurrent()
        assertNull(model.uiState.value.completionTime.openMatchCenter)
        model.findCompletionTime()
        runCurrent()
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
        assertEquals(listOf("Portal"), lookup.queries)
    }

    @Test fun recreatingTheSameVisitPreservesPendingMatchCenterNavigation() = withDetail { model, _, lookup ->
        lookup.searchResult = { emptyList() }
        model.beginVisit("same-overlay")
        model.findCompletionTime()
        runCurrent()
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)

        model.beginVisit("same-overlay")
        assertEquals(10L, model.uiState.value.completionTime.openMatchCenter)
    }

    private fun withDetail(
        datasetLookup: HltbDatasetLookup = HltbDatasetLookup { null },
        block: suspend TestScope.(GameDetailViewModel, GoalStore, LookupStore) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java).build()
        try {
            val games = GoalStore()
            val lookup = LookupStore()
            val model = detailModel(db, games, lookup, datasetLookup)
            val collector = backgroundScope.launch { model.uiState.collect {} }
            try {
                runCurrent()
                assertEquals("Portal", model.uiState.value.gameName)
                block(model, games, lookup)
            } finally {
                collector.cancel()
                model.viewModelScope.cancel()
            }
        } finally {
            db.close()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.detailModel(
        db: BacklogiumDatabase,
        games: GoalStore,
        lookup: LookupStore,
        datasetLookup: HltbDatasetLookup,
    ): GameDetailViewModel {
        val time = HiddenGamesTestTime
        val settings = FakeSettingsRepository()
        val hiddenDao = FakeHiddenGameDao()
        val genresDao = FakeStoreCacheDao()
        val hidden = HiddenGamesRepository(hiddenDao, games, genresDao, time)
        val sessions = FakeSessionDao(emptyList())
        val achievements = FakeAchievementDao(emptyList())
        val progress = FakeDailyProgressDao(emptyList())
        val profile = FakePlayerProfileDao()
        val hltb = HltbRepository(
            dataSource = lookup,
            hltbDataDao = lookup,
            datasetLookup = datasetLookup,
            hiddenGameDao = hiddenDao,
            json = Json,
            time = time,
        )
        val steam = OfflineSteamApiDouble
        val store = OfflineStoreApi
        val credentials = object : CredentialsProvider, CloudCredentialsStore {
            override suspend fun currentCredentials() = null
            override suspend fun readCloudCredentials() = null
            override suspend fun writeCloudCredentials(endpoint: String, token: String) = error("Fixture is offline")
            override suspend fun clearCloudCredentials() = error("Fixture is offline")
        }
        val genres = GameGenreRepository(genresDao, SteamStoreGenreDataSource(store), time)
        val sessionRepo = SessionRepository(sessions, hidden, time)
        val gameRepo = GameRepository(games, hltb, genres, hidden, steam, sessionRepo, time)
        val achievementRepo = AchievementRepository(steam, achievements, db.gameAchievementSyncDao(), games, hidden, time)
        val updater = GamificationUpdater(sessions, progress, profile, lookup, achievements, games, hiddenDao)
        val writes = DerivedStateWriteCoordinator()
        val dataStore = settingsFiles.create()
        val marker = AccountChangeMarkerStore(RuntimeEnvironment.getApplication())
        val sync = SteamSyncCoordinator()
        val shared = FamilySharedGameRepository(
            gameDao = games,
            excludedDao = db.excludedSharedGameDao(),
            profileDao = profile,
            settings = dataStore,
            store = SteamStoreAppDataSource(store),
            genres = genres,
            policy = SharedGameAdmissionPolicy(),
            notifier = SharedGameNotifier { _, _, _ -> false },
            steamApi = steam,
            time = time,
            sessionDao = sessions,
            dailyProgressDao = progress,
            transaction = PassThroughTransactionScope,
            gamificationUpdater = updater,
            derivedStateWrites = writes,
            achievementRepository = achievementRepo,
            admissionDao = unused(),
            admissionScheduler = unused(),
            accountChangeMarker = marker,
        )
        val liveStatus = LiveStatusRepository(
            steam, games, hiddenDao, profile, credentials, settings, time,
            PlaySessionEndPublisher(), PresenceObserver { _, _, _ -> }, scope = backgroundScope,
        )
        return GameDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("appId" to 10L)),
            achievementRepository = achievementRepo,
            gameRepository = gameRepo,
            hltbRepository = hltb,
            sharedGames = shared,
            setSharedGamePlaytime = SetSharedGamePlaytimeUseCase(games, dataStore, updater, time, writes),
            sessionRepository = sessionRepo,
            settings = settings,
            cloudPresence = CloudPresenceRepository(unused(), credentials, credentials, settings, db.cloudReadDao(), time),
            hiddenGamesRepository = hidden,
            gameVisibility = GameVisibilityUseCase(hidden, updater, games, settings, time, writes, liveStatus),
            refreshAchievements = RefreshGameAchievementsUseCase(
                achievementRepo, db, credentials, marker, sync,
                AchievementRecomputeRecovery(db, settings, updater, time, sync, writes, marker), time,
            ),
            desktopAgent = AgentRepository(
                unused(), unused(), unused(), { emptyFlow() }, time::nowMillis, backgroundScope,
                elapsed = { 0 }, observePresence = { _, _ -> LaunchPresence.UNAVAILABLE },
            ),
        )
    }

    private class LookupStore : HltbDataDao by FakeHltbDataDao(), HltbDataSource {
        private val records = MutableStateFlow<Map<Long, HltbData>>(emptyMap())
        val queries = mutableListOf<String>()
        var searchResult: suspend () -> List<HltbCandidate> = { throw IOException("Fixture is offline") }

        override suspend fun search(name: String): List<HltbCandidate> {
            queries += name
            return searchResult()
        }

        override suspend fun lookupById(hltbId: Long) = HltbDirectLookupResult.NotFound
        override fun observeAllWithDataset() = records.map { it.values.toList() }
        override fun observeMatchCenter() = records.map { rows ->
            rows.values.filter { it.matchStatus != HltbMatchStatus.RESOLVED }
        }
        override suspend fun getByAppId(appId: Long) = records.value[appId]
        override suspend fun upsert(data: HltbData) {
            records.value += data.appId to data
        }
    }

    private class GoalStore : GameDao by FakeGameDao(emptyList()) {
        private val game = MutableStateFlow(Game(10, "Portal", "", 300, 0, 0))
        val writes = mutableListOf<Boolean>()
        var beforeWrite: suspend () -> Unit = {}

        override fun observeLibrary() = game.map { listOf(it) }
        override fun observeCachedLibraryCounts() = game.map { CachedLibraryCountsRow(cached = 1, hidden = 0) }
        override suspend fun getById(appId: Long) = game.value.takeIf { it.appId == appId }

        override suspend fun setGoalFlag(appId: Long, isGoal: Boolean) = setGoal(appId, isGoal, null)

        override suspend fun setGoal(appId: Long, isGoal: Boolean, targetMinutes: Int?) {
            assertEquals(appId, game.value.appId)
            writes += isGoal
            beforeWrite()
            game.value = game.value.copy(isGoal = isGoal, targetMinutes = targetMinutes)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(
        T::class.java.classLoader, arrayOf(T::class.java),
    ) { _, method, _ -> error("${T::class.simpleName}.${method.name} is outside the fixture") } as T
}
