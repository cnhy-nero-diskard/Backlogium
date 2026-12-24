package com.example.backlogium.domain

import androidx.room.Room
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.PlaytimeContribution
import com.example.backlogium.data.local.entity.RecoveryAllocationMethods
import com.example.backlogium.data.local.entity.RecoveryEvidenceQuality
import com.example.backlogium.data.local.entity.RecoveryProvenance
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.TimedContributionPlacement
import com.example.backlogium.data.local.entity.TimingInformedSteamPlayState
import com.example.backlogium.data.local.entity.UnknownTimeAllocation
import com.example.backlogium.data.local.entity.UnknownTimeAllocationRecipe
import com.example.backlogium.data.local.recovery.PlaytimeRecoveryIdentity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Converts estimates stored before the reporting-step rule, against the real Room schema. */
@RunWith(RobolectricTestRunner::class)
class EarlierEstimatePlacementUseCaseTest {
    private lateinit var db: BacklogiumDatabase
    private lateinit var useCase: EarlierEstimatePlacementUseCase
    private val dao get() = db.playtimeRecoveryDao()

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
        ).allowMainThreadQueries().build()
        db.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        db.gameDao().upsert(Game(GAME, "Fixture", "", 0, 0, 0))
        useCase = EarlierEstimatePlacementUseCase(dao, db.sessionDao(), FixedTime, RoomDatabaseTransactionScope(db))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun anEstimateBecomesASessionDirectlyBeforeTheEvidencePlacedOne() = runBlocking {
        val id = seed(evidence = 15, estimate = 15, goal = true)

        assertEquals(1, useCase.placeWhileLocked(ACCOUNT))

        val (step, evidence) = db.sessionDao().getAll().sortedBy { it.startAt }
        assertEquals(at("09:45") to at("10:00"), step.startAt to step.endAt)
        assertEquals(15, step.minutes)
        assertFalse(step.open)
        assertEquals(TimingInformedSteamPlayState.NONE, step.timingInformedSteamPlay)
        assertEquals("the existing row keeps its boundaries", at("10:00") to at("10:15"), evidence.startAt to evidence.endAt)
        assertTrue(dao.activeAllocations(id).isEmpty())
        val share = dao.activeTimedSharesForSession(step.id).single()
        assertEquals(RecoveryEvidenceQuality.ESTIMATE, share.evidenceQuality)
        assertEquals(DATE, share.creditedDate)
        assertTrue(share.goalAtCredit)
        assertEquals(15L, dao.activeTimedSharesForSession(evidence.id).single().minutes)
        assertTrue(dao.validateGraph(id))
        assertEquals(30, db.sessionDao().creditedMinutesByGame().single().minutes)
        assertEquals(null, db.dailyProgressDao().getByDate(DATE))
        assertTrue(dao.pendingFinalization(ACCOUNT).isEmpty())
    }

    @Test
    fun recordedPlayLeavesRoomForOnlyPartOfTheEstimate() = runBlocking {
        val id = seed(evidence = 15, estimate = 15)
        db.sessionDao().insert(session("09:00", "09:55", 55))

        assertEquals(1, useCase.placeWhileLocked(ACCOUNT))

        val step = db.sessionDao().getAll().single { it.endAt == at("10:00") }
        assertEquals(at("09:55"), step.startAt)
        assertEquals(5, step.minutes)
        val left = dao.activeAllocations(id).single()
        assertEquals(10L to DATE, left.minutes to left.date)
        assertTrue(dao.validateGraph(id))
        assertEquals("the leftover has no room and must not be revised again", 0, useCase.placeWhileLocked(ACCOUNT))
    }

    @Test
    fun repeatedRunsChangeNothing() = runBlocking {
        val id = seed(evidence = 15, estimate = 15)
        useCase.placeWhileLocked(ACCOUNT)
        val sessions = db.sessionDao().getAll()
        val revision = dao.contribution(id)!!.revision

        assertEquals(0, useCase.placeWhileLocked(ACCOUNT))

        assertEquals(sessions, db.sessionDao().getAll())
        assertEquals(revision, dao.contribution(id)!!.revision)
    }

    @Test
    fun aMaterializedSingleDayRecipeIsRemovedWithItsEstimate() = runBlocking {
        val id = seed(evidence = 0, estimate = 30, recipe = true)
        assertEquals(1, useCase.placeWhileLocked(ACCOUNT))
        assertEquals(null, dao.recipe(id))
        assertEquals(at("09:45") to at("10:15"), db.sessionDao().getAll().single().let { it.startAt to it.endAt })
        assertTrue(dao.validateGraph(id))
    }

    @Test
    fun estimatesThatDoNotQualifyAreLeftUnchanged() = runBlocking {
        seed(from = 0, evidence = 0, estimate = 30, protected = true)
        seed(from = 100, evidence = 0, estimate = 30, windowEnd = "10:31")
        seed(from = 200, evidence = 0, estimate = 47)
        seed(from = 300, evidence = 0, estimate = 30, date = "2026-09-01")
        val pendingOnce = seed(from = 400, evidence = 0, estimate = 30)
        dao.insertAllocations(listOf(allocation(pendingOnce, 1, null, 30L).copy(superseded = true)))
        val before = db.sessionDao().getAll()

        assertEquals(0, useCase.placeWhileLocked(ACCOUNT))

        assertEquals(before, db.sessionDao().getAll())
        assertTrue(dao.contributionsForGame(ACCOUNT, GAME).all { it.revision == 1L })
    }

    @Test
    fun anotherAccountsEstimatesAreIgnored() = runBlocking {
        seed(evidence = 0, estimate = 30)
        db.playerProfileDao().upsert(PlayerProfile(steamId = "other"))
        assertEquals(0, useCase.placeWhileLocked(ACCOUNT))
        assertTrue(db.sessionDao().getAll().isEmpty())
    }

    @Test
    fun anInterruptedConversionLeavesThatIncreaseUntouchedAndTheOthersConverted() = runBlocking {
        val broken = seed(from = 0, evidence = 0, estimate = 30)
        val fine = seed(from = 100, evidence = 0, estimate = 30, windowStart = "14:00", windowEnd = "14:15")
        val sql = db.openHelper.writableDatabase
        sql.execSQL(
            "CREATE TRIGGER fixture_stop BEFORE INSERT ON recovery_journal " +
                "WHEN NEW.contributionId = '$broken' BEGIN SELECT RAISE(ABORT, 'fixture stop'); END",
        )

        assertEquals(1, useCase.placeWhileLocked(ACCOUNT))

        assertEquals(1L, dao.contribution(broken)!!.revision)
        assertEquals(30L, dao.activeAllocations(broken).single().minutes)
        assertEquals(at("13:45"), db.sessionDao().getAll().single().startAt)
        assertTrue(dao.activeAllocations(fine).isEmpty())

        sql.execSQL("DROP TRIGGER fixture_stop")
        assertEquals(1, useCase.placeWhileLocked(ACCOUNT))
        assertEquals(2, db.sessionDao().getAll().size)
        assertEquals(60, db.sessionDao().creditedMinutesByGame().single().minutes)
    }

    private suspend fun seed(
        from: Long = 500,
        evidence: Long,
        estimate: Long,
        windowStart: String = "10:00",
        windowEnd: String = "10:15",
        date: String = DATE,
        protected: Boolean = false,
        goal: Boolean = false,
        recipe: Boolean = false,
    ): String {
        val to = from + evidence + estimate
        val id = PlaytimeRecoveryIdentity.contributionId(ACCOUNT, GAME, 1L, from, to)
        val sessionId = if (evidence == 0L) null else {
            db.sessionDao().insert(session(windowStart, windowEnd, evidence.toInt()))
        }
        dao.commitAllocatedGraph(
            contribution = PlaytimeContribution(
                contributionId = id, account = ACCOUNT, appId = GAME, baselineEpoch = 1L,
                fromMinutes = from, toMinutes = to, authorizedMinutes = to - from,
                windowStartAt = at(windowStart), windowEndAt = at(windowEnd), revision = 1L,
                provenance = RecoveryProvenance.RETROACTIVE_PLAY, zone = "UTC", createdAt = 0L,
            ),
            timed = listOfNotNull(sessionId?.let {
                TimedContributionPlacement(
                    placementId = "$id:1:t", contributionId = id, account = ACCOUNT, appId = GAME,
                    revision = 1L, sessionId = it, minutes = evidence, creditedDate = date, zone = "UTC",
                    evidenceIdentity = "local|${at(windowStart)}|${at(windowEnd)}",
                    evidenceQuality = RecoveryEvidenceQuality.LOCAL, goalAtCredit = goal, createdAt = 0L,
                )
            }),
            allocations = listOf(
                allocation(id, 1L, date, estimate).copy(protected = protected, goalAtCredit = goal),
            ),
            recipe = if (!recipe) null else UnknownTimeAllocationRecipe(
                contributionId = id, account = ACCOUNT, appId = GAME, revision = 1L,
                method = RecoveryAllocationMethods.SINGLE_DAY, quotient = estimate, remainderCount = 0L,
                dateStart = date, dateEnd = date, eligibleCount = 1, zone = "UTC",
                materializedMinutes = estimate, materializedThroughDate = date, updatedAt = 0L,
            ),
        )
        return id
    }

    private fun allocation(id: String, revision: Long, date: String?, minutes: Long) = UnknownTimeAllocation(
        placementId = PlaytimeRecoveryIdentity.allocationPlacementId(id, revision, date),
        contributionId = id, account = ACCOUNT, appId = GAME, revision = revision, date = date,
        minutes = minutes, method = RecoveryAllocationMethods.SINGLE_DAY, zone = "UTC",
        pendingDate = date == null, createdAt = 0L,
    )

    private fun session(from: String, to: String, minutes: Int) =
        Session(appId = GAME, startAt = at(from), endAt = at(to), minutes = minutes, open = false)

    private fun at(time: String): Long = Instant.parse("${DATE}T$time:00Z").toEpochMilli()

    private object FixedTime : TimeProvider {
        override fun nowMillis(): Long = Instant.parse("2026-09-06T12:00:00Z").toEpochMilli()
        override fun zone(): ZoneOffset = ZoneOffset.UTC
        override fun today(): LocalDate = LocalDate.of(2026, 9, 6)
    }

    private companion object {
        const val ACCOUNT = "76561198000000000"
        const val GAME = 440L
        const val DATE = "2026-09-02"
    }
}
