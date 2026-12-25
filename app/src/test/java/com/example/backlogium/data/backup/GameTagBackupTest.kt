package com.example.backlogium.data.backup

import android.app.Application
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.entity.GameTagCache
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.InMemoryJevKeyStore
import com.example.backlogium.data.repo.InMemoryPreferences
import com.example.backlogium.data.repo.JevAnswerCodec
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.data.repo.JevRepository
import com.example.backlogium.data.repo.JevUsageCounter
import com.example.backlogium.data.repo.JevTagRules
import com.example.backlogium.data.repo.TagTestTime
import com.example.backlogium.data.repo.jevApi
import com.example.backlogium.data.repo.leaksInto
import com.example.backlogium.data.repo.saveJevAnswer
import com.example.backlogium.data.repo.tagTestDatabase
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.di.NetworkModule
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.TagSource
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.TagEnrichmentScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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

/** What a backup says about game tags, and what a restore leaves alone. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GameTagBackupTest {
    @get:Rule val oldPhone = SettingsDataStoreRule()
    @get:Rule val newPhone = SettingsDataStoreRule()

    private val time = TagTestTime()
    private lateinit var old: BacklogiumDatabase
    private lateinit var new: BacklogiumDatabase

    @Before fun setUp() = runBlocking {
        old = tagTestDatabase()
        new = tagTestDatabase()
        for (db in listOf(old, new)) db.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        old.addGames()
    }

    @After fun tearDown() {
        old.close()
        new.close()
    }

    @Test fun steamsTagsAndTheChosenSourceStayOutOfABackup() = runBlocking {
        val before = export()
        oldPhone.create().setTagSource(TagSource.STEAM)
        old.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, STEAM_TAGS, time.now)

        assertEquals(before, export())
        assertFalse(encoded(export()).contains("Story Rich"))
    }

    @Test fun theTypeSafeKeyAndAWaitingRequestStayOutOfABackup() = runBlocking {
        old.gameTagCacheDao().saveJevAnswer(1, "horror", at = EARLIER)
        val before = export()
        val key = "ts-Q7wX2mV9kLr4ZpB8"
        MockWebServer().use { server ->
            server.enqueue(MockResponse())
            val tags = GameTagRepository(
                old.gameTagCacheDao(), oldPhone.create(), TagEnrichmentScheduler(RuntimeEnvironment.getApplication()),
            )
            val keys = InMemoryJevKeyStore()
            val usage = JevUsageCounter(InMemoryPreferences(), keys, time)
            val jev = JevRepository(keys, jevApi(server), old.gameTagCacheDao(), tags, usage, time)
            assertEquals(JevKeyCheck.ACCEPTED, jev.connect(key))
        }
        oldPhone.create().setTagSource(TagSource.JEV)
        old.gameTagCacheDao().askJevAgainAboutAll(time.now)
        old.gameTagCacheDao().saveRefusal(TagSource.JEV.key, 2, time.now)

        assertEquals(before, export())
        assertFalse(key.leaksInto(encoded(export())))
    }

    @Test fun jevsAnswersSurviveAReinstall() = runBlocking {
        old.gameTagCacheDao().saveJevAnswer(1, "horror", "roguelike", at = EARLIER)
        // An older answer for a hidden game without any tag.
        old.gameTagCacheDao().saveJevAnswer(2, at = EARLIER - 1, questions = 0, model = "jev-1.15.0")
        old.hiddenGameDao().upsertAll(listOf(HiddenGame(appId = 2, hiddenAt = EARLIER)))

        restore((parsed(export()) as ParsedBackup.Valid).file)

        assertEquals(2, new.jevAnswers().size)
        assertEquals(old.jevAnswers(), new.jevAnswers())
    }

    @Test fun aBackupWithoutJevsAnswersLeavesThePhonesAlone() = runBlocking {
        new.addGames()
        new.gameTagCacheDao().saveJevAnswer(1, "horror", at = EARLIER)
        val saved = new.jevAnswers()
        val file = export()
        assertFalse(encoded(file).contains("jevAnswers"))

        restore(file)

        assertEquals(saved, new.jevAnswers())
    }

    @Test fun theLaterAnswerWinsAndATieKeepsThePhones() = runBlocking {
        new.addGames()
        for (game in 1L..4L) old.gameTagCacheDao().saveJevAnswer(game, "horror", at = EARLIER)
        new.gameTagCacheDao().saveJevAnswer(1, "roguelike", at = EARLIER - 1)
        new.gameTagCacheDao().saveJevAnswer(2, "roguelike", at = EARLIER)
        new.gameTagCacheDao().saveJevAnswer(3, "roguelike", at = EARLIER + 1)
        new.gameTagCacheDao().saveRefusal(TagSource.JEV.key, 4, declinedAt = EARLIER + 1)

        // Another account's backup is merged by the same rule.
        for (account in listOf(ACCOUNT, "76561198000000001")) {
            restore(export().copy(identity = BackupIdentity(account)))

            val tags = new.jevAnswers().map { row ->
                val answer = checkNotNull(JevAnswerCodec.decodeOrNull(checkNotNull(row.answerJson)))
                JevTagRules.reported(answer).single().label
            }
            assertEquals(listOf("Horror", "Roguelike", "Roguelike", "Horror"), tags)
            assertEquals(listOf(EARLIER, EARLIER, EARLIER + 1, EARLIER), new.jevAnswers().map { it.answeredAt })
        }
    }

    @Test fun anInvalidAnswerRejectsTheBackup() = runBlocking {
        for (game in 1L..2L) old.gameTagCacheDao().saveJevAnswer(game, "horror", at = EARLIER)
        val valid = export()
        assertTrue(parsed(valid) is ParsedBackup.Valid)
        val (first, second) = valid.jevAnswers

        for ((invalid, reason) in listOf(
            first.copy(appId = 0) to "malformed appId 0",
            first.copy(appId = 99) to "references absent game 99",
            second.copy(answeredAt = first.answeredAt) to "duplicate appId 2",
            first.copy(answeredAt = "yesterday") to "unparseable answeredAt 'yesterday'",
            first.copy(answeredAt = "1970-01-01T00:00:00Z") to "outside the supported range",
            first.copy(answeredAt = "2200-01-01T00:00:00Z") to "outside the supported range",
            first.copy(probabilities = first.probabilities + ("horror" to 1.01)) to "probability outside 0..1",
            first.copy(probabilities = first.probabilities + ("horror" to -0.01)) to "probability outside 0..1",
        )) {
            val parsed = parsed(valid.copy(jevAnswers = listOf(second, invalid)))
            val problem = (parsed as ParsedBackup.Invalid).problems.single()
            assertEquals("jevAnswer", problem.recordType)
            assertEquals(1, problem.index)
            assertTrue(problem.detail, problem.detail.contains(reason))
        }
    }

    @Test fun anInterruptedImportSavesNoAnswer() = runBlocking {
        old.gameTagCacheDao().saveJevAnswer(1, "horror", at = EARLIER)
        // The last write of an import. Everything before it is part of the same transaction.
        val crashing = object : PlayerProfileDao by new.playerProfileDao() {
            override suspend fun markPendingImportRecompute(): Unit = error("The app was closed")
        }

        assertThrows(IllegalStateException::class.java) { runBlocking { restore(export(), crashing) } }

        assertEquals(emptyList<GameTagCache>(), new.jevAnswers())
    }

    @Test fun aRestoreLeavesTheChosenSourceAndSteamsTagsAlone() = runBlocking {
        new.addGames()
        old.gameTagCacheDao().saveJevAnswer(1, "horror", at = EARLIER)
        oldPhone.create().setTagSource(TagSource.JEV)
        newPhone.create().setTagSource(TagSource.STEAM)
        new.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, STEAM_TAGS, time.now)
        val saved = new.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first()

        restore(export())

        assertEquals(TagSource.STEAM, newPhone.create().tagSourceFlow.first())
        assertEquals(saved, new.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first())
    }

    private suspend fun BacklogiumDatabase.addGames() = gameDao().upsertAll((1L..4L).map { tagTestGame(it) })

    private suspend fun BacklogiumDatabase.jevAnswers() = gameTagCacheDao().answers(TagSource.JEV.key)

    /** What the import makes of [file] once it has been written. */
    private fun parsed(file: BackupFile): ParsedBackup {
        val target = File.createTempFile("game-tags-", ".json")
        return try {
            writeBoundedBackup(json, file, target)
            parseStagedBackup(json, target)
        } finally {
            target.delete()
        }
    }

    private suspend fun export(): BackupFile = BackupExportMapper(
        gameDao = old.gameDao(),
        gameAchievementSyncDao = old.gameAchievementSyncDao(),
        achievementDao = old.achievementDao(),
        sessionDao = old.sessionDao(),
        dailyProgressDao = old.dailyProgressDao(),
        hltbDataDao = old.hltbDataDao(),
        playerProfileDao = old.playerProfileDao(),
        collectionDao = old.collectionDao(),
        hiddenGameDao = old.hiddenGameDao(),
        gamePreferenceDao = old.gamePreferenceDao(),
        excludedSharedGameDao = old.excludedSharedGameDao(),
        settings = oldPhone.create(),
        credentials = Connected,
        time = time,
        transaction = RoomDatabaseTransactionScope(old),
        gameTagCacheDao = old.gameTagCacheDao(),
    ).buildExport()

    private suspend fun restore(
        file: BackupFile, profile: PlayerProfileDao = new.playerProfileDao(),
    ) = BackupMergeEngine(
        gameDao = new.gameDao(),
        sessionDao = new.sessionDao(),
        dailyProgressDao = new.dailyProgressDao(),
        hltbDataDao = new.hltbDataDao(),
        achievementDao = new.achievementDao(),
        gameAchievementSyncDao = new.gameAchievementSyncDao(),
        playerProfileDao = profile,
        collectionDao = new.collectionDao(),
        hiddenGameDao = new.hiddenGameDao(),
        gamePreferenceDao = new.gamePreferenceDao(),
        excludedSharedGameDao = new.excludedSharedGameDao(),
        gamificationUpdater = GamificationUpdater(
            new.sessionDao(), new.dailyProgressDao(), new.playerProfileDao(), new.hltbDataDao(),
            new.achievementDao(), new.gameDao(), new.hiddenGameDao(),
        ),
        time = time,
        transaction = RoomDatabaseTransactionScope(new),
        derivedStateWrites = DerivedStateWriteCoordinator(),
        credentials = Connected,
        gameTagCacheDao = new.gameTagCacheDao(),
    ).merge(file, RuleConfig())

    private fun encoded(file: BackupFile) = json.encodeToString(BackupFile.serializer(), file)

    private object Connected : CredentialsProvider {
        override suspend fun currentCredentials() = CredentialsState.Configured("steam-key", ACCOUNT)
    }

    private companion object {
        const val ACCOUNT = "76561198000000000"
        const val STEAM_TAGS = """[{"id":1742,"name":"Story Rich","weight":9}]"""
        const val EARLIER = 1_790_000_000_123L
        val json = NetworkModule.provideJson()
    }
}
