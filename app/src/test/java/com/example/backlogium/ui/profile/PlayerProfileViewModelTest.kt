package com.example.backlogium.ui.profile

import com.example.backlogium.domain.backlogiumLevelState
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.test.SettingsDataStoreRule
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The player profile's state over the real repository stack, offline.
 *
 * The main dispatcher is a real thread rather than a virtual-time scheduler: the profile follows
 * the calendar with a delay until local midnight, and Room resumes on its own executors, so a
 * virtual clock would either skip the midnight wait or race the database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerProfileViewModelTest {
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

    @Test fun populatedProfileShowsHeroProgressionQuestActivityAndHighlights() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, totalXp = 12_345, currentStreak = 4, longestStreak = 9)
        env.seedGame(10, "Owned Quest")
        env.seedSession(10, today, 45)
        env.seedDay(today, 45, questMet = true)
        env.seedSession(10, today.minusDays(3), 20)
        env.seedDay(today.minusDays(3), 20, questMet = false)
        env.seedUnlock(10, "RARE_ONE", noonOf(today.minusDays(2)), 1.5, "https://icons.example/rare.jpg")
        env.seedUnlock(10, "COMMON_ONE", noonOf(today), 60.0, "https://icons.example/common.jpg")

        val state = env.profileViewModel().uiState.ready { it.activity != null && it.highlights != null }

        val expected = backlogiumLevelState(12_345, RuleConfig())
        assertEquals("Fixture Player", state.hero.personaName)
        assertEquals("https://avatars.example/fixture.jpg", state.hero.avatarUrl)
        with(requireNotNull(state.hero.progression)) {
            assertEquals(expected.level, level)
            assertEquals(expected.xpIntoLevel, xpIntoLevel)
            assertEquals(expected.xpForNext, xpForNext)
            assertEquals(4, currentStreak)
            assertEquals(9, longestStreak)
            assertFalse(includesImportedHistory)
            assertTrue(todayCounted)
        }
        assertTrue(state.freshness is ProfileFreshness.Synced)
        assertEquals(ProfileQuest(45, RuleConfig().questThresholdMin, RuleConfig().questMode, met = true, creditUnavailable = false), state.quest)
        with(requireNotNull(state.activity)) {
            assertEquals(today, endInclusive)
            assertEquals(65, trackedMinutes)
            assertEquals(2, activeDays)
            assertEquals(1, questMetDays)
            assertFalse(includesSharedPlay)
        }
        with(requireNotNull(state.highlights)) {
            assertEquals("RARE_ONE", rarest?.achievementName)
            assertEquals("https://icons.example/rare.jpg", rarest?.iconUrl)
            assertEquals(listOf("COMMON_ONE", "RARE_ONE"), recent.map { it.achievementName })
            assertEquals(listOf("https://icons.example/common.jpg", "https://icons.example/rare.jpg"), recent.map { it.iconUrl })
        }
    }

    @Test fun aHiddenGamesPlayIsLeftOutOfTheThirtyDays() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        env.seedGame(10, "Visible")
        env.seedGame(99, "Hidden")
        env.seedSession(10, today.minusDays(1), 30)
        env.seedSession(99, today.minusDays(2), 120)
        env.hidden.hide(listOf(99L))

        val activity = requireNotNull(env.profileViewModel().uiState.ready { it.activity != null }.activity)

        assertEquals(30, activity.trackedMinutes)
        assertEquals(1, activity.activeDays)
    }

    @Test fun neverSyncedSaysFiguresArriveAfterTheFirstSync() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, lastSyncAt = 0L, personaName = null, avatarUrl = null)

        val state = env.profileViewModel().uiState.ready()

        assertEquals(ProfileFreshness.NeverSynced, state.freshness)
        assertNull(state.hero.personaName)
        assertNull(state.hero.progression)
        assertNull(state.quest)
        assertNull(state.activity)
        assertNull(state.highlights)
    }

    @Test fun aFailedLatestAttemptNamesTheLastSuccessfulSync() = runBlocking {
        val lastSuccess = env.nowMillis - 3_600_000L
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, lastSyncAt = lastSuccess, lastSyncError = "Steam was unreachable")

        val state = env.profileViewModel().uiState.ready()

        assertEquals(ProfileFreshness.LastAttemptFailed(lastSuccess), state.freshness)
        assertNotNull("figures stay on screen from the last successful sync", state.hero.progression)
    }

    @Test fun importedHistoryQualifiesTheLevel() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, playtimeBackfilled = true)

        val state = env.profileViewModel().uiState.ready()

        assertTrue(requireNotNull(state.hero.progression).includesImportedHistory)
    }

    @Test fun hiddenIdentityShowsTheNeutralPairAndChangesNoFigure() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        env.seedDay(today, 45, questMet = true)
        val viewModel = env.profileViewModel()
        // Wait for today's activity read to settle so both captures describe the same data.
        val shown = viewModel.uiState.ready { it.identityVisible && it.quest?.met == true }

        viewModel.setIdentityVisible(false)
        val hidden = viewModel.uiState.ready { !it.identityVisible && it.quest?.met == true }

        assertNull(hidden.hero.personaName)
        assertNull(hidden.hero.avatarUrl)
        assertEquals(shown.hero.progression, hidden.hero.progression)
        assertEquals(shown.freshness, hidden.freshness)
        assertEquals(shown.quest, hidden.quest)
    }

    @Test fun anAccountSwitchShowsOnlyTheNewAccount() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, personaName = "First Player")
        val viewModel = env.profileViewModel()
        viewModel.uiState.ready { it.hero.personaName == "First Player" }

        // The stored row still belongs to the previous account until the reset/sync lands.
        env.configure(OTHER_ACCOUNT)
        val switched = viewModel.uiState.ready { it.freshness == ProfileFreshness.NeverSynced }
        assertNull(switched.hero.personaName)
        assertNull(switched.hero.progression)
        assertNull(switched.activity)
        assertNull(switched.highlights)

        env.seedProfile(OTHER_ACCOUNT, personaName = "Second Player", totalXp = 50)
        val synced = viewModel.uiState.ready { it.hero.personaName == "Second Player" }
        assertEquals(backlogiumLevelState(50, RuleConfig()).level, synced.hero.progression?.level)
    }

    @Test fun removedCredentialsShowNotConnectedWithNoPriorData() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        val viewModel = env.profileViewModel()
        viewModel.uiState.ready()

        env.unconfigure()

        assertEquals(
            PlayerProfileUiState.NotConnected,
            viewModel.uiState.await { it == PlayerProfileUiState.NotConnected },
        )
    }

    @Test fun theSteamProfileLinkFollowsTheActiveAccountAndIsAbsentWithoutOne() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        val viewModel = env.profileViewModel()
        viewModel.uiState.ready()

        assertEquals("https://steamcommunity.com/profiles/$ACCOUNT", viewModel.steamProfileUrl())
        env.configure(OTHER_ACCOUNT)
        assertEquals("https://steamcommunity.com/profiles/$OTHER_ACCOUNT", viewModel.steamProfileUrl())
        env.unconfigure()
        assertNull(viewModel.steamProfileUrl())
    }

    @Test fun crossingMidnightMovesTheQuestAndTheThirtyDays() = runBlocking {
        val day = env.today
        env.nowMillis = day.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli() - 500L
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        env.seedGame(10, "Owned Quest")
        env.seedSession(10, day, 45)
        env.seedDay(day, 45, questMet = true)
        val viewModel = env.profileViewModel()
        val before = viewModel.uiState.ready { it.activity?.endInclusive == day }
        assertEquals(true, before.quest?.met)

        env.nowMillis = day.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli() + 1_000L

        val after = viewModel.uiState.ready { it.activity?.endInclusive == day.plusDays(1) }
        assertEquals(0, after.quest?.minutesPlayed)
        assertEquals(false, after.quest?.met)
        assertEquals(45, after.activity?.trackedMinutes)
    }

    private fun noonOf(date: LocalDate) = date.atStartOfDay(env.zone).plusHours(12).toInstant().toEpochMilli()

    internal companion object {
        const val ACCOUNT = "76561190000000001"
        const val OTHER_ACCOUNT = "76561190000000002"
    }
}

internal fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
    runBlocking { withTimeout(20_000) { first(predicate) } }

internal fun StateFlow<PlayerProfileUiState>.ready(
    predicate: (PlayerProfileUiState.Ready) -> Boolean = { true },
): PlayerProfileUiState.Ready = await { it is PlayerProfileUiState.Ready && predicate(it) } as PlayerProfileUiState.Ready
