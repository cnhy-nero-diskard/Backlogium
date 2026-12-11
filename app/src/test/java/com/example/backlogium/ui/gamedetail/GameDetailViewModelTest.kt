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
import com.example.backlogium.data.local.entity.Game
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

    @Test fun taggingCommitsDespiteLookupFailureAndSecondTapRemovesTag() = withDetail { model, games ->
        model.toggleFocus()
        runCurrent()
        assertTrue(model.uiState.value.summary.isGoal)
        assertEquals(FocusChange.IDLE, model.uiState.value.focusChange)

        model.toggleFocus()
        runCurrent()
        assertFalse(model.uiState.value.summary.isGoal)
        assertEquals(listOf(true, false), games.writes)
    }

    @Test fun focusWriteIsSingleFlight() = withDetail { model, games ->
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

    @Test fun failedFocusWriteKeepsPriorStateAndCanRetry() = withDetail { model, games ->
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

    private fun withDetail(block: suspend TestScope.(GameDetailViewModel, GoalStore) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java).build()
        try {
            val games = GoalStore()
            val model = detailModel(db, games)
            val collector = backgroundScope.launch { model.uiState.collect {} }
            try {
                runCurrent()
                assertEquals("Portal", model.uiState.value.gameName)
                block(model, games)
            } finally {
                collector.cancel()
                model.viewModelScope.cancel()
            }
        } finally {
            db.close()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.detailModel(db: BacklogiumDatabase, games: GoalStore): GameDetailViewModel {
        val time = HiddenGamesTestTime
        val settings = FakeSettingsRepository()
        val hiddenDao = FakeHiddenGameDao()
        val genresDao = FakeStoreCacheDao()
        val hidden = HiddenGamesRepository(hiddenDao, games, genresDao, time)
        val sessions = FakeSessionDao(emptyList())
        val achievements = FakeAchievementDao(emptyList())
        val progress = FakeDailyProgressDao(emptyList())
        val profile = FakePlayerProfileDao()
        val hltbDao = FakeHltbDataDao()
        val hltb = HltbRepository(
            dataSource = object : HltbDataSource {
                override suspend fun search(name: String): List<HltbCandidate> = throw IOException("Fixture is offline")
                override suspend fun lookupById(hltbId: Long) = HltbDirectLookupResult.NotFound
            },
            hltbDataDao = hltbDao,
            datasetLookup = HltbDatasetLookup { null },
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
        val updater = GamificationUpdater(sessions, progress, profile, hltbDao, achievements, games, hiddenDao)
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
