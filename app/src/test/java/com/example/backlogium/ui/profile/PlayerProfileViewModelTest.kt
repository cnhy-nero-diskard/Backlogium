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

    @Test fun populatedProfileShowsHeroProgressionLifetimeAndHighlights() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, totalXp = 12_345, currentStreak = 4, longestStreak = 9)
        env.seedGame(10, "Owned Quest")
        env.seedSteamObservation(ACCOUNT, 10, 600)
        env.seedSession(10, today, 45)
        env.seedDay(today, 45, questMet = true)
        env.seedSession(10, today.minusDays(3), 20)
        env.seedDay(today.minusDays(3), 20, questMet = false)
        env.seedUnlock(10, "RARE_ONE", noonOf(today.minusDays(2)), 1.5, "https://icons.example/rare.jpg")
        env.seedUnlock(10, "COMMON_ONE", noonOf(today), 60.0, "https://icons.example/common.jpg")

        val state = env.profileViewModel().uiState.ready { it.lifetime.settled() && it.highlights != null }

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
        with(requireNotNull(state.lifetime)) {
            assertEquals(ProfileSteamFigures(steamLevel = 42, gamesOwned = 1, playtimeMinutes = 600), steam)
            assertEquals(2, achievementsUnlocked)
            assertEquals(ProfileTracked.Since(today.minusDays(3), activeDays = 2, questMetDays = 1), tracked)
        }
        with(requireNotNull(state.highlights)) {
            assertEquals("RARE_ONE", rarest?.achievementName)
            assertEquals("https://icons.example/rare.jpg", rarest?.iconUrl)
            assertEquals(listOf("COMMON_ONE", "RARE_ONE"), recent.map { it.achievementName })
            assertEquals(listOf("https://icons.example/common.jpg", "https://icons.example/rare.jpg"), recent.map { it.iconUrl })
        }
    }

    @Test fun hiddenGamesCountInSteamsFiguresButNotInTrackedDays() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        env.seedGame(10, "Visible")
        env.seedGame(99, "Hidden")
        env.seedSteamObservation(ACCOUNT, 10, 300)
        env.seedSteamObservation(ACCOUNT, 99, 900)
        env.seedSession(10, today.minusDays(1), 30)
        env.seedSession(99, today.minusDays(2), 120)
        env.seedUnlock(10, "SEEN", noonOf(today.minusDays(1)), 40.0)
        env.seedUnlock(99, "UNSEEN", noonOf(today.minusDays(2)), 0.5)
        env.hidden.hide(listOf(99L))

        val state = env.profileViewModel().uiState.ready { it.lifetime.settled() && it.highlights != null }
        val lifetime = requireNotNull(state.lifetime)

        // Steam's figures describe the account, as Settings does.
        assertEquals(ProfileSteamFigures(steamLevel = 42, gamesOwned = 2, playtimeMinutes = 1_200), lifetime.steam)
        // A count names no game, so the hidden game's unlock counts...
        assertEquals(2, lifetime.achievementsUnlocked)
        // ...while nothing names it: the highlights leave it out.
        assertEquals(listOf("SEEN"), requireNotNull(state.highlights).recent.map { it.achievementName })
        // Tracked days follow the same ledger as Analytics, which leaves hidden play out.
        assertEquals(ProfileTracked.Since(today.minusDays(1), activeDays = 1, questMetDays = 0), lifetime.tracked)
    }

    @Test fun aMissingSteamLevelIsOmittedAndTheOtherFiguresStay() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, steamLevel = 0)
        env.seedGame(10, "Owned")
        env.seedSteamObservation(ACCOUNT, 10, 75)

        val steam = requireNotNull(env.profileViewModel().uiState.ready { it.lifetime?.steam != null }.lifetime?.steam)

        assertNull(steam.steamLevel)
        assertEquals(1, steam.gamesOwned)
        assertEquals(75, steam.playtimeMinutes)
    }

    @Test fun nothingTrackedYetIsNoneRatherThanZeroDays() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)

        val lifetime = requireNotNull(env.profileViewModel().uiState.ready { it.lifetime.settled() }.lifetime)

        assertEquals(ProfileTracked.None, lifetime.tracked)
        assertEquals(0, lifetime.achievementsUnlocked)
    }

    @Test fun neverSyncedSaysFiguresArriveAfterTheFirstSync() = runBlocking {
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT, lastSyncAt = 0L, personaName = null, avatarUrl = null)

        val state = env.profileViewModel().uiState.ready()

        assertEquals(ProfileFreshness.NeverSynced, state.freshness)
        assertNull(state.hero.personaName)
        assertNull(state.hero.progression)
        assertNull(state.lifetime)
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
        val shown = viewModel.uiState.ready { it.identityVisible && it.settledToday() }

        viewModel.setIdentityVisible(false)
        val hidden = viewModel.uiState.ready { !it.identityVisible && it.settledToday() }

        assertNull(hidden.hero.personaName)
        assertNull(hidden.hero.avatarUrl)
        assertEquals(shown.hero.progression, hidden.hero.progression)
        assertEquals(shown.freshness, hidden.freshness)
        assertEquals(shown.lifetime, hidden.lifetime)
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
        assertNull(switched.lifetime)
        assertNull(switched.highlights)

        env.seedProfile(OTHER_ACCOUNT, personaName = "Second Player", totalXp = 50, steamLevel = 7)
        // Steam's figures are a separate read of the same row, so they can land after the name.
        val synced = viewModel.uiState.ready {
            it.hero.personaName == "Second Player" && it.lifetime.settled() && it.lifetime?.steam != null
        }
        assertEquals(backlogiumLevelState(50, RuleConfig()).level, synced.hero.progression?.level)
        assertEquals(7, synced.lifetime?.steam?.steamLevel)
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

    @Test fun crossingMidnightReadsTheNewDayAndKeepsTheTrackedRecord() = runBlocking {
        val day = env.today
        env.nowMillis = day.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli() - 500L
        env.configure(ACCOUNT)
        env.seedProfile(ACCOUNT)
        env.seedGame(10, "Owned Quest")
        env.seedSession(10, day, 45)
        env.seedDay(day, 45, questMet = true)
        val viewModel = env.profileViewModel()
        val before = viewModel.uiState.ready { it.hero.progression?.todayCounted == true && it.lifetime.settled() }
        assertEquals(ProfileTracked.Since(day, activeDays = 1, questMetDays = 1), before.lifetime?.tracked)

        env.nowMillis = day.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli() + 1_000L

        // The new day's quest is unmet, so the streak no longer counts today; the record is unchanged.
        val after = viewModel.uiState.ready { it.hero.progression?.todayCounted == false && it.lifetime.settled() }
        assertEquals(ProfileTracked.Since(day, activeDays = 1, questMetDays = 1), after.lifetime?.tracked)
    }

    /** Every lifetime read has landed for the current account and date. */
    private fun ProfileLifetime?.settled() = this != null && achievementsUnlocked != null && tracked != ProfileTracked.Loading

    private fun PlayerProfileUiState.Ready.settledToday() = lifetime.settled() && hero.progression?.todayCounted == true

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
