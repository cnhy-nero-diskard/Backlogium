package com.example.backlogium.data.backup

import android.app.Application
import androidx.core.net.toUri
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.FakeJevApi
import com.example.backlogium.data.repo.JevTestBed
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.di.NetworkModule
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.TagEnrichmentWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch

/** A restore can leave games for Jev to look up. None of them costs money before the player agrees. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class JevAfterRestoreTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    private val context = RuntimeEnvironment.getApplication()
    private val settings = settingsFile.create()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private lateinit var bed: JevTestBed
    private lateinit var backups: BackupRepository

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        bed = JevTestBed(settings)
        val json = NetworkModule.provideJson()
        backups = testBackupRepository(
            context, bed.db, settings, PortableBackupStore(context, json, SnapshotStore(context)),
            bed.credentials, bed.time, scope, json,
        )
    }

    @After fun tearDown() {
        scope.cancel()
        bed.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test fun aRestoreAndTheNextSyncSendNothingWhicheverSourceIsChosen() = runTest {
        for (source in TagSource.entries) {
            bed.db.clearAllTables()
            val backup = backupWithTwoMoreGames()
            settings.setTagSource(source)

            backups.importBackup(backup)
            syncAndLookUp()

            // The restore did add game 3 and show game 4 again.
            assertEquals(4, bed.db.gameDao().getAll().size)
            assertEquals(2, bed.jev.games.first().due)
            assertEquals(source.name, emptyList<String>(), bed.typeSafe.asked)
            assertEquals(source, bed.tags.source.first())
            assertEquals(source == TagSource.JEV, bed.tags.status.first().isOnHold)
        }
    }

    @Test fun theyAreLookedUpOnceThePlayerAgrees_andLaterGamesFollowByThemselves() = runTest {
        backups.importBackup(backupWithTwoMoreGames())

        // A game that is added in the meantime waits with them and is part of the number the player sees.
        addGame(5)
        syncAndLookUp()
        assertEquals(emptyList<String>(), bed.typeSafe.asked)
        assertEquals(3, bed.jev.games.first().due)

        bed.jev.goOnAfterRestore(confirmedGames = 3)
        assertEquals(1, waitingJobs())
        bed.worker().doWork()
        assertEquals(listOf("Game 3", "Game 4", "Game 5"), bed.typeSafe.asked)
        assertFalse(bed.tags.status.first().needsPlayer)

        addGame(6)
        syncAndLookUp()
        assertEquals("Game 6", bed.typeSafe.asked.last())
    }

    @Test fun withNothingToLookUpLaterGamesFollowByThemselves() = runTest {
        bed.chooseJevFor(1L..3L)
        bed.saveAnswer(1, "horror")
        bed.saveAnswer(2)
        val backup = backup()
        // Only the phone knows that Jev cannot answer for game 3.
        bed.cache.saveRefusal(TagSource.JEV.key, 3, bed.time.now)
        hide(2)

        backups.importBackup(backup)
        assertFalse(bed.tags.status.first().needsPlayer)
        addGame(4)
        syncAndLookUp()

        assertEquals(listOf("Game 4"), bed.typeSafe.asked)
    }

    @Test fun aRunningLookupStopsAndKeepsItsAnswers() = runTest {
        bed.chooseJevFor(1L..12L)
        val backup = backup()
        bed.typeSafe.reply = { game ->
            if (game == "Game 1") backups.importBackup(backup)
            FakeJevApi.answer("horror")
        }

        assertEquals(TagLookupResult.STOPPED, bed.lookup.run().result)

        // Four games are asked about at a time, and those were on their way already.
        assertEquals(4, bed.typeSafe.asked.size)
        assertEquals(4, bed.tags.tags.first().size)
        assertTrue(bed.tags.status.first().isOnHold)
    }

    @Test fun closingTheAppRightAfterTheMergeLeavesNoGap() = runTest {
        val backup = backupWithTwoMoreGames()
        testMergeEngine(bed.db, bed.credentials, bed.time).mergeRawWithLockHeld(backup)

        syncAndLookUp()

        assertEquals(emptyList<String>(), bed.typeSafe.asked)
        assertTrue(bed.tags.status.first().isOnHold)
    }

    @Test fun aFailedRestoreHoldsNothing() = runTest {
        val backup = backupWithTwoMoreGames()
        // The last write of an import. Everything before it is part of the same transaction.
        val crashing = object : PlayerProfileDao by bed.db.playerProfileDao() {
            override suspend fun markPendingImportRecompute(): Unit = error("The app was closed")
        }
        val engine = testMergeEngine(bed.db, bed.credentials, bed.time, crashing)
        assertThrows(IllegalStateException::class.java) {
            runBlocking { engine.mergeRawWithLockHeld(backup) }
        }

        // The player agreed to this game when it was added, not to anything from the backup.
        addGame(5)
        syncAndLookUp()

        assertEquals(listOf("Game 5"), bed.typeSafe.asked)
    }

    @Test fun onlyAgreeingOrChoosingJevAnewEndsTheHold() = runTest {
        backups.importBackup(backupWithTwoMoreGames())
        bed.tags.recordLookup(TagSource.JEV, TagLookupResult.KEY_REJECTED)

        bed.tags.tryAgain()
        bed.worker().doWork()
        bed.jev.connect("another-key")
        bed.worker().doWork()
        assertEquals(emptyList<String>(), bed.typeSafe.asked)
        assertTrue(bed.tags.status.first().isOnHold)

        // Choosing Jev has a confirmation of its own.
        bed.tags.choose(TagSource.STEAM)
        bed.tags.choose(TagSource.JEV, confirmedGames = 2)
        bed.worker().doWork()
        assertEquals(listOf("Game 3", "Game 4"), bed.typeSafe.asked)
    }

    // --- The player confirms while a restore is running ---------------------------------------------

    @Test fun choosingJevJustBeforeTheMergeDoesNotCoverItsGames() = runTest {
        val backup = backupWithTwoMoreGames()
        settings.setTagSource(TagSource.OFF)
        addGame(5)
        assertEquals(1, bed.jev.games.first().due)
        // The merge reads the account before its first write.
        var isChosen = false
        val credentials = object : CredentialsProvider {
            override suspend fun currentCredentials(): CredentialsState.Configured? {
                if (!isChosen) {
                    isChosen = true
                    bed.tags.choose(TagSource.JEV, confirmedGames = 1)
                }
                return bed.credentials.currentCredentials()
            }
        }

        testMergeEngine(bed.db, credentials, bed.time).mergeRawWithLockHeld(backup)

        assertTrue(isChosen)
        assertOnlyAskedAfterAnotherConfirmation(games = 3)
    }

    @Test fun confirmingDuringTheMergeDoesNotCoverItsGames() {
        val confirmations = mapOf<String, suspend () -> Unit>(
            "choosing Jev" to { bed.tags.choose(TagSource.JEV, confirmedGames = 1) },
            "going on after an earlier restore" to {
                settings.setTagSource(TagSource.JEV)
                bed.jev.goOnAfterRestore(confirmedGames = 1)
            },
        )
        for ((name, confirm) in confirmations) runTest {
            bed.db.clearAllTables()
            bed.typeSafe.asked.clear()
            val backup = backupWithTwoMoreGames()
            settings.setTagSource(TagSource.OFF)
            addGame(5)

            mergeWhile(backup) { confirm() }

            assertEquals(name, 3, bed.jev.games.first().due)
            assertOnlyAskedAfterAnotherConfirmation(games = 3)
        }
    }

    @Test fun askingAgainDuringTheMergeDoesNotCoverItsAnswers() = runTest {
        bed.chooseJevFor(1L..3L)
        for (game in 1L..3L) bed.saveAnswer(game, "horror")
        val backup = backup()
        bed.db.openHelper.writableDatabase.execSQL("DELETE FROM games WHERE appId > 1")

        // The backup leaves nothing to look up, so the restore alone holds nothing.
        mergeWhile(backup) { bed.jev.askAgainAboutAll(confirmedGames = 1) }

        assertOnlyAskedAfterAnotherConfirmation(games = 3)
    }

    /** Runs [confirm] while the merge is writing. Its own writes have to wait until the merge has ended. */
    private suspend fun mergeWhile(backup: BackupFile, confirm: suspend () -> Unit) {
        lateinit var confirmation: Job
        val profiles = object : PlayerProfileDao by bed.db.playerProfileDao() {
            // The last write of an import.
            override suspend fun markPendingImportRecompute() {
                val hasStarted = CountDownLatch(1)
                confirmation = CoroutineScope(Dispatchers.IO).launch {
                    hasStarted.countDown()
                    confirm()
                }
                hasStarted.await()
                Thread.sleep(100)
                assertTrue(confirmation.isActive)
                bed.db.playerProfileDao().markPendingImportRecompute()
            }
        }
        testMergeEngine(bed.db, bed.credentials, bed.time, profiles).mergeRawWithLockHeld(backup)
        confirmation.join()
    }

    private suspend fun assertOnlyAskedAfterAnotherConfirmation(games: Int) {
        assertEquals(TagSource.JEV, bed.tags.source.first())
        bed.worker().doWork()
        assertEquals(emptyList<String>(), bed.typeSafe.asked)
        assertTrue(bed.tags.status.first().isOnHold)

        bed.jev.goOnAfterRestore(confirmedGames = games)
        bed.worker().doWork()
        assertEquals(games, bed.typeSafe.asked.size)
    }

    /**
     * Jev has answered for games 1 and 2. The backup also has games 3 and 4 without an answer. The
     * phone has since lost game 3 and hidden game 4.
     */
    private suspend fun backupWithTwoMoreGames(): BackupFile {
        bed.chooseJevFor(1L..4L)
        bed.saveAnswer(1, "horror")
        bed.saveAnswer(2)
        val backup = backup()
        bed.db.openHelper.writableDatabase.execSQL("DELETE FROM games WHERE appId = 3")
        hide(4)
        return backup
    }

    /** Exports to a file and reads it back, like the player would. */
    private suspend fun backup(): BackupFile {
        val target = File(context.cacheDir, "backup.json").toUri()
        backups.exportTo(target)
        return (backups.parseFrom(target) as ParsedBackup.Valid).file
    }

    private suspend fun hide(game: Long) =
        bed.db.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = game, hiddenAt = bed.time.now)))

    private suspend fun addGame(game: Long) = bed.db.gameDao().upsertAll(listOf(tagTestGame(game)))

    private suspend fun syncAndLookUp() {
        bed.tags.lookUpAfterSync()
        bed.worker().doWork()
    }

    private fun waitingJobs(): Int = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(TagEnrichmentWorker.UNIQUE_WORK_NAME).get().count { !it.state.isFinished }
}
