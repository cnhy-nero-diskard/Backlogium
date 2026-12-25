package com.example.backlogium.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.credentials.AccountChangeMarkerStore
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.repo.AccountDataWriteGuard
import com.example.backlogium.data.repo.AchievementInsightsRepository
import com.example.backlogium.data.repo.AchievementRepository
import com.example.backlogium.data.repo.CollectionRepository
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.CredentialsStateSource
import com.example.backlogium.data.repo.DailyActivityRepository
import com.example.backlogium.data.repo.DailyXpRepository
import com.example.backlogium.data.repo.DataStoreSettingsRepository
import com.example.backlogium.data.repo.GameGenreRepository
import com.example.backlogium.data.repo.GamePreferenceRepository
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.HltbDatasetLookup
import com.example.backlogium.data.repo.HltbRepository
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.OfflineHltbSource
import com.example.backlogium.data.repo.OfflineStoreApi
import com.example.backlogium.data.repo.PersonalPaceRepository
import com.example.backlogium.data.repo.PlaySessionEndPublisher
import com.example.backlogium.data.repo.PresenceObserver
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.ProgressEventRepository
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.SteamStoreGenreDataSource
import com.example.backlogium.data.setup.SetupAccounts
import com.example.backlogium.data.setup.SetupStateStore
import com.example.backlogium.domain.CurrentDateProvider
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.InMemoryProgressMarksStore
import com.example.backlogium.domain.PendingImportRecomputeUseCase
import com.example.backlogium.domain.PlaytimeBackfillUseCase
import com.example.backlogium.domain.ProgressTransitionCoordinator
import com.example.backlogium.domain.SmartCollectionFeed
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WindowActivityUseCase
import com.example.backlogium.ui.analytics.AnalyticsViewModel
import com.example.backlogium.ui.home.HomeViewModel
import com.example.backlogium.work.SteamSyncCoordinator
import com.example.backlogium.work.SyncScheduler
import com.example.backlogium.work.TagEnrichmentScheduler
import com.example.backlogium.work.setup.SetupCoordinator
import com.example.backlogium.work.setup.SetupStageSource
import java.lang.reflect.Proxy
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.robolectric.RuntimeEnvironment

/**
 * The real repository stack behind the player profile, Home, and Analytics, over one in-memory
 * database, with every remote path broken.
 *
 * Shared because the reconciliation requirement is "the same number on every surface": a profile
 * ViewModel and a Home ViewModel built from two different hand-made stacks could agree with each
 * other while either disagreed with the app. Here they read the same rows through the same
 * repositories. Every Steam call is recorded and then fails, and the WorkManager is a test one, so
 * a test can show that nothing was requested rather than merely that nothing succeeded.
 *
 * [nowMillis] is mutable so a local-midnight rollover is a clock change, not a rebuild.
 */
internal class PlayerProfileTestEnvironment(
    val settingsStore: SettingsDataStore,
    val zone: ZoneId = ZoneId.of("UTC"),
    @Volatile var nowMillis: Long = DEFAULT_TODAY.atStartOfDay(ZoneId.of("UTC")).plusHours(12).toInstant().toEpochMilli(),
) {
    val context = RuntimeEnvironment.getApplication()

    val db: BacklogiumDatabase = Room.inMemoryDatabaseBuilder(context, BacklogiumDatabase::class.java)
        .allowMainThreadQueries().build()

    val time = object : TimeProvider {
        override fun nowMillis(): Long = this@PlayerProfileTestEnvironment.nowMillis
        override fun zone(): ZoneId = zone
        override fun today(): LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    }

    val today: LocalDate get() = time.today()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /** Every Steam call any repository attempted; each one then fails. */
    val steamCalls: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val steamApi = Proxy.newProxyInstance(SteamApi::class.java.classLoader, arrayOf(SteamApi::class.java)) { _, method, _ ->
        steamCalls += method.name
        error("no network in the player profile tests: ${method.name}")
    } as SteamApi

    val workManager: WorkManager = run {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        WorkManager.getInstance(context)
    }

    /** Records every settings call by name so a test can show which writes happened. */
    val settingsCalls: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val storedSettings = DataStoreSettingsRepository(settingsStore)
    val settings: SettingsRepository = Proxy.newProxyInstance(
        SettingsRepository::class.java.classLoader, arrayOf(SettingsRepository::class.java),
    ) { _, method, args ->
        settingsCalls += method.name
        try {
            method.invoke(storedSettings, *(args ?: emptyArray()))
        } catch (wrapped: java.lang.reflect.InvocationTargetException) {
            throw wrapped.targetException
        }
    } as SettingsRepository

    /** The configured account, in memory: the real store needs Android Keystore. */
    private val accountState = MutableStateFlow<CredentialsState>(CredentialsState.Unconfigured)
    val credentials = object : CredentialsStateSource {
        override val credentialsStateFlow: Flow<CredentialsState> = accountState
        override val steamIdFlow: Flow<String?> = accountState.map { (it as? CredentialsState.Configured)?.steamId }
        override suspend fun currentCredentials() = accountState.value as? CredentialsState.Configured
    }

    val hidden = HiddenGamesRepository(db.hiddenGameDao(), db.gameDao(), db.gameGenreCacheDao(), time)
    val sessions = SessionRepository(db.sessionDao(), hidden, time = time, database = db)
    val currentDate = CurrentDateProvider(time)

    private val genres = GameGenreRepository(db.gameGenreCacheDao(), SteamStoreGenreDataSource(OfflineStoreApi), time)
    val games = GameRepository(
        gameDao = db.gameDao(),
        hltbRepository = HltbRepository(
            dataSource = OfflineHltbSource,
            hltbDataDao = db.hltbDataDao(),
            datasetLookup = HltbDatasetLookup { null },
            hiddenGameDao = db.hiddenGameDao(),
            json = Json,
            time = time,
        ),
        gameGenreRepository = genres,
        hiddenGamesRepository = hidden,
        steamApi = steamApi,
        sessionRepository = sessions,
        time = time,
    )
    val achievements = AchievementRepository(
        steamApi = steamApi,
        achievementDao = db.achievementDao(),
        gameAchievementSyncDao = db.gameAchievementSyncDao(),
        gameDao = db.gameDao(),
        hiddenGamesRepository = hidden,
        time = time,
    )

    private val noOwner = proxy<SetupAccounts> { name ->
        when (name) {
            "getOwners" -> flowOf(null)
            else -> null
        }
    }

    private val updater = GamificationUpdater(
        db.sessionDao(), db.dailyProgressDao(), db.playerProfileDao(), db.hltbDataDao(),
        db.achievementDao(), db.gameDao(), db.hiddenGameDao(),
    )
    private val credentialsProvider: CredentialsProvider = credentials

    val profile = ProfileRepository(
        profileDao = db.playerProfileDao(),
        dailyProgressDao = db.dailyProgressDao(),
        syncScheduler = SyncScheduler(context, scope),
        playtimeBackfill = PlaytimeBackfillUseCase(
            gameDao = db.gameDao(),
            sessionDao = db.sessionDao(),
            playerProfileDao = db.playerProfileDao(),
            settings = settingsStore,
            gamificationUpdater = updater,
            time = time,
            derivedStateWrites = DerivedStateWriteCoordinator(),
            syncCoordinator = SteamSyncCoordinator(),
            transaction = RoomDatabaseTransactionScope(db),
            credentials = credentialsProvider,
            accountChangeMarker = AccountChangeMarkerStore(context),
            libraryCommits = db.libraryPollCommitDao(),
        ),
        accounts = noOwner,
        libraryCommits = db.libraryPollCommitDao(),
        scope = scope,
        pendingImportRecompute = PendingImportRecomputeUseCase(
            db.playerProfileDao(), settingsStore, updater, time, DerivedStateWriteCoordinator(),
        ),
    )

    val gameTags = GameTagRepository(db.gameTagCacheDao(), settingsStore, TagEnrichmentScheduler(context))
    val windowActivity = WindowActivityUseCase(sessions, profile)
    val dailyActivity = DailyActivityRepository(db, time)
    val achievementInsights = AchievementInsightsRepository(db)

    private val viewModels = ViewModelStore()
    private val viewModelJobs = mutableListOf<Job>()
    private val keys = AtomicInteger()
    private fun <T : ViewModel> T.retained(): T = also {
        viewModels.put("vm-${keys.incrementAndGet()}", it)
        viewModelJobs += it.viewModelScope.coroutineContext.job
    }

    fun profileViewModel() = PlayerProfileViewModel(
        profileRepository = profile,
        settings = settings,
        credentials = credentials,
        gameRepository = games,
        achievementInsights = achievementInsights,
        dailyActivityRepository = dailyActivity,
        windowActivity = windowActivity,
        currentDate = currentDate,
        context = context,
    ).retained()

    fun analyticsViewModel() = AnalyticsViewModel(
        sessionRepository = sessions,
        games = games,
        profileRepository = profile,
        settings = settings,
        credentials = credentials,
        currentDate = currentDate,
        time = time,
        windowActivity = windowActivity,
        gameTags = gameTags,
    ).retained()

    fun homeViewModel() = HomeViewModel(
        profileRepository = profile,
        liveStatusRepository = LiveStatusRepository(
            steamApi = steamApi,
            gameDao = db.gameDao(),
            hiddenGameDao = db.hiddenGameDao(),
            profileDao = db.playerProfileDao(),
            credentials = credentialsProvider,
            settings = settings,
            time = time,
            sessionEnds = PlaySessionEndPublisher(),
            presenceObserver = PresenceObserver { _, _, _ -> },
            scope = scope,
        ),
        credentials = credentials,
        settings = settings,
        currentDate = currentDate,
        collectionRepository = CollectionRepository(db.collectionDao(), hidden, time, RoomDatabaseTransactionScope(db)),
        gameRepository = games,
        achievementRepository = achievements,
        personalPaceRepository = PersonalPaceRepository(sessions, currentDate),
        sessionRepository = sessions,
        progressEventRepository = ProgressEventRepository(
            InMemoryProgressMarksStore(), db.playerProfileDao(), db.dailyProgressDao(),
            ProgressTransitionCoordinator(), db.achievementWatchDao(),
        ),
        setupCoordinator = SetupCoordinator(
            source = object : SetupStageSource { override val stages = emptyList<com.example.backlogium.work.setup.SetupStage>() },
            store = proxy<SetupStateStore> { name ->
                when (name) {
                    "getFirstRunRecordFlow" -> flowOf(null)
                    else -> null
                }
            },
            accounts = noOwner,
            scope = scope,
        ),
        smartCollectionFeed = SmartCollectionFeed(
            games, achievements, sessions, currentDate,
            GamePreferenceRepository(db, proxy<AccountDataWriteGuard> { null }),
        ),
        time = time,
        dailyActivityRepository = dailyActivity,
        dailyXpRepository = DailyXpRepository(db, settings, scope),
        context = context,
    ).retained()

    // --- Credentials -------------------------------------------------------------------------

    fun configure(account: String) {
        accountState.value = CredentialsState.Configured("fixture-key", account)
    }

    fun unconfigure() {
        accountState.value = CredentialsState.Unconfigured
    }

    // --- Fixtures -----------------------------------------------------------------------------

    suspend fun seedProfile(
        account: String,
        totalXp: Long = 12_345L,
        currentStreak: Int = 4,
        longestStreak: Int = 9,
        lastSyncAt: Long = nowMillis - 60_000L,
        lastSyncError: String? = null,
        playtimeBackfilled: Boolean = false,
        personaName: String? = "Fixture Player",
        avatarUrl: String? = "https://avatars.example/fixture.jpg",
        steamLevel: Int = 42,
    ) = db.playerProfileDao().upsert(
        PlayerProfile(
            steamId = account,
            steamLevel = steamLevel,
            totalXp = totalXp,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            lastSyncAt = lastSyncAt,
            lastSyncError = lastSyncError,
            playtimeBackfilled = playtimeBackfilled,
            personaName = personaName,
            avatarUrl = avatarUrl,
        ),
    )

    suspend fun seedGame(appId: Long, name: String, source: com.example.backlogium.domain.GameSource = com.example.backlogium.domain.GameSource.STEAM_OWNED) =
        db.gameDao().upsert(Game(appId = appId, name = name, iconUrl = "", playtimeForever = 600, playtime2Weeks = 0, lastPlaytime = 600, source = source))

    suspend fun seedSession(appId: Long, date: LocalDate, minutes: Int, shared: Boolean = false) {
        val start = date.atStartOfDay(zone).plusHours(10).toInstant().toEpochMilli()
        db.sessionDao().insert(
            Session(
                appId = appId, startAt = start, endAt = start + minutes * 60_000L, minutes = minutes, open = false,
                recoveredSharedPlay = if (shared) com.example.backlogium.data.local.entity.RecoveredSharedPlayState.FULL
                else com.example.backlogium.data.local.entity.RecoveredSharedPlayState.NONE,
            ),
        )
    }

    /** Steam's cumulative minutes for an owned game, as a sync records them; Settings counts these. */
    suspend fun seedSteamObservation(account: String, appId: Long, minutes: Long) =
        db.playtimeRecoveryDao().upsertState(
            com.example.backlogium.data.local.entity.GameRecoveryState(
                account = account, appId = appId, baselineEpoch = 1L, highWaterMinutes = minutes, lastObservationAt = nowMillis,
            ),
        )

    suspend fun seedDay(date: LocalDate, minutes: Int, questMet: Boolean) =
        db.dailyProgressDao().upsert(DailyProgress(date.toString(), minutes, 0, questMet))

    suspend fun seedUnlock(appId: Long, apiName: String, unlockedAt: Long?, percent: Double?, iconUrl: String? = null) =
        db.achievementDao().upsertAll(
            listOf(
                Achievement(
                    appId = appId, apiName = apiName, displayName = apiName, unlocked = true,
                    unlockedAt = unlockedAt, globalPercent = percent, snapshotPercent = percent, iconUrl = iconUrl, fetchedAt = 1L,
                ),
            ),
        )

    fun close() {
        viewModels.clear()
        // Let cancelled collectors finish before the test resets Dispatchers.Main.
        runBlocking {
            viewModelJobs.joinAll()
            scope.coroutineContext.job.cancelAndJoin()
        }
        db.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private inline fun <reified T> proxy(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            answer(method.name)
        } as T

    companion object {
        val DEFAULT_TODAY: LocalDate = LocalDate.of(2026, 12, 8)
    }
}
