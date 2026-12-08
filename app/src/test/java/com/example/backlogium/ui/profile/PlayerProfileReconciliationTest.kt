package com.example.backlogium.ui.profile

import com.example.backlogium.data.local.entity.PlaytimeContribution
import com.example.backlogium.data.local.entity.RecoveryAllocationMethods
import com.example.backlogium.data.local.entity.RecoveryProvenance
import com.example.backlogium.data.local.entity.UnknownTimeAllocation
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.GameSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.ui.analytics.AnalyticsUiState
import com.example.backlogium.ui.home.HomeUiState
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * "The same number on every surface": the profile ViewModel against the live Home and Analytics
 * ViewModels, over one database.
 *
 * Comparing against the ViewModels rather than the shared helpers is deliberate. A later change to
 * either side — a new overlay on Home's quest, a different clip on Analytics' window — breaks this
 * test instead of letting the profile drift quietly. The fixtures cover the cases where a naive
 * per-day sum would disagree with the ledger: shared-game presence, recovery allocations, a window
 * clipped by the first tracked date, and undated credit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerProfileReconciliationTest {
    @get:Rule val settingsFixture = SettingsDataStoreRule()

    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private lateinit var env: PlayerProfileTestEnvironment
    private val today: LocalDate get() = env.today

    @Before fun setUp() {
        Dispatchers.setMain(main)
        env = PlayerProfileTestEnvironment(settingsFixture.create())
    }

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
        main.close()
    }

    @Test fun progressionAndTodaysQuestEqualHome() = runBlocking {
        seedLedger()
        val home = env.homeViewModel().uiState.await { it.homeSettled() }
        val profile = env.profileViewModel().uiState.ready { it.quest?.met == true }

        val progression = requireNotNull(profile.hero.progression)
        assertEquals(home.level, progression.level)
        assertEquals(home.xpIntoLevel, progression.xpIntoLevel)
        assertEquals(home.xpForNext, progression.xpForNext)
        assertEquals(home.totalXp, progression.totalXp)
        assertEquals(home.currentStreak, progression.currentStreak)
        assertEquals(home.longestStreak, progression.longestStreak)
        val quest = requireNotNull(profile.quest)
        assertEquals(home.todayMinutes, quest.minutesPlayed)
        assertEquals(home.questThreshold, quest.goalMinutes)
        assertEquals(home.questMet, quest.met)
        assertEquals(home.dailyActivity?.questMet == null, quest.creditUnavailable)
    }

    @Test fun creditUnavailableMatchesHome() = runBlocking {
        // No stored row for today: the day's activity loads without an outcome.
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        val home = env.homeViewModel().uiState.await { it.dailyActivity != null && !it.loading }
        val profile = env.profileViewModel().uiState.ready { it.quest?.creditUnavailable == true }

        assertEquals(home.dailyActivity?.questMet == null, requireNotNull(profile.quest).creditUnavailable)
        assertEquals(home.questMet, profile.quest?.met)
    }

    @Test fun thirtyDaysEqualAnalyticsThirtyDayWindowEndingToday() = runBlocking {
        seedLedger()
        val analytics = env.analyticsViewModel().uiState.await { it.analyticsSettled() }
        val profile = env.profileViewModel().uiState.ready { it.activity != null }
        val activity = requireNotNull(profile.activity)

        assertEquals(AnalyticsWindowLength.THIRTY_DAYS, analytics.window.length)
        assertEquals(analytics.dailyMinutes.sumOf { it.minutes }, activity.trackedMinutes)
        assertEquals(analytics.dailyMinutes.count { it.minutes > 0 }, activity.activeDays)
        assertEquals(analytics.questMetDaysCount, activity.questMetDays)
        assertEquals(analytics.dailyMinutes.first().date, activity.start)
        assertEquals(analytics.dailyMinutes.last().date, activity.endInclusive)
        assertEquals(analytics.playtimeProvenance, activity.provenance)

        // The fixtures exercise every case the ledger handles differently from a daily sum.
        assertTrue("window is clipped to the first tracked date", activity.clipped)
        assertEquals(FIRST_TRACKED_DAYS_AGO, today.toEpochDay() - activity.start.toEpochDay())
        assertTrue("shared-game presence is in the mix", activity.includesSharedPlay)
        assertTrue(analytics.familySharedMinutes > 0)
        assertTrue("a recovery allocation is in the total", activity.provenance.estimatedMinutes > 0)
        assertEquals(DATED_MINUTES, activity.trackedMinutes)
        // Undated credit is outside every dated window yet still part of the credited quantity
        // that XP is computed from.
        assertEquals(PENDING_MINUTES, analytics.pendingDateUnknownMinutes)
        assertEquals(DATED_OWNED_MINUTES + PENDING_MINUTES, env.sessions.trackedMinutesByGame.first()[OWNED])
    }

    /**
     * An owned game with sessions, a recovery allocation and undated credit; a family-shared game
     * played through shared presence; tracking that began inside the 30 days.
     */
    private suspend fun seedLedger() {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, totalXp = 9_876, currentStreak = 3, longestStreak = 11)
        env.seedGame(OWNED, "Owned")
        env.seedGame(SHARED, "Borrowed", GameSource.FAMILY_SHARED)
        env.seedSession(OWNED, today.minusDays(FIRST_TRACKED_DAYS_AGO), 40)
        env.seedSession(OWNED, today, 35)
        env.seedSession(SHARED, today.minusDays(2), 25, shared = true)
        env.seedDay(today.minusDays(FIRST_TRACKED_DAYS_AGO), 40, questMet = true)
        env.seedDay(today.minusDays(2), 25, questMet = false)
        env.seedDay(today, 35, questMet = true)
        val recovery = env.db.playtimeRecoveryDao()
        // Consecutive Steam-counter ranges: a funded contribution never overlaps another.
        recovery.insertContribution(contribution("dated", from = 0, minutes = ALLOCATED_MINUTES))
        recovery.insertContribution(contribution("undated", from = ALLOCATED_MINUTES, minutes = PENDING_MINUTES.toLong()))
        recovery.insertAllocations(
            listOf(
                UnknownTimeAllocation(
                    placementId = "dated-leaf", contributionId = "dated", account = ACCOUNT, appId = OWNED,
                    revision = 1L, date = today.minusDays(5).toString(), minutes = ALLOCATED_MINUTES,
                    method = RecoveryAllocationMethods.SINGLE_DAY, zone = "UTC", pendingDate = false, createdAt = 0L,
                ),
                UnknownTimeAllocation(
                    placementId = "undated-leaf", contributionId = "undated", account = ACCOUNT, appId = OWNED,
                    revision = 1L, date = null, minutes = PENDING_MINUTES.toLong(),
                    method = RecoveryAllocationMethods.PENDING_DATE_UNKNOWN, pendingDate = true, createdAt = 0L,
                ),
            ),
        )
    }

    private fun contribution(id: String, from: Long, minutes: Long) = PlaytimeContribution(
        contributionId = id, account = ACCOUNT, appId = OWNED, baselineEpoch = 1L,
        fromMinutes = from, toMinutes = from + minutes, windowEndAt = 0L,
        authorizedMinutes = minutes, revision = 1L,
        provenance = RecoveryProvenance.RETROACTIVE_PLAY, createdAt = 0L,
    )

    private fun HomeUiState.homeSettled() = !loading && configured && dailyActivity != null && questMet

    private fun AnalyticsUiState.analyticsSettled() =
        !loading && !updating && configured && accountId == ACCOUNT && dailyMinutes.isNotEmpty() &&
            dailyMinutes.last().date == today && dailyMinutes.sumOf { it.minutes } == DATED_MINUTES

    private companion object {
        const val ACCOUNT = PlayerProfileViewModelTest.ACCOUNT
        const val OWNED = 10L
        const val SHARED = 20L
        const val FIRST_TRACKED_DAYS_AGO = 12L
        const val ALLOCATED_MINUTES = 30L
        const val PENDING_MINUTES = 45
        const val DATED_OWNED_MINUTES = 40 + 35 + ALLOCATED_MINUTES.toInt()
        const val DATED_MINUTES = DATED_OWNED_MINUTES + 25
    }
}
