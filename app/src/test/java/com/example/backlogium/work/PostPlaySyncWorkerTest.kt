package com.example.backlogium.work

import com.example.backlogium.test.SettingsDataStoreRule
import org.junit.Rule

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.backlogium.data.credentials.AccountChangeMarkerStore
import com.example.backlogium.data.diagnostics.SyncRunRecorder
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.RecoveryReadStatusStore
import com.example.backlogium.data.local.LiveSessionState
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.PendingCloudInterval
import com.example.backlogium.data.local.entity.TimingInformedSteamPlayState
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.remote.dto.CurrentPlayersResponse
import com.example.backlogium.data.remote.dto.GameSchemaResponse
import com.example.backlogium.data.remote.dto.GlobalAchievementPercentagesResponse
import com.example.backlogium.data.remote.dto.OwnedGamesResponse
import com.example.backlogium.data.remote.dto.PlayerAchievementsResponse
import com.example.backlogium.data.remote.dto.PlayerSummariesResponse
import com.example.backlogium.data.remote.dto.RecentlyPlayedGameDto
import com.example.backlogium.data.remote.dto.RecentlyPlayedGamesResponse
import com.example.backlogium.data.remote.dto.RecentlyPlayedGamesResult
import com.example.backlogium.data.remote.dto.ResolveVanityResponse
import com.example.backlogium.data.remote.dto.SteamLevelResponse
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.WishlistResponse
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CloudPendingEvidencePruner
import com.example.backlogium.data.repo.CloudReaderStateMutex
import com.example.backlogium.data.repo.CloudPresencePlacementReader
import com.example.backlogium.data.repo.CloudPresenceSnapshot
import com.example.backlogium.data.repo.CloudReadTrigger
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.PlaySessionEnd
import com.example.backlogium.data.repo.PlaySessionEndPublisher
import com.example.backlogium.data.repo.PlaytimeRecoveryCommitAdapter
import com.example.backlogium.data.repo.RecentPlaytimeRepository
import com.example.backlogium.data.repo.SessionActionWriter
import com.example.backlogium.data.repo.SessionEndOutbox
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.CloudCoverageState
import com.example.backlogium.domain.CloudPresenceInterval
import com.example.backlogium.domain.CloudPresencePlaytimePlacement
import com.example.backlogium.domain.CloudReaderIdentity
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.PlaytimeObservationCommitter
import com.example.backlogium.domain.RecoveryDerivedFinalizer
import com.example.backlogium.domain.GamificationRecoveryDerivedCompute
import com.example.backlogium.domain.RecoveryDailyCreditCoordinator
import com.example.backlogium.domain.UnknownTimeMaterializer
import com.example.backlogium.domain.RecoveryPlacementReconcileUseCase
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.domain.PostPlayGenerations
import com.example.backlogium.domain.SessionDiffer
import com.example.backlogium.domain.SyncDerivedStateWriter
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Drives [PostPlaySyncWorker.doWork] against a real in-memory database, the real
 * [PlaytimeObservationCommitter] the periodic poll commits through, and a real [WorkManager] for
 * the successor enqueues — only Steam itself and the generation store are faked. The point of the
 * feature is what ends up stored, and a fake commit path could not show that.
 *
 * Attempts are driven one at a time: WorkManager never runs them here (its constraints are not
 * satisfied under [WorkManagerTestInitHelper]), so each `doWork()` call is one attempt and the
 * request count is exactly the number of attempts that happened.
 */
@RunWith(RobolectricTestRunner::class)
class PostPlaySyncWorkerTest {
    @get:Rule val settingsFixture = SettingsDataStoreRule()


    private val zone: ZoneId = ZoneId.of("UTC")
    private val sessionEndAt = Instant.parse("2026-07-27T20:00:00Z").toEpochMilli()
    private val lastSyncAt = Instant.parse("2026-07-27T19:45:00Z").toEpochMilli()

    private lateinit var context: Context
    private lateinit var db: BacklogiumDatabase
    private lateinit var workManager: WorkManager
    private lateinit var steamApi: FakeSteamApi
    private lateinit var credentials: FakeCredentialsProvider
    private lateinit var accountChangeMarker: AccountChangeMarkerStore
    private lateinit var generations: FakeGenerations
    private lateinit var coordinator: PostPlayGenerationCoordinator
    private lateinit var scheduler: PostPlaySyncScheduler
    private lateinit var time: FakeTimeProvider
    private lateinit var schedulerScope: CoroutineScope
    private lateinit var cloudSettings: FakeSettingsRepository

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        workManager = WorkManager.getInstance(context)
        credentials = FakeCredentialsProvider()
        cloudSettings = FakeSettingsRepository()
        accountChangeMarker = AccountChangeMarkerStore(context)
        db = Room.inMemoryDatabaseBuilder(context, BacklogiumDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        steamApi = FakeSteamApi()
        generations = FakeGenerations()
        coordinator = PostPlayGenerationCoordinator(generations)
        schedulerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        scheduler = PostPlaySyncScheduler(
            coordinator = coordinator,
            sessionEnds = PlaySessionEndPublisher(),
            sessionEndOutbox = object : SessionEndOutbox {
                override val pendingSessionEnds =
                    kotlinx.coroutines.flow.flowOf(emptyList<PlaySessionEnd>())
                override suspend fun recordSessionEnd(
                    sessionEnd: PlaySessionEnd,
                    nextLiveSession: LiveSessionState,
                ) = Unit
                override suspend fun acknowledgeSessionEnd(sessionEnd: PlaySessionEnd) = Unit
            },
            workEnqueuer = WorkManagerPostPlayWorkEnqueuer(context),
            scope = schedulerScope,
        )
        time = FakeTimeProvider(now = sessionEndAt + 30_000L)
    }

    @After
    fun tearDown() {
        schedulerScope.cancel()
        db.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test
    fun `an increase on the first attempt is recorded once and enqueues no successor`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)

        val result = runAttempt(attempt = 0)

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals("one attempt, one request", 1, steamApi.callCount)

        val session = db.sessionDao().getAll().single()
        assertEquals("the session ends when play did, not at this attempt", sessionEndAt, session.endAt)
        assertEquals(sessionEndAt - 30L * 60 * 1_000, session.startAt)
        assertEquals(30, session.minutes)
        assertEquals(30L, db.playtimeRecoveryDao().contributionsForGame(credentials.steamId, APP_ID).single().authorizedMinutes)
        assertEquals(0L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
        assertEquals(130, db.gameDao().getById(APP_ID)?.lastPlaytime)
        assertEquals(30, db.dailyProgressDao().getByDate(dateOf(lastSyncAt))?.minutesPlayed)

        // Terminating the chain is the absence of an action: nothing to cancel, nothing appended.
        assertEquals(0, pendingAttempts())
    }

    @Test
    fun `long-gap targeted fetch uses cloud placement without moving supplied play instant`() = runTest {
        val longGapStart = sessionEndAt - CloudPresencePlaytimePlacement.MINIMUM_PLACEMENT_PERIOD_MILLIS
        seedLibrary(playtime = 100, syncAt = longGapStart)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        var trigger: CloudReadTrigger? = null
        var periodStart: Long? = null
        var periodEnd: Long? = null
        val reader = CloudPresencePlacementReader { received, startAt, endAt ->
            trigger = received
            periodStart = startAt
            periodEnd = endAt
            CloudPresenceSnapshot(
                windowStart = longGapStart,
                windowEnd = sessionEndAt,
                readAt = sessionEndAt,
                intervals = listOf(
                    CloudPresenceInterval(
                        appId = APP_ID,
                        gameName = "Portal",
                        startAt = longGapStart,
                        endAt = sessionEndAt,
                        ongoing = false,
                        coverage = CloudCoverageState.CONTINUOUS,
                        observedUntil = null,
                        coverageLapseFrom = null,
                        coverageLapseRecoveredAt = null,
                        mayHaveStartedBefore = false,
                    ),
                ),
                current = null,
                observationCount = 1,
                nextPosition = null,
                hasMore = false,
                readerIdentity = CloudReaderIdentity(credentials.steamId, 0L),
            )
        }

        runAttempt(attempt = 0, placementReader = reader)

        val session = db.sessionDao().getAll().single()
        assertEquals(CloudReadTrigger.POST_PLAY, trigger)
        assertEquals(longGapStart, periodStart)
        assertEquals(sessionEndAt, periodEnd)
        assertEquals(longGapStart, session.startAt)
        assertEquals("the target fetch's supplied instant remains authoritative", sessionEndAt, session.endAt)
    }

    @Test
    fun `long-gap targeted fetch still succeeds when optional reader fails`() = runTest {
        val longGapStart = sessionEndAt - CloudPresencePlaytimePlacement.MINIMUM_PLACEMENT_PERIOD_MILLIS
        seedLibrary(playtime = 100, syncAt = longGapStart)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        var reads = 0
        val reader = CloudPresencePlacementReader { _, _, _ ->
            reads++
            error("simulated unavailable reader")
        }

        val result = runAttempt(attempt = 0, placementReader = reader)

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(1, reads)
        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(30L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
    }

    @Test
    fun `short targeted fetch does not consult the optional placement reader`() = runTest {
        val shortGapStart = sessionEndAt - 5L * 60 * 1_000
        seedLibrary(playtime = 100, syncAt = shortGapStart)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 110)
        var reads = 0
        val reader = CloudPresencePlacementReader { _, _, _ ->
            reads++
            null
        }

        runAttempt(attempt = 0, placementReader = reader)

        assertEquals(0, reads)
        assertEquals(sessionEndAt, db.sessionDao().getAll().single().endAt)
        assertEquals(0L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
    }

    @Test
    fun `rejected placement evidence falls back to the full delta and its original date`() = runTest {
        val oldStart = Instant.parse("2026-07-26T23:50:00Z").toEpochMilli()
        seedLibrary(playtime = 100, syncAt = oldStart)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        val reader = CloudPresencePlacementReader { _, _, _ ->
            CloudPresenceSnapshot(
                windowStart = oldStart,
                windowEnd = sessionEndAt,
                readAt = sessionEndAt,
                intervals = listOf(
                    CloudPresenceInterval(
                        appId = APP_ID,
                        gameName = "Portal",
                        startAt = oldStart,
                        endAt = sessionEndAt,
                        ongoing = false,
                        coverage = CloudCoverageState.OBSERVED_UNTIL,
                        observedUntil = sessionEndAt,
                        coverageLapseFrom = oldStart,
                        coverageLapseRecoveredAt = oldStart + 11L * 60 * 1_000,
                        mayHaveStartedBefore = false,
                    ),
                ),
                current = null,
                observationCount = 1,
                nextPosition = null,
                hasMore = false,
                readerIdentity = CloudReaderIdentity(credentials.steamId, 0L),
            )
        }

        runAttempt(attempt = 0, placementReader = reader)

        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(30L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
        assertEquals(30, db.dailyProgressDao().getByDate("2026-07-27")?.minutesPlayed)
    }

    @Test
    fun `post-play rejects stale placement and retires replacement evidence before periodic delta`() = runTest {
        val longGapStart = sessionEndAt - 2L * 60 * 60 * 1_000
        val placementStart = longGapStart + 60L * 60 * 1_000
        val placementEnd = placementStart + 30L * 60 * 1_000
        seedLibrary(playtime = 100, syncAt = longGapStart)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        val pendingDao = db.pendingCloudEvidenceDao()
        pendingDao.upsert(
            PendingCloudInterval(
                account = credentials.steamId,
                generation = 1L,
                appId = APP_ID,
                startAt = placementStart,
                endAt = placementEnd,
                ongoing = false,
                coverage = CloudCoverageState.CONTINUOUS.name,
                observedUntil = null,
                coverageLapseFrom = null,
                coverageLapseRecoveredAt = null,
                mayHaveStartedBefore = false,
                gameName = "Portal",
                windowStart = longGapStart,
            ),
        )
        val reader = CloudPresencePlacementReader { _, _, _ ->
            // The returned A/g snapshot has already been acquired when verification promotes B/g+1.
            val staleSnapshot = CloudPresenceSnapshot(
                windowStart = longGapStart,
                windowEnd = sessionEndAt,
                readAt = sessionEndAt,
                intervals = listOf(
                    CloudPresenceInterval(
                        appId = APP_ID,
                        gameName = "Portal",
                        startAt = placementStart,
                        endAt = placementEnd,
                        ongoing = false,
                        coverage = CloudCoverageState.CONTINUOUS,
                        observedUntil = null,
                        coverageLapseFrom = null,
                        coverageLapseRecoveredAt = null,
                        mayHaveStartedBefore = false,
                    ),
                ),
                current = null,
                observationCount = 1,
                nextPosition = null,
                hasMore = false,
                readerIdentity = CloudReaderIdentity(credentials.steamId, 0L),
            )
            cloudSettings.simulateLegacyGenerationAdvance()
            staleSnapshot
        }

        runAttempt(attempt = 0, placementReader = reader)

        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(30L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
        assertEquals(1L, cloudSettings.cloudReaderGeneration.first())
        assertTrue(
            "the committed post-play baseline retires the replacement reader's earlier interval",
            pendingDao.intervals(credentials.steamId, 1L).none { it.appId == APP_ID },
        )
        assertEquals(
            "post-play does not advance the periodic window",
            longGapStart,
            db.playerProfileDao().get()?.lastSyncAt,
        )

        // The next periodic poll still has a t0-based placement window, but its evidence snapshot
        // can no longer contain B/g+1's interval ending before the t1 post-play baseline.
        val periodicAt = sessionEndAt + 60L * 60 * 1_000
        val remainingBIntervals = pendingDao.intervals(credentials.steamId, 1L).map { interval ->
            CloudPresenceInterval(
                appId = interval.appId,
                gameName = interval.gameName,
                startAt = interval.startAt,
                endAt = interval.endAt,
                ongoing = interval.ongoing,
                coverage = CloudCoverageState.valueOf(interval.coverage),
                observedUntil = interval.observedUntil,
                coverageLapseFrom = interval.coverageLapseFrom,
                coverageLapseRecoveredAt = interval.coverageLapseRecoveredAt,
                mayHaveStartedBefore = interval.mayHaveStartedBefore,
            )
        }
        val periodicCommitter = committer()
        val periodicCommit = periodicCommitter.withValidatedPlacement(
            CloudPresencePlaytimePlacement.Input(
                intervals = remainingBIntervals,
                readerIdentity = CloudReaderIdentity(credentials.steamId, 1L),
            ),
        ) { validatedPlacement, pruningIdentity ->
            db.withTransaction {
                val commit = periodicCommitter.commit(
                    observed = listOf(
                        PlaytimeObservationCommitter.ObservedGame(
                            appId = APP_ID,
                            name = "Portal",
                            iconUrl = "",
                            playtimeForever = 150,
                            playtime2Weeks = 150,
                        ),
                    ),
                    observedPlayAt = periodicAt,
                    syncedAt = periodicAt,
                    placement = validatedPlacement,
                    pruningIdentity = pruningIdentity,
                )
                db.playerProfileDao().updateSyncStatus(lastSyncAt = periodicAt, lastSyncError = null)
                commit
            }
        }

        assertEquals(20, periodicCommit.playedDeltaByAppId[APP_ID])
        assertTrue("later fallback quantity is not appended to a stale synthetic session",
            db.sessionDao().getAll().none { it.appId == APP_ID })
        assertEquals(50L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
    }

    @Test
    fun `a half-hour step seen by a late attempt ends at the known end of play`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 100)
        time.now = sessionEndAt + 60_000L
        runAttempt(attempt = 0)
        time.now = sessionEndAt + 240_000L
        steamApi.answer = observation(playtimeForever = 130)
        runAttempt(attempt = 1)

        val session = db.sessionDao().getAll().single()
        assertEquals(sessionEndAt - 30L * 60 * 1_000, session.startAt)
        assertEquals(sessionEndAt, session.endAt)
        assertEquals(30, session.minutes)
        assertEquals(0L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
        assertEquals(30, db.dailyProgressDao().getByDate(dateOf(sessionEndAt))?.minutesPlayed)
    }

    @Test
    fun `an increase seen by a late attempt keeps its known date without inventing a session`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 100)

        runAttempt(attempt = 0)
        runAttempt(attempt = 1)
        // Eight minutes after the play, Steam finally publishes it.
        time.now = sessionEndAt + 480_000L
        steamApi.answer = observation(playtimeForever = 145)
        runAttempt(attempt = 2)

        assertEquals("three attempts, three requests, no fourth", 3, steamApi.callCount)
        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(45L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
    }

    @Test
    fun `a schedule that observes nothing exhausts quietly and never asks for a retry`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 100)

        var last: ListenableWorker.Result? = null
        repeat(PostPlaySyncScheduler.ATTEMPT_COUNT) { attempt ->
            last = runAttempt(attempt = attempt)
        }

        assertEquals(PostPlaySyncScheduler.ATTEMPT_COUNT, steamApi.callCount)
        assertTrue(
            "an exhausted schedule is an ordinary outcome; a retry would re-run a concluded schedule",
            last is ListenableWorker.Result.Success,
        )
        assertTrue("a zero-minute session records nothing", db.sessionDao().getAll().isEmpty())
        // Three successors across four attempts — the last attempt appends nothing.
        assertEquals(PostPlaySyncScheduler.ATTEMPT_COUNT - 1, pendingAttempts())
    }

    @Test
    fun `a response naming a different game attributes nothing`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(appId = 999L, playtimeForever = 500)

        runAttempt(attempt = 0)

        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals("the stored baseline is untouched", 100, db.gameDao().getById(APP_ID)?.lastPlaytime)
        assertEquals(100, db.gameDao().getById(APP_ID)?.playtimeForever)
        // Unproductive, so the schedule carries on.
        assertEquals(1, pendingAttempts())
    }

    @Test
    fun `the requested game is selected when it is not the first recent game`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answers = listOf(
            observation(appId = 999L, playtimeForever = 500),
            observation(playtimeForever = 130),
        )

        runAttempt(attempt = 0)

        assertEquals(RecentPlaytimeRepository.RECENT_GAME_COUNT, steamApi.requestedCount)
        assertEquals(30, db.sessionDao().getAll().single().minutes)
        assertEquals(0L, db.playtimeRecoveryDao().sumActiveDatedMinutes(credentials.steamId, APP_ID))
        assertEquals(130, db.gameDao().getById(APP_ID)?.lastPlaytime)
        assertEquals(0, pendingAttempts())
    }

    @Test
    fun `an increase already committed by the periodic poll is not credited twice`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)

        // The periodic poll gets there first, through the same commit path.
        committer().commit(
            observed = listOf(
                PlaytimeObservationCommitter.ObservedGame(
                    appId = APP_ID,
                    name = "Portal",
                    iconUrl = "icon",
                    playtimeForever = 130,
                    playtime2Weeks = 130,
                ),
            ),
            observedPlayAt = sessionEndAt,
            syncedAt = sessionEndAt,
        )
        val afterPoll = db.sessionDao().getAll()
        val creditedAfterPoll = db.dailyProgressDao().getByDate(dateOf(lastSyncAt))?.minutesPlayed

        steamApi.answer = observation(playtimeForever = 130)
        runAttempt(attempt = 0)

        assertEquals(
            "the same increase must not become a second session; the attempt only closes the first",
            afterPoll.map { it.copy(open = false, openAppId = null) },
            db.sessionDao().getAll(),
        )
        assertEquals(
            "the same increase must not be credited twice",
            creditedAfterPoll,
            db.dailyProgressDao().getByDate(dateOf(lastSyncAt))?.minutesPlayed,
        )
        assertEquals(30, creditedAfterPoll)
    }

    @Test
    fun `a playtime decrease emits no session and no negative playtime`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 40)

        runAttempt(attempt = 0)

        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(
            "a decrease keeps the higher baseline so it cannot later double-count",
            100,
            db.gameDao().getById(APP_ID)?.lastPlaytime,
        )
        assertNull(db.dailyProgressDao().getByDate(dateOf(lastSyncAt)))
    }

    @Test
    fun `a failed request leaves stored data alone and does not end the schedule early`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.failWith = java.io.IOException("no network")

        val result = runAttempt(attempt = 0)

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(100, db.gameDao().getById(APP_ID)?.lastPlaytime)
        assertEquals("the schedule continues rather than aborting", 1, pendingAttempts())
    }

    @Test
    fun `a pending account change prevents an old post-play attempt from fetching`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        accountChangeMarker.markPending("account-b")

        try {
            val result = runAttempt(attempt = 0)

            assertTrue(result is ListenableWorker.Result.Success)
            assertEquals("the durable reset barrier stops old work before the request", 0, steamApi.callCount)
            assertTrue(db.sessionDao().getAll().isEmpty())
            assertEquals(0, pendingAttempts())
        } finally {
            accountChangeMarker.clear()
        }
    }

    @Test
    fun `an account switch during fetch prevents the old attempt from committing or appending`() =
        runTest {
            seedLibrary(playtime = 100)
            generations.set(APP_ID, 1L)
            steamApi.answer = observation(playtimeForever = 130)
            steamApi.onCall = { credentials.steamId = "account-b" }

            runAttempt(attempt = 0)

            assertEquals("the old schedule may finish its request but cannot write", 1, steamApi.callCount)
            assertTrue(db.sessionDao().getAll().isEmpty())
            assertEquals(100, db.gameDao().getById(APP_ID)?.lastPlaytime)
            assertEquals(0, pendingAttempts())
        }

    @Test
    fun `an attempt superseded before it runs spends no request`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 2L)
        steamApi.answer = observation(playtimeForever = 130)

        val result = runAttempt(attempt = 0, generation = 1L)

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals("a concluded schedule must not pay for an attempt", 0, steamApi.callCount)
        assertTrue(db.sessionDao().getAll().isEmpty())
        assertEquals(0, pendingAttempts())
    }

    @Test
    fun `an increase observed after being superseded mid-flight is discarded`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 130)
        // The player quit the same game again while this attempt's request was in flight.
        steamApi.onCall = { generations.set(APP_ID, 2L) }

        runAttempt(attempt = 0, generation = 1L)

        assertTrue(
            "a superseded attempt must not commit, even holding an increase",
            db.sessionDao().getAll().isEmpty(),
        )
        assertEquals(100, db.gameDao().getById(APP_ID)?.lastPlaytime)
        assertEquals("and must not append into the schedule that replaced it", 0, pendingAttempts())
    }

    @Test
    fun `a no-increase attempt superseded mid-flight appends no successor`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 100)
        steamApi.onCall = { generations.set(APP_ID, 2L) }

        runAttempt(attempt = 0, generation = 1L)

        assertEquals(0, pendingAttempts())
        assertTrue(db.sessionDao().getAll().isEmpty())
    }

    @Test
    fun `every attempt is recorded as its own run, naming the game it was scoped to`() = runTest {
        seedLibrary(playtime = 100)
        generations.set(APP_ID, 1L)
        steamApi.answer = observation(playtimeForever = 100)

        repeat(PostPlaySyncScheduler.ATTEMPT_COUNT) { attempt -> runAttempt(attempt = attempt) }

        val runs = db.diagnosticsDao().observeRuns().first()
        assertEquals(
            "an attempt that observed nothing must still be recorded — a schedule that found " +
                "nothing has to be attributable rather than silent",
            PostPlaySyncScheduler.ATTEMPT_COUNT,
            runs.size,
        )
        assertTrue(runs.all { it.trigger.startsWith("post_play:$APP_ID") })
        assertEquals(
            (1..PostPlaySyncScheduler.ATTEMPT_COUNT).map { "post_play:$APP_ID#$it" }.toSet(),
            runs.map { it.trigger }.toSet(),
        )
    }

    private suspend fun runAttempt(
        attempt: Int,
        generation: Long = 1L,
        placementReader: CloudPresencePlacementReader = CloudPresencePlacementReader { _, _, _ -> null },
    ): ListenableWorker.Result = buildWorker(
        attempt = attempt,
        generation = generation,
        placementReader = placementReader,
    ).doWork()

    private fun buildWorker(
        attempt: Int,
        generation: Long,
        placementReader: CloudPresencePlacementReader = CloudPresencePlacementReader { _, _, _ -> null },
    ): PostPlaySyncWorker {
        val derivedWrites = DerivedStateWriteCoordinator()
        val updater = GamificationUpdater(
            db.sessionDao(), db.dailyProgressDao(), db.playerProfileDao(), db.hltbDataDao(),
            db.achievementDao(), db.gameDao(), db.hiddenGameDao(),
        )
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ) = PostPlaySyncWorker(
                appContext = appContext,
                params = workerParameters,
                recentPlaytime = RecentPlaytimeRepository(steamApi, FakeCredentialsProvider()),
                database = db,
                gameDao = db.gameDao(),
                profileDao = db.playerProfileDao(),
                committer = committer(),
                derivedStateWriter = SyncDerivedStateWriter(
                    settings = settingsFixture.create(),
                    gamificationUpdater = updater,
                    derivedStateWrites = derivedWrites,
                ),
                generations = coordinator,
                scheduler = scheduler,
                diagnostics = SyncRunRecorder(db.diagnosticsDao(), time),
                time = time,
                syncCoordinator = SteamSyncCoordinator(),
                credentials = credentials,
                accountChangeMarker = accountChangeMarker,
                cloudPresencePlacementReader = placementReader,
                unknownTimeMaterializer = UnknownTimeMaterializer(
                    db, db.playtimeRecoveryDao(), RecoveryDailyCreditCoordinator(db.dailyProgressDao()),
                ),
                recoveryDerivedFinalizer = RecoveryDerivedFinalizer(
                    db.playtimeRecoveryDao(),
                    derivedWrites,
                    GamificationRecoveryDerivedCompute(updater),
                ),
                recoveryPlacementReconciler = RecoveryPlacementReconcileUseCase(
                    recoveryDao = db.playtimeRecoveryDao(),
                    sessionDao = db.sessionDao(),
                    dailyCredit = RecoveryDailyCreditCoordinator(db.dailyProgressDao()),
                    settings = FakeSettingsRepository(),
                    gamificationUpdater = updater,
                    time = time,
                    syncCoordinator = SteamSyncCoordinator(),
                    derivedStateWrites = derivedWrites,
                    transaction = RoomDatabaseTransactionScope(db),
                ),
                recoveryReadStatus = RecoveryReadStatusStore(context),
            )
        }
        return TestListenableWorkerBuilder<PostPlaySyncWorker>(
            context,
            inputData = workDataOf(
                PostPlaySyncWorker.KEY_APP_ID to APP_ID,
                PostPlaySyncWorker.KEY_ATTEMPT to attempt,
                PostPlaySyncWorker.KEY_SESSION_END_AT to sessionEndAt,
                PostPlaySyncWorker.KEY_GENERATION to generation,
                PostPlaySyncWorker.KEY_STEAM_ID to credentials.steamId,
            ),
        ).setWorkerFactory(factory).build()
    }

    private fun committer() = PlaytimeObservationCommitter(
        gameDao = db.gameDao(),
        sessionDao = db.sessionDao(),
        dailyProgressDao = db.dailyProgressDao(),
        profileDao = db.playerProfileDao(),
        hiddenGameDao = db.hiddenGameDao(),
        differ = SessionDiffer(),
        time = time,
        sessionActionWriter = SessionActionWriter(
            sessionDao = db.sessionDao(),
            dailyProgressDao = db.dailyProgressDao(),
            hiddenGameDao = db.hiddenGameDao(),
            time = time,
        ),
        recoveryAdapter = PlaytimeRecoveryCommitAdapter(db.playtimeRecoveryDao(), db.sessionDao()),
        pendingEvidencePruner = CloudPendingEvidencePruner(
            dao = db.pendingCloudEvidenceDao(),
            credentials = credentials,
            settings = cloudSettings,
            readerStateMutex = CloudReaderStateMutex(),
        ),
    )

    /** A library with one game already baselined, and a poll history to diff against. */
    private suspend fun seedLibrary(playtime: Int, syncAt: Long = lastSyncAt) {
        db.gameDao().upsert(
            Game(
                appId = APP_ID,
                name = "Portal",
                iconUrl = "icon",
                playtimeForever = playtime,
                playtime2Weeks = playtime,
                lastPlaytime = playtime,
                lastSyncedAt = syncAt,
            ),
        )
        db.playerProfileDao().upsert(
            com.example.backlogium.data.local.entity.PlayerProfile(
                steamId = credentials.steamId,
                lastSyncAt = syncAt,
            ),
        )
    }

    /** Attempts sitting in WorkManager for this game — successors that were actually appended. */
    private fun pendingAttempts(): Int = workManager
        .getWorkInfosForUniqueWork(PostPlaySyncScheduler.uniqueWorkName(APP_ID))
        .get()
        .count { it.state != WorkInfo.State.CANCELLED }

    private fun dateOf(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString()

    private fun observation(appId: Long = APP_ID, playtimeForever: Int) = RecentlyPlayedGameDto(
        appid = appId,
        name = "Portal",
        playtimeForever = playtimeForever,
        playtime2Weeks = playtimeForever,
    )

    private class FakeGenerations : PostPlayGenerations {
        private val values = mutableMapOf<Long, Long>()
        fun set(appId: Long, generation: Long) { values[appId] = generation }
        override suspend fun advance(appId: Long): Long {
            val next = (values[appId] ?: 0L) + 1
            values[appId] = next
            return next
        }

        override suspend fun current(appId: Long): Long = values[appId] ?: 0L
    }

    private class FakeCredentialsProvider(var steamId: String = "account-a") : CredentialsProvider {
        override suspend fun currentCredentials() =
            CredentialsState.Configured(apiKey = "key", steamId = steamId)
    }

    /** Only the recently-played endpoint is reachable; anything else is a test failure. */
    private class FakeSteamApi : SteamApi {
        override suspend fun getWishlist(
            steamId: String,
            scope: SyncRunRecorder.RunScope?,
        ): WishlistResponse = error("the wishlist is not part of this test")

        override suspend fun getStoreItems(
            inputJson: String,
            scope: SyncRunRecorder.RunScope?,
        ): StoreItemsResponse = error("store items are not part of this test")

        var answer: RecentlyPlayedGameDto? = null
        var answers: List<RecentlyPlayedGameDto>? = null
        var failWith: Exception? = null
        var onCall: (() -> Unit)? = null
        var callCount = 0
        var requestedCount: Int? = null

        override suspend fun getRecentlyPlayedGames(
            key: String,
            steamId: String,
            count: Int,
            scope: SyncRunRecorder.RunScope?,
        ): RecentlyPlayedGamesResponse {
            callCount++
            requestedCount = count
            onCall?.invoke()
            failWith?.let { throw it }
            val games = answers ?: answer?.let { listOf(it) } ?: emptyList()
            return RecentlyPlayedGamesResponse(RecentlyPlayedGamesResult(games.size, games))
        }

        override suspend fun getOwnedGames(
            key: String,
            steamId: String,
            includeAppInfo: Int,
            includePlayedFreeGames: Int,
            scope: SyncRunRecorder.RunScope?,
        ): OwnedGamesResponse = error("the targeted fetch must not read the library")

        override suspend fun getSteamLevel(
            key: String,
            steamId: String,
            scope: SyncRunRecorder.RunScope?,
        ): SteamLevelResponse = error("not used")

        override suspend fun getPlayerSummaries(
            key: String,
            steamIds: String,
            scope: SyncRunRecorder.RunScope?,
        ): PlayerSummariesResponse = error("not used")

        override suspend fun getPlayerAchievements(
            key: String,
            steamId: String,
            appId: Long,
            scope: SyncRunRecorder.RunScope?,
        ): PlayerAchievementsResponse = error("not used")

        override suspend fun getGlobalAchievementPercentages(
            gameId: Long,
            scope: SyncRunRecorder.RunScope?,
        ): GlobalAchievementPercentagesResponse = error("not used")

        override suspend fun getSchemaForGame(
            key: String,
            appId: Long,
            scope: SyncRunRecorder.RunScope?,
        ): GameSchemaResponse = error("not used")

        override suspend fun resolveVanityUrl(key: String, vanityUrl: String): ResolveVanityResponse =
            error("not used")

        override suspend fun getNumberOfCurrentPlayers(appId: Long): CurrentPlayersResponse =
            error("not used")
    }

    private class FakeTimeProvider(var now: Long) : TimeProvider {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-07-27")
    }

    private companion object {
        const val APP_ID = 440L
    }
}
