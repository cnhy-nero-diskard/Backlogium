package com.example.backlogium.data.repo

import android.app.Application
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.remote.dto.JevResponse
import com.example.backlogium.data.repo.FakeJevApi.Companion.answer
import com.example.backlogium.data.repo.FakeJevApi.Companion.error
import com.example.backlogium.data.repo.TagTestTime.Companion.DAY
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupResult.FINISHED
import com.example.backlogium.domain.TagLookupResult.KEY_REJECTED
import com.example.backlogium.domain.TagLookupResult.REFUSED
import com.example.backlogium.domain.TagLookupResult.STEAM_UNREACHABLE
import com.example.backlogium.domain.TagLookupResult.STOPPED
import com.example.backlogium.domain.TagLookupResult.TYPESAFE_UNREACHABLE
import com.example.backlogium.domain.TagRenewal
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** Which games Jev is asked about, how often, and what happens when Steam or TypeSafe does not play along. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class JevTagLookupTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    private lateinit var bed: JevTestBed

    @Before fun setUp() { bed = JevTestBed(settingsFile.create()) }

    @After fun tearDown() = bed.close()

    // --- One paid answer per game --------------------------------------------------------------

    @Test fun everyGameIsAskedAboutOnce() = library(1L..230L) {
        val progress = mutableListOf<Pair<Int, Int>>()
        assertEquals(FINISHED, bed.lookup.run { done, total -> progress += done to total }.result)

        assertEquals(names(1L..230L), asked())
        assertEquals(230, answered().size)
        assertEquals("Game: Game 7\nStore description: About game 7", bed.typeSafe.states.first { "Game 7\n" in it })
        assertEquals(0 to 230, progress.first())
        assertEquals(230 to 230, progress.last())
        assertEquals(listOf(100, 100, 30), bed.steam.batches.map { it.size })

        assertEquals(emptyList<String>(), askedInNextRun())
    }

    @Test fun anAppUpdateOrSwitchingSourceAsksNothingAgain() = library(1L..3L) {
        bed.saveAnswer(1, "horror", at = bed.time.now - 400 * DAY, questions = 0)
        assertEquals(names(2L..3L), askedInNextRun())

        bed.settings.setTagSource(TagSource.STEAM)
        assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))
        bed.settings.setTagSource(TagSource.JEV)
        assertEquals(emptyList<String>(), askedInNextRun())
        assertEquals(listOf("Horror"), labels(1))
    }

    @Test fun anInterruptedRunKeepsItsAnswersAndLosesAtMostFour() = library(1L..20L) {
        lateinit var job: Job
        bed.typeSafe.reply = {
            if (bed.typeSafe.asked.size == 12) job.cancel()
            if (bed.typeSafe.asked.size > 8) awaitCancellation()
            answer()
        }
        job = launch { bed.lookup.run() }
        job.join()
        assertEquals(8, answered().size)
        assertEquals(12, bed.typeSafe.asked.size)

        bed.typeSafe.reply = { answer() }
        assertEquals(names(1L..20L) - answered().map { "Game $it" }.toSet(), askedInNextRun())
        assertEquals(20, answered().size)
    }

    @Test fun aGameAddedDuringTheRunIsIncluded() = library(1L..2L) {
        bed.typeSafe.reply = {
            bed.db.gameDao().upsertAll(listOf(tagTestGame(3)))
            answer()
        }
        assertEquals(names(1L..3L), askedInNextRun())
    }

    // --- Asking again ----------------------------------------------------------------------------

    @Test fun onlyTheRequestedGameIsAskedAgain_withItsCurrentDescription() = library(1L..3L) {
        for (game in 1L..3L) bed.saveAnswer(game, "horror", questions = 0)
        bed.steam.description = { "New text about $it" }
        bed.typeSafe.reply = { answer("roguelike") }
        askAgain(2)

        assertEquals(listOf("Game 2"), askedInNextRun())
        assertEquals("Game: Game 2\nStore description: New text about 2", bed.typeSafe.states.single())
        assertEquals(listOf("Roguelike"), labels(2))
        assertEquals(listOf("Horror"), labels(1))
        assertEquals(emptyList<String>(), askedInNextRun())
    }

    @Test fun anInterruptedRequestGoesOnWithTheRemainingGames() = library(1L..8L) {
        for (game in 1L..8L) bed.saveAnswer(game, "horror")
        bed.cache.askJevAgainAboutAll(bed.time.now)
        bed.typeSafe.reply = { if (bed.typeSafe.asked.size <= 4) answer("roguelike") else error(500) }
        assertEquals(TYPESAFE_UNREACHABLE, runAndRecord())

        // Every game keeps its earlier answer until the new one is here.
        assertEquals(listOf("Roguelike"), labels(1))
        assertEquals(listOf("Horror"), labels(8))
        assertEquals(TagRenewal.WAITING, bed.tags.tags.first().getValue(8).renewal)

        bed.typeSafe.reply = { answer("roguelike") }
        assertEquals(names(5L..8L), askedInNextRun())
        assertEquals(listOf("Roguelike"), labels(8))
        assertEquals(setOf(null), bed.tags.tags.first().values.map { it.renewal }.toSet())
    }

    @Test fun aRequestWithoutANewAnswerKeepsTheOldOneAndSaysSo() = library(1L..3L) {
        for (game in 1L..3L) bed.saveAnswer(game, "horror")
        bed.cache.askJevAgainAboutAll(bed.time.now)
        bed.steam.description = { if (it == 1L) null else "Listed" }
        bed.typeSafe.reply = { game -> if (game == "Game 2") error(422) else answer("horror") }

        assertEquals(listOf("Game 2", "Game 3"), askedInNextRun())

        val tags = bed.tags.tags.first()
        assertEquals(setOf(listOf("Horror")), tags.values.map { game -> game.reported.map { it.label } }.toSet())
        assertEquals(
            mapOf(1L to TagRenewal.NO_NEW_ANSWER, 2L to TagRenewal.NO_NEW_ANSWER, 3L to null),
            tags.mapValues { it.value.renewal },
        )
        assertEquals(2, bed.jev.games.first().unchanged)
    }

    @Test fun aRefusedKeyLeavesTheRequestWaitingForThePlayer() = library(1L..1L) {
        bed.saveAnswer(1, "horror")
        askAgain(1)
        bed.typeSafe.reply = { error(401) }
        assertEquals(KEY_REJECTED, runAndRecord())
        assertEquals(TagRenewal.WAITING, bed.tags.tags.first().getValue(1).renewal)

        bed.settings.clearTagLookupState()
        bed.typeSafe.reply = { answer() }
        assertEquals(listOf("Game 1"), askedInNextRun())
    }

    // --- Descriptions ------------------------------------------------------------------------

    @Test fun aDescriptionCanComeFromTheGamesOwnPage() = library(1L..3L) {
        bed.steam.description = { if (it == 2L) null else "Listed" }
        bed.steam.tagIds = { if (it == 3L) null else emptyList() }
        bed.pages.description = { "On the page of $it" }

        assertEquals(names(1L..3L), askedInNextRun())

        assertEquals(listOf(2L, 3L), bed.pages.asked)
        assertTrue("Game: Game 2\nStore description: On the page of 2" in bed.typeSafe.states)
        assertTrue("Game: Game 3\nStore description: On the page of 3" in bed.typeSafe.states)
    }

    @Test fun gamesWithoutADescriptionAreNeverSentAndDoNotStopTheRun() = library(1L..7L) {
        bed.steam.description = { if (it == 7L) "Listed" else null }
        bed.saveAnswer(1, "horror")
        askAgain(1)

        assertEquals(listOf("Game 7"), askedInNextRun())

        assertEquals((1L..6L).toList(), bed.pages.asked)
        assertEquals(listOf("Horror"), labels(1))
        assertEquals(setOf(1L, 7L), answered())
        assertNull(row(1)?.askAgainAt)

        // Looking again is free, but still waits 30 days.
        bed.pages.asked.clear()
        bed.time.now += 30 * DAY - 1
        assertEquals(emptyList<String>(), askedInNextRun())
        assertEquals(emptyList<Long>(), bed.pages.asked)

        bed.time.now += 1
        bed.pages.description = { "New text" }
        assertEquals(names(2L..6L), askedInNextRun())
    }

    @Test fun aGameWaitsWhenItsPageCannotBeRead() = library(1L..3L) {
        bed.steam.description = { if (it == 2L) null else "Listed" }
        bed.pages.description = { throw IOException("offline") }

        assertEquals(listOf("Game 1", "Game 3"), askedInNextRun(expected = STEAM_UNREACHABLE))
        assertNull(row(2))

        bed.pages.description = { "On the page" }
        assertEquals(listOf("Game 2"), askedInNextRun())
    }

    @Test fun oneFailedListDoesNotHoldUpTheOtherGames() = library(1L..150L) {
        bed.steam.beforeBatch = { index -> if (index == 0) throw IOException("offline") }

        assertEquals(names(101L..150L), askedInNextRun(expected = STEAM_UNREACHABLE))
        assertEquals(names(1L..100L), askedInNextRun())
    }

    @Test fun fiveFailuresInARowAtSteamEndTheRun() = library(1L..20L) {
        bed.steam.description = { null }
        bed.pages.description = { throw IOException("offline") }

        assertEquals(emptyList<String>(), askedInNextRun(expected = STEAM_UNREACHABLE))
        assertEquals(5, bed.pages.asked.size)
    }

    // --- Temporary problems --------------------------------------------------------------------

    @Test fun rateLimitsOverloadAndLostConnectionsAreRetriedOneRequestAtATime() = library(1L..8L) {
        val failures = ArrayDeque(listOf({ error(429) }, { error(529) }, { throw IOException("offline") }))
        val times = mutableListOf<Long>()
        bed.typeSafe.reply = { game ->
            times += currentTime
            // One game of the first round fails, then the next two attempts do.
            if (game == "Game 1" || times.size in 5..6) failures.removeFirstOrNull()?.invoke() ?: answer() else answer()
        }

        assertEquals(FINISHED, bed.lookup.run().result)

        assertEquals((1L..8L).toSet(), answered())
        val start = times.first()
        assertEquals(listOf(0L, 0, 0, 0, 2_000, 6_000, 14_000), times.map { it - start }.take(7))
        // Once TypeSafe answers again, four games are asked about at a time.
        assertEquals(setOf(14_000L), times.drop(6).map { it - start }.toSet())
    }

    @Test fun aRequestedWaitIsFollowed() = library(1L..1L) {
        val times = mutableListOf<Long>()
        bed.typeSafe.reply = {
            times += currentTime
            if (times.size == 1) error(429, retryAfter = "45") else answer()
        }
        assertEquals(JevLookupEnd(FINISHED), bed.lookup.run())
        assertEquals(45_000, times[1] - times[0])
    }

    @Test fun aLongRequestedWaitEndsTheRunInsteadOfKeepingItOpen() = library(1L..1L) {
        bed.typeSafe.reply = { error(429, retryAfter = "3600") }
        assertEquals(JevLookupEnd(TYPESAFE_UNREACHABLE, waitMillis = 3_600_000), bed.lookup.run())
        assertEquals(1, bed.typeSafe.asked.size)
    }

    @Test fun afterFiveFailuresInARowTheRunEndsAndALaterOneGoesOn() = library(1L..6L) {
        bed.typeSafe.reply = { if (bed.typeSafe.asked.size <= 4) answer() else error(500) }

        assertEquals(JevLookupEnd(TYPESAFE_UNREACHABLE), bed.lookup.run())
        assertEquals((1L..4L).toSet(), answered())
        // Both remaining games, then one request after each pause.
        assertEquals(4 + 2 + 4, bed.typeSafe.asked.size)

        bed.typeSafe.reply = { answer() }
        assertEquals(names(5L..6L), askedInNextRun())
    }

    // --- Refusals ------------------------------------------------------------------------------

    @Test fun aRejectedKeyAndAnyOtherRefusalStopUntilThePlayerActs() {
        for ((status, result) in mapOf(401 to KEY_REJECTED, 402 to REFUSED, 403 to REFUSED)) library(1L..9L) {
            bed.typeSafe.reply = { game -> if (game == "Game 6") error(status) else answer("horror") }

            assertEquals(result, runAndRecord())
            val saved = answered()
            assertTrue(6L !in saved && saved.containsAll(listOf(1L, 2L, 3L, 4L)))
            assertEquals(result, problem())
            assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))
            assertEquals(listOf("Horror"), labels(1))

            bed.settings.clearTagLookupState()
            bed.typeSafe.reply = { answer() }
            assertEquals(names(1L..9L) - saved.map { "Game $it" }.toSet(), askedInNextRun())
            tearDown()
            setUp()
        }
    }

    @Test fun aRefusalOfAKeyThatWasJustReplacedDoesNotStopTheNewOne() = library(1L..8L) {
        for (status in listOf(401, 402, 403)) {
            bed.typeSafe.reply = {
                bed.keys.key = "the-key-after-$status"
                error(status)
            }
            assertEquals(STOPPED, runAndRecord())
            assertNull(problem())
        }
        bed.typeSafe.reply = { answer() }
        assertEquals(names(1L..8L), askedInNextRun())
    }

    @Test fun oneRefusedGameIsLeftAloneForThirtyDaysAndKeepsItsAnswer() = library(1L..10L) {
        bed.saveAnswer(2, "horror")
        askAgain(2)
        // The second one lacks the answers, but may have been charged.
        val incomplete: Response<JevResponse> = Response.success(JevResponse(JevTagQuestions.MODEL, emptyMap()))
        val refusals = mapOf("Game 2" to error(422), "Game 5" to incomplete)
        bed.typeSafe.reply = { game -> refusals[game] ?: answer() }

        assertEquals(names(1L..10L), askedInNextRun())

        assertEquals((1L..10L).toSet() - 5L, answered())
        assertEquals(listOf("Horror"), labels(2))
        assertNull(row(2)?.askAgainAt)
        bed.time.now += 30 * DAY - 1
        assertEquals(emptyList<String>(), askedInNextRun())
        bed.time.now += 1
        assertEquals(listOf("Game 5"), askedInNextRun())
    }

    @Test fun fiveRefusedGamesInARowStopTheRun_andTheNextOneGoesOnWithTheOthers() = library(1L..12L) {
        bed.typeSafe.reply = { game -> if (game == "Game 1") answer() else error(422) }

        assertEquals(REFUSED, runAndRecord())
        assertEquals(names(1L..8L), asked())
        assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))

        bed.settings.clearTagLookupState()
        bed.typeSafe.reply = { answer() }
        assertEquals(names(9L..12L), askedInNextRun())
        bed.time.now += 30 * DAY
        assertEquals(names(2L..8L), askedInNextRun())
    }

    @Test fun gamesThatAreAlwaysRefusedDoNotKeepNewOnesFromGettingAnAnswer() = library(1L..8L) {
        val refused = names(1L..8L)
        bed.typeSafe.reply = { game -> if (game in refused) error(422) else answer() }
        assertEquals(REFUSED, runAndRecord())

        // They are due again, and first in line, when the new games arrive.
        bed.time.now += 30 * DAY
        bed.db.gameDao().upsertAll((101L..103L).map { tagTestGame(it) })
        bed.settings.clearTagLookupState()
        assertEquals(REFUSED, runAndRecord())
        bed.settings.clearTagLookupState()
        assertEquals(names(101L..103L), askedInNextRun())
        assertEquals((101L..103L).toSet(), answered())
    }

    @Test fun aFifthRefusalIsRememberedEvenIfAnAnswerArrivesWithIt() = library(1L..12L) {
        val refused = names(1L..5L)
        bed.typeSafe.reply = { game -> if (game in refused) error(422) else answer() }
        assertEquals(FINISHED, runAndRecord())
        assertEquals((6L..12L).toSet(), answered())
        assertEquals(emptyList<String>(), askedInNextRun())
    }

    @Test fun fiveRunsThatOnlyHitARateLimitCountAsARefusal() = library(1L..3L) {
        bed.typeSafe.reply = { error(429) }
        repeat(4) { assertEquals(TYPESAFE_UNREACHABLE, runAndRecord()) }

        // One new answer shows that the account is still served.
        bed.typeSafe.reply = { game -> if (game == "Game 1") answer() else error(429) }
        assertEquals(TYPESAFE_UNREACHABLE, runAndRecord())

        bed.typeSafe.reply = { error(429) }
        repeat(4) { assertEquals(TYPESAFE_UNREACHABLE, runAndRecord()) }
        assertEquals(REFUSED, runAndRecord())
        assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))
    }

    @Test fun runsThatFailForAnotherReasonAreNeverARefusal() = library(1L..1L) {
        repeat(12) { run ->
            bed.typeSafe.reply = { if (run % 4 == 3) error(529) else error(429) }
            assertEquals(TYPESAFE_UNREACHABLE, runAndRecord())
        }
    }

    // --- Late answers ------------------------------------------------------------------------

    @Test fun anAnswerThatArrivesAfterDisconnectingIsNotSaved() = library(1L..6L) {
        bed.typeSafe.reply = {
            bed.keys.clearJevKey()
            bed.cache.deleteSource(TagSource.JEV.key)
            answer()
        }
        assertEquals(STOPPED, bed.lookup.run().result)
        assertEquals(4, bed.typeSafe.asked.size)
        assertEquals(emptySet<Long>(), answered())
        // The answers were paid for, so their tokens still count.
        assertEquals(4 * 1_150L, bed.usage.usage.first().allKeys.input)
    }

    @Test fun anAnswerThatArrivesAfterAnAccountChangeIsNotSaved() = library(1L..6L) {
        bed.typeSafe.reply = {
            bed.account = "76561198000000001"
            bed.db.playerProfileDao().upsert(PlayerProfile(steamId = bed.account))
            answer()
        }
        assertEquals(STOPPED, bed.lookup.run().result)
        assertEquals(emptySet<Long>(), answered())
    }

    @Test fun nothingIsAskedWithoutAKeyOrWhileAnotherSourceIsChosen() = library(1L..3L) {
        bed.keys.key = null
        assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))
        bed.keys.key = "the-key"
        for (source in listOf(TagSource.OFF, TagSource.STEAM)) {
            bed.settings.setTagSource(source)
            assertEquals(emptyList<String>(), askedInNextRun(expected = STOPPED))
        }
        assertTrue(bed.steam.batches.isEmpty())
    }

    private fun library(games: LongRange, test: suspend TestScope.() -> Unit) = runTest(timeout = 20.seconds) {
        bed.chooseJevFor(games)
        test()
    }

    private fun names(games: LongRange) = games.map { "Game $it" }

    private fun asked() = bed.typeSafe.asked.sortedBy { it.removePrefix("Game ").toInt() }

    private suspend fun askedInNextRun(expected: TagLookupResult = FINISHED): List<String> {
        bed.typeSafe.asked.clear()
        assertEquals(expected, bed.lookup.run().result)
        return asked()
    }

    /** What the background job does after a run. */
    private suspend fun runAndRecord(): TagLookupResult =
        bed.lookup.run().result.also { bed.tags.recordLookup(TagSource.JEV, it) }

    private suspend fun problem() = bed.settings.tagLookupProblemFlow.first()

    private suspend fun row(game: Long) = bed.cache.find(TagSource.JEV.key, game)

    private suspend fun answered(): Set<Long> =
        bed.cache.observeAnswers(TagSource.JEV.key).first().map { it.appId }.toSet()

    private suspend fun labels(game: Long) = bed.tags.tags.first().getValue(game).reported.map { it.label }

    private suspend fun askAgain(game: Long) = bed.cache.askJevAgain(game, bed.time.now)
}
