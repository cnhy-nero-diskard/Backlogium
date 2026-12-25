package com.example.backlogium.data.local.dao

import android.app.Application
import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameTagCache
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.domain.TagSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The rules for which games are looked up live in the queries, so these tests run the real SQL. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GameTagCacheDaoTest {

    private lateinit var db: BacklogiumDatabase
    private lateinit var tags: GameTagCacheDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
        ).allowMainThreadQueries().build()
        // In-memory databases leave foreign keys off, while the shipped one has them on.
        db.openHelper.writableDatabase.setForeignKeyConstraintsEnabled(true)
        tags = db.gameTagCacheDao()
    }

    @After fun tearDown() = db.close()

    @Test fun bothSourcesKeepTheirOwnAnswerForAGame() = runBlocking {
        games(1)
        tags.saveAnswer(STEAM, 1, "steam's", answeredAt = 10)
        tags.saveAnswer(JEV, 1, "jev's", answeredAt = 20)
        tags.saveAnswer(STEAM, 1, "steam's newer", answeredAt = 30)

        assertEquals("steam's newer", tags.observeAnswers(STEAM).first().single().answerJson)
        assertEquals("jev's", tags.observeAnswers(JEV).first().single().answerJson)

        tags.deleteSource(JEV)

        assertEquals(emptyList<GameTagCache>(), tags.observeAnswers(JEV).first())
        assertEquals("steam's newer", tags.find(STEAM, 1)?.answerJson)
    }

    @Test fun steamLooksUpMissingGamesFirst_thenTheOldestTags() = runBlocking {
        games(1, 2, 3, 4)
        tags.saveAnswer(STEAM, 1, "[]", answeredAt = 40)
        tags.saveAnswer(STEAM, 3, "[]", answeredAt = 30)

        assertEquals(listOf(2L, 4L, 3L, 1L), tags.dueForSteam(outdatedAt = 50))
    }

    @Test fun onlySteamTagsGoOutOfDate() = runBlocking {
        games(1, 2)
        for (source in listOf(STEAM, JEV)) {
            tags.saveAnswer(source, 1, "[]", answeredAt = 50)
            tags.saveAnswer(source, 2, "[]", answeredAt = 51)
        }

        assertEquals(listOf(1L), tags.dueForSteam(outdatedAt = 50))
        assertEquals(emptyList<Long>(), jevDue(outdatedAt = 50))
        assertEquals(emptyList<Long>(), jevDue(outdatedAt = Long.MAX_VALUE))
    }

    @Test fun aRefusedGameWaitsBeforeItIsLookedUpAgain() = runBlocking {
        games(1)
        for (source in listOf(STEAM, JEV)) tags.saveRefusal(source, 1, declinedAt = 100)

        assertEquals(emptyList<Long>(), tags.dueForSteam(outdatedAt = 99))
        assertEquals(emptyList<Long>(), jevDue(outdatedAt = 99))
        assertEquals(listOf(1L), tags.dueForSteam(outdatedAt = 100))
        assertEquals(listOf(1L), jevDue(outdatedAt = 100))
        // A refusal alone is no answer: the game's tags stay unknown.
        assertEquals(emptyList<GameTagCache>(), tags.observeAnswers(STEAM).first())
    }

    @Test fun aRefusalKeepsTheEarlierAnswer_andANewAnswerClearsTheRefusal() = runBlocking {
        games(1)
        tags.saveAnswer(STEAM, 1, "known", answeredAt = 10)
        tags.saveRefusal(STEAM, 1, declinedAt = 100)

        assertEquals(GameTagCache(STEAM, 1, "known", answeredAt = 10, declinedAt = 100), tags.find(STEAM, 1))
        // Outdated since 10, but Steam refused the refresh at 100.
        assertEquals(emptyList<Long>(), tags.dueForSteam(outdatedAt = 50))

        tags.saveAnswer(STEAM, 1, "new", answeredAt = 200)

        assertEquals(GameTagCache(STEAM, 1, "new", answeredAt = 200), tags.find(STEAM, 1))
    }

    @Test fun hiddenGamesAreNotLookedUp() = runBlocking {
        games(1, 2)
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = 2, hiddenAt = 0)))

        assertEquals(listOf(1L), tags.dueForSteam(outdatedAt = 50))
        assertEquals(listOf(1L), jevDue(outdatedAt = 50))

        db.hiddenGameDao().delete(listOf(2L))

        assertEquals(listOf(1L, 2L), tags.dueForSteam(outdatedAt = 50))
        assertEquals(listOf(1L, 2L), jevDue(outdatedAt = 50))
    }

    @Test fun jevIsGivenTheGamesName() = runBlocking {
        games(7)
        assertEquals(listOf(GameDueForJev(appId = 7, name = "Game 7")), tags.dueForJev(outdatedAt = 0))
    }

    @Test fun askingAgainComesFirstAndEndsWithAnAnswerOrARefusal() = runBlocking {
        games(1, 2, 3, 4)
        tags.saveAnswer(JEV, 2, "old", answeredAt = 10)
        tags.saveAnswer(JEV, 3, "old", answeredAt = 10)
        tags.saveRefusal(JEV, 4, declinedAt = 100)

        // Only a saved answer can be replaced by a new one.
        for (game in 1L..4L) tags.askJevAgain(game, at = 20 + game)
        assertEquals(listOf(2L, 3L, 1L), jevDue(outdatedAt = 50))

        tags.saveAnswer(JEV, 2, "new", answeredAt = 30)
        tags.saveRefusal(JEV, 3, declinedAt = 30)
        assertEquals(listOf(1L), jevDue(outdatedAt = 50))
        assertEquals(listOf("new", "old"), listOf(2L, 3L).map { tags.find(JEV, it)?.answerJson })
        val counts = tags.observeJevCounts(outdatedAt = 50)
        assertEquals(JevGameCounts(due = 1, answered = 2, unchanged = 1), counts.first())

        // A new request starts afresh, also for a game that was refused before.
        tags.askJevAgain(3, at = 40)
        assertEquals(listOf(3L, 1L), jevDue(outdatedAt = 50))
        assertEquals(0, counts.first().unchanged)

        tags.dropRequests()
        assertEquals(listOf(1L), jevDue(outdatedAt = 50))
        assertEquals("old", tags.find(JEV, 3)?.answerJson)
    }

    @Test fun aHoldCoversTheDueGamesAndEndsWithEachOfThem() = runBlocking {
        games(1, 2, 3, 4, 5)
        tags.saveAnswer(JEV, 1, "answered", answeredAt = 10)
        tags.saveRefusal(JEV, 2, declinedAt = 100)
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = 3, hiddenAt = 0)))
        val isOnHold = tags.observeJevOnHold()

        tags.holdDueForJev(outdatedAt = 50)
        assertEquals(listOf(4L, 5L), (1L..5L).filter { tags.find(JEV, it)?.isOnHold == true })
        assertTrue(isOnHold.first())

        tags.saveAnswer(JEV, 4, "new", answeredAt = 20)
        assertTrue(isOnHold.first())
        tags.saveRefusal(JEV, 5, declinedAt = 100)
        assertFalse(isOnHold.first())

        // Nothing is due now, so there is nothing to hold.
        tags.holdDueForJev(outdatedAt = 50)
        assertFalse(isOnHold.first())

        // A request to ask again is due as well. Its answer stays in use.
        tags.askJevAgain(1, at = 30)
        tags.holdDueForJev(outdatedAt = 50)
        assertTrue(isOnHold.first())
        tags.endJevHold()
        assertFalse(isOnHold.first())
        assertEquals(listOf(1L), jevDue(outdatedAt = 50))
        assertEquals("answered", tags.find(JEV, 1)?.answerJson)

        tags.holdDueForJev(outdatedAt = 50)
        tags.dropRequests()
        assertFalse(isOnHold.first())
        assertEquals(emptyList<Long>(), jevDue(outdatedAt = 50))
    }

    @Test fun confirmingFewerGamesThanAreDueHoldsAllOfThem() = runBlocking {
        games(1, 2, 3)
        tags.saveAnswer(JEV, 1, "answered", answeredAt = 10)
        val isOnHold = tags.observeJevOnHold()

        tags.holdDueForJev(outdatedAt = 50)
        tags.confirmDueForJev(games = 2, outdatedAt = 50)
        assertFalse(isOnHold.first())

        // A third game became due after the player had seen the number.
        games(4)
        tags.confirmDueForJev(games = 2, outdatedAt = 50)
        assertEquals(listOf(2L, 3L, 4L), (1L..4L).filter { tags.find(JEV, it)?.isOnHold == true })
        tags.confirmDueForJev(games = 3, outdatedAt = 50)
        assertFalse(isOnHold.first())
    }

    @Test fun askingAgainAboutAllGamesLeavesOutHiddenOnesAndSteam() = runBlocking {
        games(1, 2, 3)
        for (game in 1L..3L) {
            tags.saveAnswer(JEV, game, "old", answeredAt = 10)
            tags.saveAnswer(STEAM, game, "steam", answeredAt = 10)
        }
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = 2, hiddenAt = 0)))
        assertEquals(2, tags.observeJevCounts(outdatedAt = 0).first().answered)

        tags.askJevAgainAboutAll(at = 20)

        assertEquals(listOf(1L, 3L), jevDue(outdatedAt = 0))
        assertNull(tags.find(JEV, 2)?.askAgainAt)
        assertEquals(listOf(null, null, null), (1L..3L).map { tags.find(STEAM, it)?.askAgainAt })
    }

    @Test fun savedAnswersLeaveWithTheirGame() = runBlocking {
        games(1, 2)
        for (source in listOf(STEAM, JEV)) {
            tags.saveAnswer(source, 1, "[]", answeredAt = 10)
            tags.saveAnswer(source, 2, "[]", answeredAt = 10)
        }

        db.openHelper.writableDatabase.execSQL("DELETE FROM games WHERE appId = 1")

        assertEquals(listOf(2L), tags.observeAnswers(STEAM).first().map { it.appId })
        assertEquals(listOf(2L), tags.observeAnswers(JEV).first().map { it.appId })
    }

    /** A lookup can finish after the game was removed. Writing would break the foreign key. */
    @Test fun anAnswerForAGameThatHasLeftTheLibraryIsDropped() = runBlocking {
        tags.saveAnswer(STEAM, 1, "[]", answeredAt = 10)
        tags.saveRefusal(JEV, 1, declinedAt = 10)

        assertNull(tags.find(STEAM, 1))
        assertNull(tags.find(JEV, 1))
    }

    /** Every expectation also holds for the number that the player confirms. */
    private suspend fun jevDue(outdatedAt: Long) = tags.dueForJev(outdatedAt).map { it.appId }.also {
        assertEquals(it.size, tags.observeJevCounts(outdatedAt).first().due)
    }

    private suspend fun games(vararg appIds: Long) = db.gameDao().upsertAll(
        appIds.map {
            Game(
                appId = it, name = "Game $it", iconUrl = "", playtimeForever = 0,
                playtime2Weeks = 0, lastPlaytime = 0,
            )
        },
    )

    private companion object {
        val STEAM = TagSource.STEAM.key
        val JEV = TagSource.JEV.key
    }
}
