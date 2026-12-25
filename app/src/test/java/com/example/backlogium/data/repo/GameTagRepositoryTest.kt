package com.example.backlogium.data.repo

import android.app.Application
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.repo.LibraryTagApi.Companion.HORROR
import com.example.backlogium.data.repo.LibraryTagApi.Companion.RPG
import com.example.backlogium.data.repo.LibraryTagApi.Companion.STORY_RICH
import com.example.backlogium.data.repo.LibraryTagApi.Companion.TURN_BASED_TACTICS
import com.example.backlogium.data.repo.TagTestTime.Companion.DAY
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.TagEnrichmentScheduler
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GameTagRepositoryTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    private val settings = settingsFile.create()
    private val time = TagTestTime()
    private val api = LibraryTagApi()
    private lateinit var db: BacklogiumDatabase
    private lateinit var repository: GameTagRepository
    private lateinit var lookup: SteamTagLookup

    @Before fun setUp() {
        db = tagTestDatabase()
        val scheduler = TagEnrichmentScheduler(RuntimeEnvironment.getApplication())
        repository = GameTagRepository(db.gameTagCacheDao(), settings, scheduler)
        lookup = SteamTagLookup(db.gameTagCacheDao(), SteamTagDataSource(api), settings, time)
    }

    @After fun tearDown() = db.close()

    @Test fun aLookupAsksForNamesOnceAndForAHundredGamesAtATime() = tagTest(games = 1L..273L) {
        settings.setTagSource(TagSource.STEAM)
        val progress = mutableListOf<Pair<Int, Int>>()

        assertEquals(TagLookupResult.FINISHED, lookup.run { done, total -> progress += done to total })

        assertEquals(1, api.nameRequests)
        assertEquals(listOf(100, 100, 73), api.batches.map { it.size })
        assertEquals((1L..273L).toList(), api.batches.flatten())
        assertEquals(listOf(0 to 273, 100 to 273, 200 to 273, 273 to 273), progress)
        assertEquals((1L..273L).toSet(), repository.tags.first().keys)
    }

    @Test fun aFailedBatchKeepsEarlierBatchesAndOlderTags() = tagTest(games = 1L..150L) {
        settings.setTagSource(TagSource.STEAM)
        val old = SteamTagCodec.encode(listOf(SteamTag(HORROR, "Horror", 1)))
        db.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 150, old, time.now - 31 * DAY)
        api.beforeBatch = { index -> if (index == 1) throw IOException("offline") }

        assertEquals(TagLookupResult.STEAM_UNREACHABLE, lookup.run())

        val tags = repository.tags.first()
        assertEquals((1L..100L).toSet() + 150L, tags.keys)
        assertEquals(listOf("Story Rich"), labels(tags.getValue(1)))
        assertEquals(listOf("Horror"), labels(tags.getValue(150)))

        // The next run goes on with the games that are still due.
        api.batches.clear()
        api.beforeBatch = {}
        assertEquals(TagLookupResult.FINISHED, lookup.run())
        assertEquals(listOf((101L..150L).toList()), api.batches)
        assertEquals(listOf("Story Rich"), labels(repository.tags.first().getValue(150)))
    }

    @Test fun ifSteamSendsNoTagsForAnyGame_theSavedOnesStayAndTheLookupIsRetried() = tagTest(games = 1L..150L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        db.gameDao().upsertAll(listOf(tagTestGame(151)))
        time.now += 30 * DAY
        api.tagIds = { emptyList() }

        assertEquals(TagLookupResult.STEAM_UNREACHABLE, lookup.run())

        // Nothing is claimed about the new game either.
        val tags = repository.tags.first()
        assertEquals((1L..150L).toSet(), tags.keys)
        assertEquals(setOf(listOf("Story Rich")), tags.values.map(::labels).toSet())

        api.tagIds = { listOf(HORROR) }
        assertEquals(TagLookupResult.FINISHED, lookup.run())
        assertEquals(setOf(listOf("Horror")), repository.tags.first().values.map(::labels).toSet())
    }

    @Test fun gamesThatReallyHaveNoTagsAreKnownToHaveNone() = tagTest(games = 1L..1L) {
        settings.setTagSource(TagSource.STEAM)
        api.tagIds = { emptyList() }
        repeat(2) {
            assertEquals(TagLookupResult.FINISHED, lookup.run())
            assertEquals(emptyList<GameTag>(), repository.tags.first().getValue(1).matching)
            time.now += 30 * DAY
        }

        // A game can also lose its tags. Steam's answers for the others show that nothing is wrong.
        db.gameDao().upsertAll(listOf(tagTestGame(2), tagTestGame(3)))
        api.tagIds = { listOf(STORY_RICH) }
        lookup.run()
        time.now += 30 * DAY
        api.tagIds = { appId -> if (appId == 3L) listOf(STORY_RICH) else emptyList() }
        assertEquals(TagLookupResult.FINISHED, lookup.run())
        assertEquals(setOf(3L), repository.tags.first().filterValues { it.matching.isNotEmpty() }.keys)
    }

    @Test fun nothingIsRequestedWhenEverythingIsCurrent() = tagTest(games = 1L..3L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        api.batches.clear()
        api.nameRequests = 0

        time.now += 30 * DAY - 1
        assertEquals(TagLookupResult.FINISHED, lookup.run())
        assertEquals(0, api.nameRequests + api.batches.size)

        time.now += 1
        assertEquals(TagLookupResult.FINISHED, lookup.run())
        assertEquals(listOf(listOf(1L, 2L, 3L)), api.batches)
    }

    @Test fun unknownTagsDifferFromNone() = tagTest(games = 1L..3L) {
        settings.setTagSource(TagSource.STEAM)
        // Steam refuses the first game, and gives the second only a broad genre word.
        api.tagIds = { appId -> mapOf(2L to listOf(RPG), 3L to listOf(RPG, STORY_RICH))[appId] }

        lookup.run()

        val library = library().associateBy { it.appId }
        assertNull(library.getValue(1).tags)
        assertEquals(emptyList<GameTag>(), library.getValue(2).tags?.matching)
        assertEquals(listOf("Story Rich"), library.getValue(3).tags?.let(::labels))
    }

    @Test fun aGeneralTagCountsForMatchingWithoutBeingReported() = tagTest(games = 1L..1L) {
        settings.setTagSource(TagSource.STEAM)
        api.tagIds = { listOf(TURN_BASED_TACTICS) }

        lookup.run()

        val tags = repository.tags.first().getValue(1)
        assertEquals(listOf("Turn-Based Tactics"), labels(tags))
        assertEquals(listOf("Turn-Based Tactics", "Turn-Based"), tags.matching.map { it.label })
        assertEquals(time.now, tags.checkedAt)
    }

    @Test fun onlyTheChosenSourcesTagsAreReturned_andTurningTagsOffHidesThemAtOnce() = tagTest(games = 1L..1L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        assertEquals(TagSource.STEAM, library().single().tags?.source)

        // One collector stays open throughout, like a screen that is on display.
        val shown = MutableStateFlow<Set<Long>?>(null)
        backgroundScope.launch { repository.tags.collect { shown.value = it.keys } }
        shown.first { it == setOf(1L) }

        settings.setTagSource(TagSource.JEV)
        shown.first { it?.isEmpty() == true }
        assertNull(library().single().tags)

        settings.setTagSource(TagSource.STEAM)
        shown.first { it == setOf(1L) }

        settings.setTagSource(TagSource.OFF)
        shown.first { it?.isEmpty() == true }
        assertNull(library().single().tags)

        // The answer is still there for later.
        assertEquals(1, db.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first().size)
    }

    @Test fun readersAtTheSameTimeShareOneQuery_andALaterOneStartsOver() = tagTest(games = 1L..1L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        val shown = MutableStateFlow<Map<Long, GameTags>>(emptyMap())
        val screen = launch { repository.tags.collect { shown.value = it } }
        shown.first { it.isNotEmpty() }
        repeat(3) { assertSame(shown.value, repository.tags.first()) }
        screen.cancelAndJoin()

        repeat(20) { index ->
            val tag = if (index % 2 == 0) SteamTag(HORROR, "Horror", 1) else SteamTag(STORY_RICH, "Story Rich", 1)
            db.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, SteamTagCodec.encode(listOf(tag)), time.now)
            assertEquals(listOf(tag.name), labels(repository.tags.first().getValue(1)))
        }
    }

    @Test fun nothingIsRequestedWhileAnotherSourceIsChosen() = tagTest(games = 1L..3L) {
        for (source in listOf(TagSource.OFF, TagSource.JEV)) {
            settings.setTagSource(source)
            assertEquals(TagLookupResult.STOPPED, lookup.run())
        }
        assertEquals(0, api.nameRequests + api.batches.size)
    }

    @Test fun turningTagsOffDuringALookupStartsNoFurtherRequest() = tagTest(games = 1L..250L) {
        settings.setTagSource(TagSource.STEAM)
        api.beforeBatch = { index -> if (index == 0) settings.setTagSource(TagSource.OFF) }

        assertEquals(TagLookupResult.STOPPED, lookup.run())

        assertEquals(1, api.batches.size)
        // The answer that was already on its way is kept for later, but not shown.
        assertTrue(repository.tags.first().isEmpty())
        assertEquals(100, db.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first().size)
    }

    @Test fun aRunAlsoCoversGamesThatASyncAddsInTheMeantime() = tagTest(games = 1L..2L) {
        settings.setTagSource(TagSource.STEAM)
        api.beforeBatch = { index -> if (index == 0) db.gameDao().upsertAll(listOf(tagTestGame(3))) }

        assertEquals(TagLookupResult.FINISHED, lookup.run())

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), api.batches)
        assertEquals(1, api.nameRequests)
    }

    @Test fun returningToASourceAsksOnlyForMissingGames() = tagTest(games = 1L..2L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        settings.setTagSource(TagSource.OFF)
        db.gameDao().upsertAll(listOf(tagTestGame(3)))
        settings.setTagSource(TagSource.STEAM)
        assertEquals(setOf(1L, 2L), repository.tags.first().keys)

        lookup.run()

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), api.batches)
    }

    @Test fun hiddenGamesAreNotLookedUp() = tagTest(games = 1L..2L) {
        settings.setTagSource(TagSource.STEAM)
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = 1, hiddenAt = 0)))

        lookup.run()

        assertEquals(listOf(listOf(2L)), api.batches)
    }

    @Test fun anUnreadableAnswerLeavesOnlyThatGameUnknown() = tagTest(games = 1L..2L) {
        settings.setTagSource(TagSource.STEAM)
        lookup.run()
        db.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, "{not a list}", time.now)

        assertEquals(setOf(2L), repository.tags.first().keys)
        assertEquals(listOf(1L, 2L), library().map { it.appId })
    }

    private fun labels(tags: GameTags) = tags.reported.map { it.label }

    private fun tagTest(games: LongRange, block: suspend TestScope.() -> Unit) = runTest {
        db.gameDao().upsertAll(games.map { tagTestGame(it) })
        block()
    }

    private suspend fun library(): List<LibraryGame> =
        tagTestLibrary(db, repository, time).library.first().sortedBy { it.appId }
}
