package com.example.backlogium.work

import android.app.Application
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.repo.AccountRoomReset
import com.example.backlogium.data.repo.FakeJevApi
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.data.repo.JevTestBed
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/** When the tag lookup runs, when it stops, and what it leaves behind. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TagEnrichmentWorkerTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    private val context = RuntimeEnvironment.getApplication()
    private val settings = settingsFile.create()
    private lateinit var bed: JevTestBed
    private val api get() = bed.steam
    private val db get() = bed.db
    private val tags get() = bed.tags

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        bed = JevTestBed(settings)
    }

    @After fun tearDown() {
        bed.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test fun choosingASourceQueuesOneJobThatWaitsForAConnection() = runTest {
        tags.choose(TagSource.STEAM)

        val job = jobs().single()
        assertEquals(WorkInfo.State.ENQUEUED, job.state)
        assertEquals(NetworkType.CONNECTED, job.constraints.requiredNetworkType)
        assertEquals(TagLookupWork.Waiting, tags.status.first().work)
        assertEquals(TagSource.STEAM, tags.source.first())
    }

    @Test fun switchingSourceReplacesTheJob_andTurningTagsOffCancelsIt() = runTest {
        tags.choose(TagSource.STEAM)
        val first = jobs().single().id

        tags.choose(TagSource.JEV)
        assertNotEquals(first, jobs().single { !it.state.isFinished }.id)

        tags.choose(TagSource.OFF)
        assertEquals(emptyList<WorkInfo>(), jobs().filter { !it.state.isFinished })
        assertEquals(TagLookupWork.Idle, tags.status.first().work)
    }

    @Test fun aSyncQueuesALookupOnlyWhileASourceIsChosen_andKeepsAWaitingOne() = runTest {
        tags.lookUpAfterSync()
        assertEquals(0, jobs().size)

        tags.choose(TagSource.STEAM)
        val waiting = jobs().single().id
        tags.lookUpAfterSync()

        assertEquals(waiting, jobs().single().id)
    }

    @Test fun nothingIsRequestedWhileTagsAreOff() = runTest {
        games(1, 2)

        assertEquals(Result.success(), worker().doWork())

        assertEquals(0, api.nameRequests + api.batches.size)
        assertEquals(emptyMap<Long, Any>(), tags.tags.first())
    }

    @Test fun aFailedLookupIsRetried_andAFinishedOneClearsTheProblem() = runTest {
        games(1, 2)
        settings.setTagSource(TagSource.STEAM)
        api.beforeBatch = { throw IOException("offline") }

        assertEquals(Result.retry(), worker().doWork())
        assertEquals(TagLookupResult.STEAM_UNREACHABLE, tags.status.first().problem)

        api.beforeBatch = {}
        assertEquals(Result.success(), worker().doWork())
        assertNull(tags.status.first().problem)
        assertEquals(setOf(1L, 2L), tags.tags.first().keys)
    }

    @Test fun anotherChoiceDoesNotInheritAProblem() = runTest {
        games(1)
        settings.setTagSource(TagSource.STEAM)
        // The player switches while the last request is failing.
        api.beforeBatch = {
            settings.setTagSource(TagSource.JEV)
            throw IOException("offline")
        }

        worker().doWork()
        assertNull(tags.status.first().problem)

        settings.setTagSource(TagSource.STEAM)
        tags.recordLookup(TagSource.STEAM, TagLookupResult.STEAM_UNREACHABLE)
        settings.setTagSource(TagSource.STEAM)
        assertNull(tags.status.first().problem)
    }

    @Test fun jevIsAskedByTheSameJobAndRetriedAfterATemporaryProblem() = runTest {
        bed.chooseJevFor(1L..2L)
        bed.typeSafe.reply = { throw IOException("offline") }
        assertEquals(Result.retry(), worker().doWork())
        assertEquals(TagLookupResult.TYPESAFE_UNREACHABLE, tags.status.first().problem)

        bed.typeSafe.reply = { FakeJevApi.answer("horror") }
        assertEquals(Result.success(), worker().doWork())
        assertNull(tags.status.first().problem)
        assertEquals(setOf(1L, 2L), tags.tags.first().keys)
        assertEquals(emptyList<WorkInfo>(), jobs())
    }

    @Test fun aLongBreakThatTypeSafeAsksForIsFollowedByTheNextJob() = runTest {
        bed.chooseJevFor(1L..2L)
        bed.typeSafe.reply = { FakeJevApi.error(429, retryAfter = "3600") }

        assertEquals(Result.success(), worker().doWork())

        val next = jobs().single()
        assertEquals(WorkInfo.State.ENQUEUED, next.state)
        assertEquals(3_600_000, next.initialDelayMillis)
        assertEquals(TagLookupWork.Waiting, tags.status.first().work)
    }

    @Test fun askingAgainWaitsForTheBreakThatTypeSafeAskedFor() = runTest {
        bed.chooseJevFor(1L..6L)
        for (game in 1L..6L) bed.saveAnswer(game, "horror")
        bed.typeSafe.reply = { FakeJevApi.error(429, retryAfter = "3600") }
        bed.jev.askAgain(1)
        worker().doWork()
        assertEquals(listOf("Game 1"), bed.typeSafe.asked)
        // The test runs the worker itself, so WorkManager still has the job that this run stands for.
        val afterBreak = jobs().single { it.initialDelayMillis > 0 }.id

        for (game in 2L..6L) bed.jev.askAgain(game)
        bed.jev.goOnAfterRestore(confirmedGames = 6)
        assertEquals(1, jobs().count { it.initialDelayMillis > 0 && !it.state.isFinished })
        assertEquals(afterBreak, jobs().single { it.initialDelayMillis > 0 }.id)
        assertEquals(TagLookupResult.TYPESAFE_UNREACHABLE, tags.status.first().problem)

        // The job after the break covers every request that was made in the meantime.
        bed.typeSafe.asked.clear()
        bed.typeSafe.reply = { FakeJevApi.answer("horror") }
        assertEquals(Result.success(), worker().doWork())
        assertEquals(6, bed.typeSafe.asked.size)
    }

    @Test fun aNewKeyDoesNotWaitForTheBreakOfTheEarlierOne() = runTest {
        bed.chooseJevFor(1L..2L)
        bed.typeSafe.reply = { FakeJevApi.error(429, retryAfter = "3600") }
        worker().doWork()
        assertEquals(3_600_000, jobs().single().initialDelayMillis)

        bed.jev.connect("another-key")

        assertEquals(0, jobs().single { !it.state.isFinished }.initialDelayMillis)
    }

    @Test fun afterARefusalOnlyThePlayerCanStartJevAgain() = runTest {
        bed.chooseJevFor(1L..2L)
        bed.typeSafe.reply = { FakeJevApi.error(402) }
        assertEquals(Result.success(), worker().doWork())

        tags.lookUpAfterSync()
        assertEquals(0, jobs().size)
        assertEquals(TagLookupResult.REFUSED, tags.status.first().problem)

        tags.tryAgain()
        assertEquals(WorkInfo.State.ENQUEUED, jobs().single().state)
        assertNull(tags.status.first().problem)
    }

    @Test fun aNewKeyGoesOnWithTheLookupOnlyWhileJevIsChosen() = runTest {
        bed.chooseJevFor(1L..2L)
        tags.recordLookup(TagSource.JEV, TagLookupResult.KEY_REJECTED)

        assertEquals(JevKeyCheck.ACCEPTED, bed.jev.connect("another-key"))
        assertEquals(1, jobs().size)
        assertNull(tags.status.first().problem)

        tags.choose(TagSource.OFF)
        bed.jev.connect("one-more-key")
        assertEquals(emptyList<WorkInfo>(), jobs().filter { !it.state.isFinished })
    }

    @Test fun askingAgainStartsAJob_andEndsWhenTagsAreTurnedOffOrTheSourceIsSwitched() = runTest {
        bed.chooseJevFor(1L..3L)
        for (game in 1L..3L) bed.saveAnswer(game, "horror")

        for (other in listOf(TagSource.OFF, TagSource.STEAM)) {
            tags.choose(TagSource.JEV)
            bed.jev.askAgainAboutAll(confirmedGames = 3)
            assertEquals(3, bed.jev.games.first().due)
            assertEquals(1, jobs().count { !it.state.isFinished })

            tags.choose(other)
            assertEquals(0, bed.jev.games.first().due)
            tags.choose(TagSource.JEV)
            assertEquals(Result.success(), worker().doWork())
            assertEquals(emptyList<String>(), bed.typeSafe.asked)
            assertEquals(setOf(null), tags.tags.first().values.map { it.renewal }.toSet())
        }
    }

    @Test fun jevIsNotAskedAgainWhileAnotherSourceIsChosen() = runTest {
        bed.chooseJevFor(1L..3L)
        for (game in 1L..3L) bed.saveAnswer(game, "horror")
        for (other in listOf(TagSource.OFF, TagSource.STEAM)) {
            settings.setTagSource(other)
            bed.jev.askAgain(1)
            bed.jev.askAgainAboutAll(confirmedGames = 3)
            assertEquals(0, bed.jev.games.first().due)
        }
        assertEquals(0, jobs().size)
    }

    @Test fun anAccountChangeRemovesTheOldLibrarysTagsAndKeepsSteamChosen() = runTest {
        games(1, 2)
        settings.setTagSource(TagSource.STEAM)
        worker().doWork()
        db.gameTagCacheDao().saveAnswer(TagSource.JEV.key, 1, "{}", 1)
        tags.recordLookup(TagSource.STEAM, TagLookupResult.STEAM_UNREACHABLE)

        AccountRoomReset(db).resetForAccountChange("another-account")
        settings.clearAccountDerivedState()

        assertEquals(0, tableSize())
        assertEquals(TagSource.STEAM, tags.source.first())
        assertNull(tags.status.first().problem)

        // The new library is looked up once its first sync has added games.
        api.batches.clear()
        assertEquals(Result.success(), worker().doWork())
        assertEquals(0, api.batches.size)
        games(3)
        worker().doWork()
        assertEquals(listOf(listOf(3L)), api.batches)
    }

    @Test fun anAccountChangeTurnsJevOffAndKeepsItsKey() = runTest {
        bed.chooseJevFor(1L..2L)
        worker().doWork()
        assertEquals(2, tableSize())
        bed.typeSafe.asked.clear()
        api.batches.clear()

        bed.account = "another-account"
        AccountRoomReset(db).resetForAccountChange(bed.account)
        settings.clearAccountDerivedState()
        assertEquals(TagSource.OFF, tags.source.first())
        assertEquals("the-key", bed.keys.key)
        assertEquals(0, tableSize())

        // The first sync adds the new library. Nothing about it is sent, not even to Steam.
        games(3)
        tags.lookUpAfterSync()
        assertEquals(0, jobs().size)
        assertEquals(Result.success(), worker().doWork())
        assertEquals(emptyList<Any>(), bed.typeSafe.asked + api.batches)

        tags.choose(TagSource.JEV, confirmedGames = 1)
        worker().doWork()
        assertEquals(listOf("Game 3"), bed.typeSafe.asked)
    }

    private fun jobs(): List<WorkInfo> = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(TagEnrichmentWorker.UNIQUE_WORK_NAME).get()

    private suspend fun games(vararg appIds: Long) = db.gameDao().upsertAll(appIds.map { tagTestGame(it) })

    private fun tableSize(): Int = db.query("SELECT COUNT(*) FROM game_tag_cache", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun worker() = bed.worker()
}
