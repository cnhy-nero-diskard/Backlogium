package com.example.backlogium.data.repo

import com.example.backlogium.data.diagnostics.SyncRunRecorder
import com.example.backlogium.data.local.AutoSnapshotSettings
import com.example.backlogium.data.local.AcquiredGamesAnnouncement
import com.example.backlogium.data.local.LiveSessionState
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.remote.dto.CurrentPlayersResponse
import com.example.backlogium.data.remote.dto.GameSchemaResponse
import com.example.backlogium.data.remote.dto.GlobalAchievementPercentagesResponse
import com.example.backlogium.data.remote.dto.OwnedGamesResponse
import com.example.backlogium.data.remote.dto.PlayerAchievementsResponse
import com.example.backlogium.data.remote.dto.PlayerSummariesResponse
import com.example.backlogium.data.remote.dto.PlayerSummaryDto
import com.example.backlogium.data.remote.dto.PlayerSummariesResult
import com.example.backlogium.data.remote.dto.RecentlyPlayedGamesResponse
import com.example.backlogium.data.remote.dto.ResolveVanityResponse
import com.example.backlogium.data.remote.dto.SteamLevelResponse
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.WishlistResponse
import com.example.backlogium.domain.FakeHiddenGameDao
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.LibrarySortPrefs
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.gamification.RuleConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Covers the behavior this rework adds on top of the plain poll-and-emit: that presence
 * transitions (none -> in game -> same game -> different game -> not in game) drive the persisted
 * session-start writes correctly, that a failed fetch retains the last emitted value rather than
 * clearing it, that stopping the poll leaves both in-memory and persisted state alone, and that a
 * recorded session is rehydrated at construction and reconciled by the first observation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveStatusRepositoryTest {

    @Test
    fun successfulPresenceOrdersWatchAroundExistingHooksAndFailuresDoNotDispatch() = runTest {
        val api = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000)
        val order = mutableListOf<String>()
        val ends = PlaySessionEndPublisher()
        val collector = backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            ends.events.collect { order += "end:${it.appId}" }
        }
        val watch = object : com.example.backlogium.data.achievement.AchievementWatchLifecycle {
            override fun monitorStarted() { order += "started" }
            override fun stop() { order += "stopped" }
            override fun beforePresence(account: String?, appId: Long?) {
                assertEquals(appId, settings.session.value.appId)
                order += "cancel:$appId"
            }
            override suspend fun afterPresence(account: String?, appId: Long?) { order += "activate:$appId" }
        }
        val observer = object : PresenceObserver {
            override suspend fun onObservation(appId: Long?, observedAt: Long, account: String?) {
                assertEquals("1", account)
                order += "shared:$appId"
            }
        }
        val repo = repository(api, settings, time, this, sessionEnds = ends, observer = observer, watch = watch)
        api.setInGame(10, "A")
        repo.checkNow()
        assertEquals(listOf("cancel:10", "shared:10", "activate:10"), order)
        order.clear()
        api.setInGame(20, "B")
        repo.checkNow()
        assertEquals(listOf("cancel:20", "end:10", "shared:20", "activate:20"), order)
        order.clear()
        api.throwOnNextCall = true
        repo.checkNow()
        assertTrue(order.isEmpty())
        api.setNotInGame()
        repo.checkNow()
        assertEquals(listOf("cancel:null", "end:20", "shared:null", "activate:null"), order)
        order.clear()
        repo.stopPolling()
        assertEquals(listOf("stopped"), order)
        collector.cancel()
    }

    @Test
    fun presenceTransitions_driveStartTimeWritesCorrectly() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val repo = repository(steamApi = steamApi, settings = settings, time = time, scope = this)

        // none -> in game: a fresh session starts at "now".
        steamApi.setInGame(gameId = 10L, name = "Portal")
        var status = repo.checkNow()
        assertEquals(1_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)

        // same game observed again later: the original start time is kept, not bumped.
        time.now = 31_000L
        status = repo.checkNow()
        assertEquals(1_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)

        // different game: the session resets to the new game at the new "now".
        time.now = 61_000L
        steamApi.setInGame(gameId = 20L, name = "Hades")
        status = repo.checkNow()
        assertEquals(20L, (status.nowPlaying as NowPlaying.InGame).gameId)
        assertEquals(61_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 20L, startedAt = 61_000L), settings.session.value)

        // not in game: the session clears.
        time.now = 91_000L
        steamApi.setNotInGame()
        status = repo.checkNow()
        assertEquals(NowPlaying.NotPlaying, status.nowPlaying)
        assertNull(status.sessionStartedAt)
        assertEquals(LiveSessionState(), settings.session.value)
    }

    @Test
    fun failedFetch_retainsLastEmittedValue_andDoesNotDisturbTheSession() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val repo = repository(steamApi = steamApi, settings = settings, time = time, scope = this)

        steamApi.setInGame(gameId = 10L, name = "Portal")
        val first = repo.checkNow()

        time.now = 31_000L
        steamApi.throwOnNextCall = true
        val second = repo.checkNow()

        // Same game, same session start — a transient error didn't clear or reset anything.
        assertEquals(first.nowPlaying, second.nowPlaying)
        assertEquals(first.sessionStartedAt, second.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
    }

    @Test
    fun stopPolling_retainsInMemoryAndPersistedSession() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(1_000L),
            scope = this,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        val observed = repo.checkNow()
        assertEquals(10L, settings.session.value.appId)

        repo.stopPolling()
        advanceUntilIdle()

        // stopPolling runs from PresenceService.onDestroy — process death and Android 15's
        // onTimeout as much as the game ending — so it must say nothing about whether the player
        // is still playing. Clearing here would reset a live elapsed timer to zero.
        assertFalse(repo.isPolling)
        assertEquals(observed, repo.liveStatus.value)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)

        // Safe to call again once already stopped.
        repo.stopPolling()
    }

    @Test
    fun construction_withARecordedSession_seedsInGameBeforeAnyFetch() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val games = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal"))

        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            gameDao = games,
        )
        runCurrent()

        // The panel is populated from the recorded session alone — no round-trip has happened.
        assertEquals(0, steamApi.callCount)
        val status = repo.liveStatus.value
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            status.nowPlaying,
        )
        assertEquals(LivePresence.IN_GAME, status.presence)
        assertEquals(1_000L, status.sessionStartedAt)
    }

    /**
     * A hidden game that is running reads as not running on every UI surface (add-hidden-games).
     * The session lifecycle follows the raw Steam signal, not the suppressed one, so sessions are
     * still recorded for hidden games (hidden-games spec, "Sessions still recorded").
     */
    @Test
    fun inAHiddenGame_resolvesToNotPlaying_butSessionIsStillTracked() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(1_000L),
            scope = this,
            gameDao = FakeGameDao(game(appId = 10L, name = "Wallpaper Engine", iconUrl = "icon://we")),
            hidden = setOf(10L),
        )

        steamApi.setInGame(gameId = 10L, name = "Wallpaper Engine")
        val status = repo.checkNow()

        assertEquals(NowPlaying.NotPlaying, status.nowPlaying)
        // The player is still around; presence just does not say what they are in.
        assertEquals(LivePresence.ONLINE, status.presence)
        // The raw signal drives session tracking: the session is recorded even though the UI
        // sees NotPlaying, so unhiding restores the full history.
        assertEquals(1_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
    }

    /**
     * Hiding an already-running game must not publish a spurious session end or clear the tracked
     * session. The raw Steam signal still says the game is running, so the session continues until
     * Steam actually reports it ended. This is especially important for Family Shared games with
     * live monitoring off, whose sessions depend on continued observations.
     */
    @Test
    fun hidingAnAlreadyRunningGame_keepsTheSessionAlive_andPublishesNoEnd() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val sessionEnds = PlaySessionEndPublisher()
        val published = mutableListOf<PlaySessionEnd>()
        val collector = launch { sessionEnds.events.collect { published += it } }
        runCurrent()
        val hiddenGameDao = FakeHiddenGameDao()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            sessionEnds = sessionEnds,
            hiddenGameDao = hiddenGameDao,
        )

        // Game 10 is running and visible: session starts.
        steamApi.setInGame(gameId = 10L, name = "Shared Game")
        repo.checkNow()
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
        assertTrue(published.isEmpty())

        // The game is now hidden while still running: UI resolves to NotPlaying, but the session
        // is still tracked and no session end is published.
        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        time.now = 31_000L
        val status = repo.checkNow()
        assertEquals(NowPlaying.NotPlaying, status.nowPlaying)
        assertEquals(1_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
        assertTrue("hiding a running game must not publish a session end", published.isEmpty())

        // Steam finally reports the game ended: now the session ends normally.
        time.now = 61_000L
        steamApi.setNotInGame()
        repo.checkNow()
        runCurrent()
        assertEquals(LiveSessionState(), settings.session.value)
        assertEquals(1, published.size)
        assertEquals(10L, published.single().appId)

        collector.cancel()
    }

    @Test
    fun construction_withAHiddenRecordedSession_seedsNothing() = runTest {
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)

        val repo = repository(
            steamApi = FakeSteamApi(),
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            gameDao = FakeGameDao(game(appId = 10L, name = "Wallpaper Engine", iconUrl = "icon://we")),
            hidden = setOf(10L),
        )
        runCurrent()

        assertEquals(LiveStatus(), repo.liveStatus.value)
    }

    @Test
    fun construction_withNoRecordedSession_seedsNothing() = runTest {
        val repo = repository(
            steamApi = FakeSteamApi(),
            settings = FakeSettingsRepository(),
            time = FakeTimeProvider(1_000L),
            scope = this,
        )
        runCurrent()

        assertEquals(LiveStatus(), repo.liveStatus.value)
    }

    @Test
    fun construction_withAnUnresolvedRecordedAppId_seedsNothing() = runTest {
        val settings = FakeSettingsRepository()
        // Steam's gameid didn't parse when this session was recorded, so there is no game to name.
        settings.session.value = LiveSessionState(appId = null, startedAt = 1_000L)

        val repo = repository(
            steamApi = FakeSteamApi(),
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
        )
        runCurrent()

        assertEquals(LiveStatus(), repo.liveStatus.value)
    }

    @Test
    fun firstCheckNowAfterRehydration_sameGame_keepsTheRecordedStart() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )
        runCurrent()

        steamApi.setInGame(gameId = 10L, name = "Portal")
        val status = repo.checkNow()

        assertEquals(10L, (status.nowPlaying as NowPlaying.InGame).gameId)
        assertEquals(1_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
    }

    @Test
    fun firstCheckNowAfterRehydration_differentGame_restartsTheSession() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )
        runCurrent()

        steamApi.setInGame(gameId = 20L, name = "Hades")
        val status = repo.checkNow()

        assertEquals(20L, (status.nowPlaying as NowPlaying.InGame).gameId)
        assertEquals(31_000L, status.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 20L, startedAt = 31_000L), settings.session.value)
    }

    @Test
    fun firstCheckNowAfterRehydration_notPlaying_clearsTheSession() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )
        runCurrent()

        steamApi.setNotInGame()
        val status = repo.checkNow()

        assertEquals(NowPlaying.NotPlaying, status.nowPlaying)
        assertNull(status.sessionStartedAt)
        assertEquals(LiveSessionState(), settings.session.value)
    }

    @Test
    fun failedFetchOnColdStart_doesNotClearTheRecordedSession() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
        )
        // Deliberately no runCurrent(): rehydration hasn't landed, so there is no last emitted
        // state to fall back on. A failure here must still not read as "the game ended".
        steamApi.throwOnNextCall = true
        repo.checkNow()

        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
    }

    @Test
    fun startPolling_isIdempotent() = runTest {
        val steamApi = FakeSteamApi()
        val repo = repository(
            steamApi = steamApi,
            settings = FakeSettingsRepository(),
            time = FakeTimeProvider(1_000L),
            scope = this,
        )

        repo.startPolling()
        assertTrue(repo.isPolling)
        repo.startPolling() // second call while already running is a no-op

        // Let the loop run its first (zero-delay) checkNow() and suspend on delay(POLL_INTERVAL_MS).
        // Not advanceUntilIdle(): the loop reschedules delay() forever, so "idle" never arrives.
        runCurrent()
        assertEquals(1, steamApi.callCount)

        // Only one loop running means exactly one more fetch per elapsed poll interval, not two.
        advanceTimeBy(LiveStatusRepository.POLL_INTERVAL_MS + 1)
        assertEquals(2, steamApi.callCount)

        repo.stopPolling()
        assertFalse(repo.isPolling)
    }

    @Test
    fun leavingAGame_publishesTheStoppedGameAndTheTimeItEnded() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val sessionEnds = PlaySessionEndPublisher()
        val published = mutableListOf<PlaySessionEnd>()
        val collector = launch { sessionEnds.events.collect { published += it } }
        runCurrent()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            sessionEnds = sessionEnds,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        runCurrent()
        assertTrue("starting a game is not a session end", published.isEmpty())

        // A presence change with the same game still running is not an end either: Steam cycles
        // idle accounts through away and snooze on its own, and that churn used to fragment
        // continuous sessions.
        time.now = 31_000L
        repo.checkNow()
        runCurrent()
        assertTrue("the same game still running is not a session end", published.isEmpty())

        time.now = 91_000L
        steamApi.setNotInGame()
        repo.checkNow()
        runCurrent()

        // By the time the transition is observed, NowPlaying no longer names the game — the app id
        // has to come from the recorded session, and the end time from this observation.
        assertEquals(
            listOf(PlaySessionEnd(appId = 10L, endedAt = 91_000L, steamId = "1")),
            published,
        )

        collector.cancel()
    }

    @Test
    fun swappingGamesDirectly_publishesTheGameThatStopped() = runTest {
        val steamApi = FakeSteamApi()
        val time = FakeTimeProvider(1_000L)
        val sessionEnds = PlaySessionEndPublisher()
        val published = mutableListOf<PlaySessionEnd>()
        val collector = launch { sessionEnds.events.collect { published += it } }
        runCurrent()
        val repo = repository(
            steamApi = steamApi,
            settings = FakeSettingsRepository(),
            time = time,
            scope = this,
            sessionEnds = sessionEnds,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        time.now = 61_000L
        steamApi.setInGame(gameId = 20L, name = "Hades")
        repo.checkNow()
        runCurrent()

        // A game that is replaced rather than followed by a not-playing poll still stopped, and its
        // minutes are as real as any other session's.
        assertEquals(
            listOf(PlaySessionEnd(appId = 10L, endedAt = 61_000L, steamId = "1")),
            published,
        )

        collector.cancel()
    }

    /**
     * A hide write must suppress the UI-facing live presentation immediately, without waiting for
     * the next Steam poll. The raw signal and the recorded session are preserved so the session
     * keeps recording until Steam actually reports the game ended.
     */
    @Test
    fun reconcileVisibility_afterHide_suppressesNowPlayingImmediately() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        val visible = repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            visible.nowPlaying,
        )

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        repo.reconcileVisibility()

        val suppressed = repo.liveStatus.value
        assertEquals(NowPlaying.NotPlaying, suppressed.nowPlaying)
        assertEquals(
            "presence is normalized: a hidden running game is not IN_GAME",
            LivePresence.ONLINE,
            suppressed.presence,
        )
        assertEquals(
            "the raw signal is preserved so the session keeps recording",
            10L,
            (suppressed.rawNowPlaying as NowPlaying.InGame).gameId,
        )
        assertEquals(1_000L, suppressed.sessionStartedAt)
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)
        assertEquals(
            "no Steam fetch happened — the reconciliation is immediate",
            1,
            steamApi.callCount,
        )
    }

    /**
     * An unhide write must restore the UI-facing live presentation immediately, resolving the name
     * and icon from the owned-games table. The session is preserved across the transition.
     */
    @Test
    fun reconcileVisibility_afterUnhide_restoresNowPlayingImmediately() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao(setOf(10L))
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        val hidden = repo.checkNow()
        assertEquals(NowPlaying.NotPlaying, hidden.nowPlaying)
        assertEquals(1_000L, hidden.sessionStartedAt)

        hiddenGameDao.delete(listOf(10L))
        repo.reconcileVisibility()

        val restored = repo.liveStatus.value
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            restored.nowPlaying,
        )
        assertEquals(
            "presence is restored: an unhidden running game reads IN_GAME",
            LivePresence.IN_GAME,
            restored.presence,
        )
        assertEquals(
            "the raw signal is updated with the resolved name and icon",
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            restored.rawNowPlaying,
        )
        assertEquals(1_000L, restored.sessionStartedAt)
        assertEquals(
            "no Steam fetch happened — the reconciliation is immediate",
            1,
            steamApi.callCount,
        )
    }

    /**
     * A concurrent poll that started [fetch] before a hide must not resurrect the visible state
     * after [reconcileVisibility] has already suppressed it. The pre-hide [checkNow] suspends
     * between fetch and emission; the hide and reconcile run in that gap; then the old poll
     * resumes and publishes. The final UI-facing state must remain suppressed.
     */
    @Test
    fun reconcileVisibility_concurrentPollCannotResurrectPreHideState() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            repo.liveStatus.value.nowPlaying,
        )

        val gate = CompletableDeferred<Unit>()
        steamApi.fetchGate = gate

        val pendingCheck = async { repo.checkNow() }
        runCurrent()

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        repo.reconcileVisibility()

        val suppressed = repo.liveStatus.value
        assertEquals(NowPlaying.NotPlaying, suppressed.nowPlaying)
        assertEquals(LivePresence.ONLINE, suppressed.presence)

        gate.complete(Unit)
        pendingCheck.await()

        val finalStatus = repo.liveStatus.value
        assertEquals(
            "the stale poll must not overwrite the reconciliation",
            NowPlaying.NotPlaying,
            finalStatus.nowPlaying,
        )
        assertEquals(
            "presence must remain normalized after the stale poll",
            LivePresence.ONLINE,
            finalStatus.presence,
        )
        assertEquals(
            "the raw signal is preserved across the interleaving",
            10L,
            (finalStatus.rawNowPlaying as NowPlaying.InGame).gameId,
        )
    }

    /**
     * A backup restore replaces the hidden set atomically (`deleteAll` + `upsertAll`). If the
     * currently-running game's hidden state changes as a result, the live presentation must be
     * reconciled immediately. This test simulates the restore pattern and verifies that
     * [reconcileVisibility] correctly handles both directions in a single operation.
     */
    @Test
    fun reconcileVisibility_afterBackupRestore_hidesOrUnhidesTheRunningGame() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            repo.liveStatus.value.nowPlaying,
        )

        hiddenGameDao.deleteAll()
        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        repo.reconcileVisibility()

        val suppressed = repo.liveStatus.value
        assertEquals(
            "a restore that hides the running game must suppress the live presentation",
            NowPlaying.NotPlaying,
            suppressed.nowPlaying,
        )
        assertEquals(
            10L,
            (suppressed.rawNowPlaying as NowPlaying.InGame).gameId,
        )

        hiddenGameDao.deleteAll()
        hiddenGameDao.upsertAll(emptyList())
        repo.reconcileVisibility()

        val restored = repo.liveStatus.value
        assertEquals(
            "a restore that unhides the running game must restore the live presentation",
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            restored.nowPlaying,
        )
        assertEquals(LivePresence.IN_GAME, restored.presence)
    }

    /**
     * The symmetric interleaving: a poll that started [fetch] while the game was hidden builds
     * `nowPlaying = NotPlaying` + raw `InGame`; before that poll commits, the user unhides the
     * game and [reconcileVisibility] publishes visible `InGame`; the old poll then resumes and
     * must not overwrite the visible state with its stale suppressed result. [reprojectHiddenState]
     * re-projects the raw signal against the current hidden state in both directions, so the
     * stale `NotPlaying` is restored to `InGame` at commit time.
     */
    @Test
    fun reconcileVisibility_concurrentHiddenPollCannotOverwritePostUnhideState() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao(setOf(10L))
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal")),
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(NowPlaying.NotPlaying, repo.liveStatus.value.nowPlaying)

        val gate = CompletableDeferred<Unit>()
        settings.liveSessionGate = gate

        val pendingCheck = async { repo.checkNow() }
        runCurrent()

        hiddenGameDao.delete(listOf(10L))
        repo.reconcileVisibility()

        val restored = repo.liveStatus.value
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            restored.nowPlaying,
        )
        assertEquals(LivePresence.IN_GAME, restored.presence)

        gate.complete(Unit)
        pendingCheck.await()

        val finalStatus = repo.liveStatus.value
        assertEquals(
            "the stale hidden poll must not overwrite the post-unhide reconciliation",
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            finalStatus.nowPlaying,
        )
        assertEquals(
            "presence must remain IN_GAME after the stale poll",
            LivePresence.IN_GAME,
            finalStatus.presence,
        )
        assertEquals(
            "the raw signal is preserved across the interleaving",
            10L,
            (finalStatus.rawNowPlaying as NowPlaying.InGame).gameId,
        )
    }

    /**
     * The mutex ordering: an older reconciliation that read `isHidden == false` and suspended in
     * `gameDao.getById` must not overwrite a newer hide's suppression. Without the mutex, the
     * older work resumes and publishes `InGame` after the newer hide has already reconciled. With
     * the mutex, the newer hide blocks until the older work commits, then re-reconciles against
     * the current hidden state and suppresses the stale visible projection.
     */
    @Test
    fun visibilityMutex_newerHideWinsOverOlderUnhideProjection() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal"))
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = gameDao,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            repo.liveStatus.value.nowPlaying,
        )

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        repo.reconcileVisibility()
        assertEquals(NowPlaying.NotPlaying, repo.liveStatus.value.nowPlaying)

        hiddenGameDao.delete(listOf(10L))
        val gate = CompletableDeferred<Unit>()
        gameDao.getByIdGate = gate

        val olderUnhide = async { repo.reconcileVisibility() }
        runCurrent()

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        val newerHide = async { repo.reconcileVisibility() }
        runCurrent()

        gate.complete(Unit)
        olderUnhide.await()
        newerHide.await()

        val finalStatus = repo.liveStatus.value
        assertEquals(
            "the newer hide must win over the older unhide projection",
            NowPlaying.NotPlaying,
            finalStatus.nowPlaying,
        )
        assertEquals(
            "presence must be normalized after the newer hide",
            LivePresence.ONLINE,
            finalStatus.presence,
        )
        assertEquals(
            "the raw signal is preserved across the interleaving",
            10L,
            (finalStatus.rawNowPlaying as NowPlaying.InGame).gameId,
        )
    }

    @Test
    fun visibilityMutex_noStaleEmissionAfterHide() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal"))
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = gameDao,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            repo.liveStatus.value.nowPlaying,
        )

        val emissions = mutableListOf<NowPlaying>()
        val collector = launch {
            repo.liveStatus.map { it.nowPlaying }.collect { emissions += it }
        }
        runCurrent()

        hiddenGameDao.delete(listOf(10L))
        val gate = CompletableDeferred<Unit>()
        gameDao.getByIdGate = gate

        val olderUnhide = async { repo.reconcileVisibility() }
        runCurrent()

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        val newerHide = async { repo.reconcileVisibility() }
        runCurrent()

        gate.complete(Unit)
        olderUnhide.await()
        newerHide.await()
        runCurrent()

        collector.cancel()

        val hideIndex = emissions.indexOf(NowPlaying.NotPlaying)
        assertTrue("expected at least one NotPlaying emission", hideIndex >= 0)
        val afterHide = emissions.subList(hideIndex, emissions.size)
        assertFalse(
            "no InGame emission is permitted after the newer hide committed; emissions were $emissions",
            afterHide.any { it is NowPlaying.InGame },
        )
    }

    /**
     * The restore path must share the same visibility ordering as normal hide/unhide writes.
     * A backup restore replaces the hidden set authoritatively (`deleteAll` + `upsertAll`, as in
     * `BackupMergeEngine.mergeHiddenGames`) — committing that replacement outside
     * `visibilityMutex` leaves the exact stale-emission window `mutateHiddenSetAndReconcile`
     * closes: an older projection holding the mutex suspends, the restore commits the hidden row
     * while it is suspended, then blocks on the reconcile; the older projection resumes with a
     * stale hidden read and emits the now-hidden game after the hidden-set commit.
     *
     * This test pauses an older unhide projection in `gameDao.getById` (holding the mutex),
     * commits a backup that hides the running game via `mutateHiddenSetAndReconcile` (the path
     * `BackupRepository.importBackup` uses), and asserts no visible emission occurs after that
     * hidden-set commit — not merely that the final state is corrected.
     */
    @Test
    fun restoreHidingRunningGame_noVisibleEmissionAfterHiddenSetCommit() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal"))
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = gameDao,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()
        assertEquals(
            NowPlaying.InGame(gameId = 10L, name = "Portal", iconUrl = "icon://portal"),
            repo.liveStatus.value.nowPlaying,
        )

        hiddenGameDao.upsertAll(
            listOf(com.example.backlogium.data.local.entity.HiddenGame(appId = 10L, hiddenAt = 0L)),
        )
        repo.reconcileVisibility()
        assertEquals(NowPlaying.NotPlaying, repo.liveStatus.value.nowPlaying)

        // Unhide without reconciling: hidden is now false while the presentation is still
        // suppressed, so the older reconciliation below suspends restoring it.
        hiddenGameDao.delete(listOf(10L))

        val events = mutableListOf<String>()
        val emissions = mutableListOf<NowPlaying>()
        val collector = launch {
            repo.liveStatus.map { it.nowPlaying }.collect {
                emissions += it
                events += "emit:$it"
            }
        }
        runCurrent()

        val gate = CompletableDeferred<Unit>()
        gameDao.getByIdGate = gate

        val olderUnhide = async { repo.reconcileVisibility() }
        runCurrent()

        // The restore's authoritative replacement, committed inside the visibility ordering via
        // mutateHiddenSetAndReconcile (mirrors BackupRepository.importBackup holding the mutex
        // across BackupMergeEngine.mergeRawWithLockHeld, never across the recompute).
        val restore = async {
            repo.mutateHiddenSetAndReconcile {
                hiddenGameDao.deleteAll()
                hiddenGameDao.upsertAll(
                    listOf(
                        com.example.backlogium.data.local.entity.HiddenGame(
                            appId = 10L,
                            hiddenAt = 0L,
                        ),
                    ),
                )
                events += "hidden-committed"
            }
        }
        runCurrent()

        assertTrue(
            "the restore must block before its hidden-set commit while the older projection " +
                "holds the visibility ordering; otherwise the older projection can emit a stale " +
                "visible state after the commit",
            "hidden-committed" !in events,
        )

        gate.complete(Unit)
        olderUnhide.await()
        restore.await()
        runCurrent()

        collector.cancel()

        val finalStatus = repo.liveStatus.value
        assertEquals(
            "a restore that hides the running game must suppress the live presentation",
            NowPlaying.NotPlaying,
            finalStatus.nowPlaying,
        )

        val commitIndex = events.indexOf("hidden-committed")
        assertTrue("expected the restore to record its hidden-set commit", commitIndex >= 0)
        val afterCommit = events.subList(commitIndex, events.size)
        assertFalse(
            "no visible emission is permitted after the restore's hidden-set commit; " +
                "events were $events",
            afterCommit.any { it.startsWith("emit:InGame") },
        )
    }

    /**
     * The cold-start writer shares the visibility ordering: a rehydration that read
     * `isHidden == false` and suspended in `gameDao.getById` must not emit a visible state
     * after a newer ordered hide commits. Without the ordering, the rehydration resumes and
     * its CAS from the still-default state succeeds after the hide reconciled a default
     * (a no-op), leaking the now-hidden game until the next poll. With the ordering, the
     * hide blocks until rehydration commits, then reconciles the seeded state to suppressed —
     * so no visible emission lands after the hidden-set commit.
     */
    @Test
    fun rehydration_concurrentOrderedHide_noVisibleEmissionAfterHiddenSetCommit() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        settings.session.value = LiveSessionState(appId = 10L, startedAt = 1_000L)
        val hiddenGameDao = FakeHiddenGameDao()
        val gameDao = FakeGameDao(game(appId = 10L, name = "Portal", iconUrl = "icon://portal"))
        // Pause rehydration after its hidden check, in the metadata read.
        val gate = CompletableDeferred<Unit>()
        gameDao.getByIdGate = gate

        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = FakeTimeProvider(31_000L),
            scope = this,
            hiddenGameDao = hiddenGameDao,
            gameDao = gameDao,
        )

        val events = mutableListOf<String>()
        val collector = launch {
            repo.liveStatus.map { it.nowPlaying }.collect {
                events += "emit:$it"
            }
        }
        runCurrent()

        // The newer ordered hide (the path GameVisibilityUseCase.hide uses) starts while
        // rehydration holds the visibility ordering.
        val hide = async {
            repo.mutateHiddenSetAndReconcile {
                hiddenGameDao.upsertAll(
                    listOf(
                        com.example.backlogium.data.local.entity.HiddenGame(
                            appId = 10L,
                            hiddenAt = 0L,
                        ),
                    ),
                )
                events += "hidden-committed"
            }
        }
        runCurrent()

        assertTrue(
            "the ordered hide must block while rehydration holds the visibility ordering; " +
                "otherwise rehydration can emit a stale visible state after the commit",
            "hidden-committed" !in events,
        )

        gate.complete(Unit)
        hide.await()
        runCurrent()

        collector.cancel()

        val finalStatus = repo.liveStatus.value
        assertEquals(
            "a hide that commits while rehydration is in flight must suppress the presentation",
            NowPlaying.NotPlaying,
            finalStatus.nowPlaying,
        )

        val commitIndex = events.indexOf("hidden-committed")
        assertTrue("expected the hide to record its hidden-set commit", commitIndex >= 0)
        val afterCommit = events.subList(commitIndex, events.size)
        assertFalse(
            "no visible emission is permitted after the hide's hidden-set commit; " +
                "events were $events",
            afterCommit.any { it.startsWith("emit:InGame") },
        )
    }

    @Test
    fun failedObservationAndStoppedPolling_publishNothing() = runTest {
        val steamApi = FakeSteamApi()
        val settings = FakeSettingsRepository()
        val time = FakeTimeProvider(1_000L)
        val sessionEnds = PlaySessionEndPublisher()
        val published = mutableListOf<PlaySessionEnd>()
        val collector = launch { sessionEnds.events.collect { published += it } }
        runCurrent()
        val repo = repository(
            steamApi = steamApi,
            settings = settings,
            time = time,
            scope = this,
            sessionEnds = sessionEnds,
        )

        steamApi.setInGame(gameId = 10L, name = "Portal")
        repo.checkNow()

        // A failed fetch is not an observation: it says nothing about whether the game ended.
        time.now = 31_000L
        steamApi.throwOnNextCall = true
        repo.checkNow()
        runCurrent()
        assertTrue("a failed fetch must not fabricate a session end", published.isEmpty())

        // Nor is the observer being torn down: stopPolling runs on process death and Android 15's
        // onTimeout, which retain the recorded session rather than clearing it.
        repo.stopPolling()
        advanceUntilIdle()
        assertTrue("a stopped observer must not fabricate a session end", published.isEmpty())
        assertEquals(LiveSessionState(appId = 10L, startedAt = 1_000L), settings.session.value)

        collector.cancel()
    }

    /** Only the three fields the live path reads matter; the playtime columns are filler. */
    private fun game(appId: Long, name: String, iconUrl: String) = Game(
        appId = appId,
        name = name,
        iconUrl = iconUrl,
        playtimeForever = 0,
        playtime2Weeks = 0,
        lastPlaytime = 0,
    )

    @Test
    fun launchChecksReturnOnlyFreshAccountEvidenceFromTheirOwnSerializedFetch() = runTest {
        val api = FakeSteamApi().apply { setInGame(42, "Game") }
        val repo = repository(api, FakeSettingsRepository(), FakeTimeProvider(1_000L), this)
        val firstFetch = CompletableDeferred<Unit>()
        api.fetchGate = firstFetch
        var elapsed = 1L
        val prior = async { repo.checkPresence("foreground") { elapsed } }
        runCurrent()
        assertEquals(1, api.callCount)
        elapsed = 2L
        val launchCheck = async { repo.checkPresence("desktop_launch") { elapsed } }
        runCurrent()
        assertEquals(1, api.callCount)
        firstFetch.complete(Unit)
        assertEquals(1L, prior.await().startedAt)
        val fresh = launchCheck.await()
        assertEquals(2L, fresh.startedAt)
        assertEquals("1", fresh.account)
        assertEquals(42L, fresh.appId)

        api.throwOnNextCall = true
        val retained = repo.checkPresence("desktop_launch") { elapsed }
        assertEquals(fresh.status, retained.status)
        assertNull(retained.account)
        assertNull(retained.appId)

        api.setInGame(42, "Game", account = "2")
        assertNull(repo.checkPresence("desktop_launch") { elapsed }.account)
    }

    private fun repository(
        steamApi: FakeSteamApi,
        settings: FakeSettingsRepository,
        time: FakeTimeProvider,
        scope: CoroutineScope,
        gameDao: GameDao = FakeGameDao(),
        sessionEnds: PlaySessionEndPublisher = PlaySessionEndPublisher(),
        hidden: Set<Long> = emptySet(),
        hiddenGameDao: HiddenGameDao = FakeHiddenGameDao(hidden),
        observer: PresenceObserver = RecordingPresenceObserver(),
        watch: com.example.backlogium.data.achievement.AchievementWatchLifecycle? = null,
    ) = LiveStatusRepository(
        steamApi = steamApi,
        gameDao = gameDao,
        hiddenGameDao = hiddenGameDao,
        profileDao = FakePlayerProfileDao(),
        credentials = FakeCredentialsProvider(),
        settings = settings,
        time = time,
        sessionEnds = sessionEnds,
        // The observation side-effect is exercised in its own tests; here it only has to not
        // interfere with the live-status emissions under test.
        presenceObserver = observer,
        achievementWatch = watch,
        scope = scope,
    )

    /** Records observations so the live path can be asserted to hand each fetch on exactly once. */
    private class RecordingPresenceObserver : PresenceObserver {
        val observations = mutableListOf<Pair<Long?, Long>>()
        override suspend fun onObservation(appId: Long?, observedAt: Long, account: String?) {
            observations += appId to observedAt
        }
    }

    private class FakeCredentialsProvider : CredentialsProvider {
        override suspend fun currentCredentials() =
            CredentialsState.Configured(apiKey = "key", steamId = "1")
    }

    /**
     * Only [getById] is exercised — the icon lookup on a live poll, and the name/icon lookup when
     * a recorded session is rehydrated. Every other member is unused by this test.
     */
    private class FakeGameDao(private vararg val games: Game) : GameDao {
        var getByIdGate: CompletableDeferred<Unit>? = null
        override suspend fun upsertAll(games: List<Game>) = error("not used")
        override suspend fun upsert(game: Game) = error("not used")
        override suspend fun insertSteamGameIfMissing(appId: Long, name: String, iconUrl: String, playtimeForever: Int, playtime2Weeks: Int, lastPlaytime: Int, lastSyncedAt: Long, firstSeenAt: Long?, lastPlayedAt: Long?) = error("not used")
        override suspend fun updateSteamFields(appId: Long, name: String, iconUrl: String, playtimeForever: Int, playtime2Weeks: Int, lastPlaytime: Int, lastSyncedAt: Long, lastPlayedAt: Long?, returnedToPlayAt: Long?) = error("not used")
        override suspend fun updateRecencyFields(appId: Long, firstSeenAt: Long?, lastPlayedAt: Long?, returnedToPlayAt: Long?) = error("not used")
        override fun observeLibrary(): Flow<List<Game>> = error("not used")
        override fun observeCachedLibraryCounts() = error("not used")
        override fun observeAllGames(): Flow<List<Game>> = error("not used")
        override fun observeGoalGames(): Flow<List<Game>> = error("not used")
        override fun observeBacklog(): Flow<List<Game>> = error("not used")
        override suspend fun allAppIds(): List<Long> = error("not used")
        override fun observeAppIds(): Flow<List<Long>> = error("not used")
        override suspend fun getAll(): List<Game> = error("not used")
        override suspend fun getById(appId: Long): Game? {
            getByIdGate?.await()
            return games.firstOrNull { it.appId == appId }
        }
        override suspend fun setGoal(appId: Long, isGoal: Boolean, targetMinutes: Int?) = error("not used")
        override suspend fun setGoalFlag(appId: Long, isGoal: Boolean) = error("not used")
        override suspend fun count(): Int = error("not used")
        override suspend fun deleteAll() = error("not used")
        override suspend fun setBackfillMinutes(appId: Long, minutes: Int) = error("not used")
        override suspend fun decrementImportedBalanceIfEnough(appId: Long, minutes: Int): Int = error("not used")
        override suspend fun restoreImportedBalanceDelta(appId: Long, minutes: Int): Int = error("not used")
        override suspend fun setRecencyFromBackup(appId: Long, firstSeenAt: Long?, lastPlayedAt: Long?, returnedToPlayAt: Long?) = error("not used")
        override suspend fun insertSharedGameIfMissing(appId: Long, name: String, iconUrl: String, admittedAt: Long): Long = error("not used")
        override suspend fun ownedGamesForDiffing(): List<Game> = error("not used")
        override suspend fun sharedGames(): List<Game> = error("not used")
        override suspend fun convertSharedToOwned(appId: Long, playtimeForever: Int, playtime2Weeks: Int, convertedAt: Long) = error("not used")
        override suspend fun deleteSharedGame(appId: Long) = error("not used")
        override suspend fun setManualSharedMinutes(appId: Long, minutes: Int) = error("not used")
    }

    /** In-memory single-row profile, matching the real DAO's "id = 0 singleton" contract. */
    private class FakePlayerProfileDao : PlayerProfileDao {
        private var stored: PlayerProfile? = null
        override suspend fun upsert(profile: PlayerProfile) {
            stored = profile
        }
        override suspend fun insertIfMissing() {
            if (stored == null) stored = PlayerProfile()
        }
        override fun observe(): Flow<PlayerProfile?> = error("not used")
        override fun observeSteamLibraryStats() = error("not used")
        override suspend fun get(): PlayerProfile? = stored
        override suspend fun resetForAccountChange(steamId: String) = error("not used")
        override suspend fun updateSyncStatus(lastSyncAt: Long, lastSyncError: String?) = error("not used")
        override suspend fun updateSteamIdentity(steamId: String, steamLevel: Int, personaName: String?, avatarUrl: String?, storeRegion: String?) = error("not used")
        override suspend fun storeRegion(): String? = stored?.storeRegion
        override suspend fun lastSuccessfulWishlistReadAt(): Long? = stored?.lastSuccessfulWishlistReadAt
        override suspend fun updateLastSuccessfulWishlistReadAt(readAt: Long) = error("not used")
        override suspend fun clearLastSuccessfulWishlistReadAt() = error("not used")
        override suspend fun updateHeaderIdentity(personaName: String?, avatarUrl: String?, storeRegion: String?) {
            stored = (stored ?: PlayerProfile()).copy(personaName = personaName, avatarUrl = avatarUrl, storeRegion = storeRegion)
        }
        override suspend fun updateGamification(totalXp: Long, level: Int, currentStreak: Int, longestStreak: Int, gamificationConfigVersion: Long) = error("not used")
        override suspend fun updatePlaytimeBackfilled(playtimeBackfilled: Boolean) = error("not used")
        override suspend fun updateLastSyncError(message: String) = error("not used")
        override suspend fun recordHistoryConsent(account: String, requestId: String, generation: Long) {
            error("History consent is outside this fixture")
        }

        override suspend fun markHistoryImportCaptured(account: String, requestId: String) {
            error("History capture is outside this fixture")
        }

        override suspend fun finishHistoryImport(account: String, requestId: String) {
            error("History finalization is outside this fixture")
        }

        override suspend fun markPendingImportRecompute() = error("not used")
        override suspend fun raiseLongestStreak(longestStreak: Int) = error("not used")
    }

    /** Configurable player-summary responses; [throwOnNextCall] simulates a transient failure. */
    private class FakeSteamApi : SteamApi {
        override suspend fun getWishlist(
            steamId: String,
            scope: SyncRunRecorder.RunScope?,
        ): WishlistResponse = error("the wishlist is not part of this test")

        override suspend fun getStoreItems(
            inputJson: String,
            scope: SyncRunRecorder.RunScope?,
        ): StoreItemsResponse = error("store items are not part of this test")

        private var players: List<PlayerSummaryDto> = emptyList()
        var throwOnNextCall = false
        var callCount = 0
            private set
        var fetchGate: CompletableDeferred<Unit>? = null

        fun setInGame(gameId: Long, name: String, account: String = "1") {
            // A reported gameid means the player is around: Steam reports personastate 1-6
            // while gaming, never 0. The default 0 would read as offline.
            players = listOf(
                PlayerSummaryDto(steamId = account, gameId = gameId.toString(), gameExtraInfo = name, personaState = 1),
            )
        }

        fun setNotInGame() {
            players = listOf(PlayerSummaryDto())
        }

        override suspend fun getPlayerSummaries(
            key: String,
            steamIds: String,
            scope: SyncRunRecorder.RunScope?,
        ): PlayerSummariesResponse {
            callCount++
            fetchGate?.await()
            if (throwOnNextCall) {
                throwOnNextCall = false
                throw java.io.IOException("transient failure")
            }
            return PlayerSummariesResponse(PlayerSummariesResult(players))
        }

        override suspend fun getOwnedGames(
            key: String,
            steamId: String,
            includeAppInfo: Int,
            includePlayedFreeGames: Int,
            scope: SyncRunRecorder.RunScope?,
        ): OwnedGamesResponse = error("not used")

        override suspend fun getRecentlyPlayedGames(
            key: String,
            steamId: String,
            count: Int,
            scope: SyncRunRecorder.RunScope?,
        ): RecentlyPlayedGamesResponse = error("not used")

        override suspend fun getSteamLevel(
            key: String,
            steamId: String,
            scope: SyncRunRecorder.RunScope?,
        ): SteamLevelResponse = error("not used")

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

    /** In-memory stand-in for the DataStore-backed implementation (only [session] is exercised). */
    private class FakeSettingsRepository : SettingsRepository {
        val session = MutableStateFlow(LiveSessionState())
        var liveSessionGate: CompletableDeferred<Unit>? = null
        override val liveSession: Flow<LiveSessionState> = flow {
            liveSessionGate?.await()
            emit(session.value)
        }
        override suspend fun setLiveSession(appId: Long?, startedAt: Long) {
            session.value = LiveSessionState(appId, startedAt)
        }
        override suspend fun clearLiveSession() {
            session.value = LiveSessionState()
        }

        override val notificationPermissionRequested: Flow<Boolean> = MutableStateFlow(true)
        override suspend fun setNotificationPermissionRequested() = Unit

        override val liveMonitorEnabled: Flow<Boolean> = MutableStateFlow(false)
        override suspend fun setLiveMonitorEnabled(enabled: Boolean) = Unit

        override val ruleConfig: Flow<RuleConfig> = MutableStateFlow(RuleConfig())
        override suspend fun setRuleConfig(config: RuleConfig) = error("not used")
        override val librarySort: Flow<LibrarySortPrefs> = MutableStateFlow(LibrarySortPrefs())
        override suspend fun setFocusSort(key: LibrarySortKey) = error("not used")
        override suspend fun setLibrarySort(key: LibrarySortKey) = error("not used")
        override suspend fun setFocusSortDirection(direction: LibrarySortDirection) =
            error("not used")

        override suspend fun setLibrarySortDirection(direction: LibrarySortDirection) =
            error("not used")
        override val libraryDensity: Flow<GameListDensity> = MutableStateFlow(GameListDensity.LIST)
        override suspend fun setLibraryDensity(density: GameListDensity) = error("not used")
        override val collectionDensity: Flow<GameListDensity> = MutableStateFlow(GameListDensity.LIST)
        override suspend fun setCollectionDensity(density: GameListDensity) = error("not used")
        override val acquiredGames: Flow<AcquiredGamesAnnouncement> = MutableStateFlow(AcquiredGamesAnnouncement())
        override suspend fun setAcquiredGamesDismissed() = Unit

        override val autoSnapshotSettings: Flow<AutoSnapshotSettings> =
            MutableStateFlow(AutoSnapshotSettings())
        override suspend fun setAutoSnapshotEnabled(enabled: Boolean) = error("not used")
        override suspend fun setSnapshotRetentionCount(count: Int) = error("not used")
        override suspend fun setSnapshotIntervalHours(hours: Int) = error("not used")
    }

    private class FakeTimeProvider(var now: Long) : TimeProvider {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-07-27")
    }
}
