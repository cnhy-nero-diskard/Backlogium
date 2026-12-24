package com.example.backlogium.data.backup

import android.app.Application
import androidx.core.net.toUri
import androidx.room.withTransaction
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.repo.JevAnswer
import com.example.backlogium.data.repo.JevAnswerCodec
import com.example.backlogium.data.repo.JevTagQuestions
import com.example.backlogium.data.repo.JevTestBed
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.di.NetworkModule
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Jev's answers are an extra. They have to fit beside a large library and never cost it a backup. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupSizeLimitTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()

    private val context = RuntimeEnvironment.getApplication()
    private val json = NetworkModule.provideJson()
    private val settings = settingsFile.create()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val target = File(context.cacheDir, "backup.json")
    private lateinit var documents: BackupTestDocumentsProvider
    private lateinit var bed: JevTestBed
    private lateinit var portable: PortableBackupStore
    private lateinit var backups: BackupRepository

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        documents = BackupTestDocumentsProvider(context)
        bed = JevTestBed(settings)
        portable = PortableBackupStore(context, json, SnapshotStore(context))
        backups = testBackupRepository(
            context, bed.db, settings, portable, bed.credentials, bed.time, scope, json,
        )
    }

    @After fun tearDown() {
        scope.cancel()
        bed.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test fun everyAnswerForFiveThousandGamesFitsAndIsImported() = runTest(timeout = 2.minutes) {
        largestExpectedLibrary()

        assertEquals(BackupExport.COMPLETE, backups.exportTo(target.toUri()))

        // The estimate beside the limit says 12.7 MB. A larger format has to be weighed there again.
        assertTrue("${target.length()} bytes", target.length() in 12_000_000..13_000_000)
        val backup = (backups.parseFrom(target.toUri()) as ParsedBackup.Valid).file
        bed.db.clearAllTables()
        backups.importBackup(backup)
        assertEquals(5_000, bed.db.gameDao().getAll().size)
        assertEquals(ANSWER, bed.cache.find(TagSource.JEV.key, 5_000)?.answerJson)
        assertEquals(5_000, bed.cache.answers(TagSource.JEV.key).size)
    }

    @Test fun anAutomaticBackupIsSavedWithoutThemAndSaysSo() = runTest(timeout = 2.minutes) {
        libraryJustBelowTheLimit()
        portable.selectFolder(BackupTestDocumentsProvider.tree(), SafBackupDocuments.READ_WRITE)
        // The app is closed once the file has its final name. The next start finishes the record.
        documents.afterRename = { throw AppClosed() }
        try {
            backups.afterSuccessfulSync(bed.account) { true }
        } catch (_: AppClosed) {
            documents.afterRename = null
        }

        portable.refresh()
        val status = backups.backupStatus.value
        assertEquals(BackupAttempt.Saved, status.attempt)
        assertEquals(bed.time.now, status.lastVerifiedAt)
        val entry = status.entries.single()
        assertTrue(entry.leavesOutJev)
        val saved = (backups.parseStoredBackup(entry) as ParsedBackup.Valid).file
        assertEquals(LONG_NAMES, saved.games.size)
        assertEquals(0, saved.jevAnswers.size)

        // Once there is room again, they are part of the next backup.
        bed.db.openHelper.writableDatabase.execSQL("DELETE FROM games WHERE appId > 3000")
        bed.time.now += settings.autoSnapshotSettingsFlow.first().intervalHours.hours.inWholeMilliseconds
        backups.afterSuccessfulSync(bed.account) { true }
        assertEquals(listOf(false, true), backups.backupStatus.value.entries.map { it.leavesOutJev })
    }

    @Test fun aManualExportLeavesThemOutAndCanBeImported() = runTest(timeout = 2.minutes) {
        libraryJustBelowTheLimit()

        assertEquals(BackupExport.WITHOUT_JEV_ANSWERS, backups.exportTo(target.toUri()))

        assertTrue("${target.length()} bytes", target.length() in 32_000_000..BackupRepository.MAX_IMPORT_BYTES)
        val exported = (backups.parseFrom(target.toUri()) as ParsedBackup.Valid).file
        assertEquals(LONG_NAMES, exported.games.size)
        assertEquals(0, exported.jevAnswers.size)
        backups.importBackup(exported)
        assertEquals("the phone keeps its answers", LONG_NAMES, bed.cache.answers(TagSource.JEV.key).size)
    }

    @Test fun aBackupThatIsTooLargeWithoutThemIsTreatedAsBefore() = runTest(timeout = 2.minutes) {
        libraryJustBelowTheLimit()
        bed.db.gameDao().upsertAll((5_001L..5_500L).map(::gameWithALongName))
        portable.selectFolder(BackupTestDocumentsProvider.tree(), SafBackupDocuments.READ_WRITE)

        backups.afterSuccessfulSync(bed.account) { true }
        assertEquals(BackupAttempt.InvalidBackup, backups.backupStatus.value.attempt)
        assertFalse(backups.backupStatus.value.entries.any())

        assertEquals(BackupExport.COMPLETE, backups.exportTo(target.toUri()))
        assertTrue(backups.parseFrom(target.toUri()) is ParsedBackup.TooLarge)
        assertTrue(target.readText().contains("\"jevAnswers\""))
    }

    /** The extreme account behind [BackupRepository.MAX_IMPORT_BYTES], with an answer for every game. */
    private suspend fun largestExpectedLibrary() = bed.db.withTransaction {
        val end = bed.time.now
        bed.db.gameDao().upsertAll((1L..5_000L).map { tagTestGame(it).copy(name = "A game with an ordinary name $it") })
        for (game in 1L..5_000L) answer(game)
        bed.db.hltbDataDao().upsertAll((1L..5_000L).map {
            HltbData(it, it, 600, 900, 1_800, 1_000, fetchedAt = end, matchStatus = HltbMatchStatus.RESOLVED)
        })
        bed.db.achievementDao().upsertAll((1L..20_000L).map {
            Achievement(
                appId = it % 5_000 + 1, apiName = "ACHIEVEMENT_$it", displayName = "An achievement $it",
                unlocked = true, unlockedAt = end - it * 60_000, globalPercent = 12.5, snapshotPercent = 12.5,
                description = "Do something remarkable", fetchedAt = end,
            )
        })
        val firstDay = LocalDate.parse("2017-01-01")
        for (day in 0L until 3_650L) {
            bed.db.dailyProgressDao().upsert(DailyProgress(firstDay.plusDays(day).toString(), 150, 30, questMet = true))
        }
        val firstSession = end - 3_650.days.inWholeMilliseconds
        for (number in 0L until 18_250L) {
            val start = firstSession + number * (1.days / 5).inWholeMilliseconds
            bed.db.sessionDao().insert(
                Session(
                    appId = number % 5_000 + 1, startAt = start, endAt = start + 30.minutes.inWholeMilliseconds,
                    minutes = 30, open = false,
                ),
            )
        }
    }

    /** Long names fill almost the whole limit. The answers would take 3.4 MB more. */
    private suspend fun libraryJustBelowTheLimit() = bed.db.withTransaction {
        bed.db.gameDao().upsertAll((1L..LONG_NAMES).map(::gameWithALongName))
        for (game in 1L..LONG_NAMES) answer(game)
    }

    private fun gameWithALongName(appId: Long) = tagTestGame(appId).copy(name = "$appId ".padEnd(8_000, 'n'))

    private suspend fun answer(game: Long) =
        bed.cache.saveAnswer(TagSource.JEV.key, game, ANSWER, bed.time.now)

    private class AppClosed : Error()

    private companion object {
        const val LONG_NAMES = 4_000

        /** Two decimals, like TypeSafe's own answers. */
        val ANSWER = JevAnswerCodec.encode(
            JevAnswer(JevTagQuestions.MODEL, JevTagQuestions.VERSION, JevTagQuestions.all.associate { it.id to 0.87 }),
        )
    }
}
