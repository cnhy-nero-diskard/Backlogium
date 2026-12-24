package com.example.backlogium.data.backup

import android.app.Application
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.InMemoryJevKeyStore
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.data.repo.JevRepository
import com.example.backlogium.data.repo.TagTestTime
import com.example.backlogium.data.repo.jevApi
import com.example.backlogium.data.repo.leaksInto
import com.example.backlogium.data.repo.tagTestDatabase
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.TagSource
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.TagEnrichmentScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
        for (db in listOf(old, new)) {
            db.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
            db.gameDao().upsertAll(listOf(tagTestGame(1), tagTestGame(2)))
        }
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

    @Test fun theTypeSafeKeyStaysOutOfABackup() = runBlocking {
        val before = export()
        val key = "ts-Q7wX2mV9kLr4ZpB8"
        MockWebServer().use { server ->
            server.enqueue(MockResponse())
            val tags = GameTagRepository(
                old.gameTagCacheDao(), oldPhone.create(), TagEnrichmentScheduler(RuntimeEnvironment.getApplication()),
            )
            val jev = JevRepository(InMemoryJevKeyStore(), jevApi(server), old.gameTagCacheDao(), tags, TagTestTime())
            assertEquals(JevKeyCheck.ACCEPTED, jev.connect(key))
        }

        assertEquals(before, export())
        assertFalse(key.leaksInto(encoded(export())))
    }

    @Test fun aRestoreLeavesTheChosenSourceAndSteamsTagsAlone() = runBlocking {
        oldPhone.create().setTagSource(TagSource.OFF)
        newPhone.create().setTagSource(TagSource.STEAM)
        new.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, STEAM_TAGS, time.now)
        val saved = new.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first()

        restore(export())

        assertEquals(TagSource.STEAM, newPhone.create().tagSourceFlow.first())
        assertEquals(saved, new.gameTagCacheDao().observeAnswers(TagSource.STEAM.key).first())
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
    ).buildExport()

    private suspend fun restore(file: BackupFile) = BackupMergeEngine(
        gameDao = new.gameDao(),
        sessionDao = new.sessionDao(),
        dailyProgressDao = new.dailyProgressDao(),
        hltbDataDao = new.hltbDataDao(),
        achievementDao = new.achievementDao(),
        gameAchievementSyncDao = new.gameAchievementSyncDao(),
        playerProfileDao = new.playerProfileDao(),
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
    ).merge(file, RuleConfig())

    private fun encoded(file: BackupFile) = Json.encodeToString(BackupFile.serializer(), file)

    private object Connected : CredentialsProvider {
        override suspend fun currentCredentials() = CredentialsState.Configured("steam-key", ACCOUNT)
    }

    private companion object {
        const val ACCOUNT = "76561198000000000"
        const val STEAM_TAGS = """[{"id":1742,"name":"Story Rich","weight":9}]"""
    }
}
