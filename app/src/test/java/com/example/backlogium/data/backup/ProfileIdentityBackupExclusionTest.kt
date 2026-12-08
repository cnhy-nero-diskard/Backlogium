package com.example.backlogium.data.backup

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.test.SettingsDataStoreRule
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The player profile's identity preference describes how this phone presents a screenshot, not the
 * player's progress, so a backup never carries it (issue170 design: "Backing up the identity
 * preference" is a non-goal). A restore onto a new device shows identity again by default.
 */
@RunWith(RobolectricTestRunner::class)
class ProfileIdentityBackupExclusionTest {
    @get:Rule val settingsFixture = SettingsDataStoreRule()

    private val db = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
    ).allowMainThreadQueries().build()

    @After fun tearDown() = db.close()

    @Test
    fun exportCarriesNoProfileIdentityPreference() = runBlocking {
        val settings = settingsFixture.create()
        settings.setProfileIdentityVisible(false)

        val file = BackupExportMapper(
            gameDao = db.gameDao(),
            gameAchievementSyncDao = db.gameAchievementSyncDao(),
            achievementDao = db.achievementDao(),
            sessionDao = db.sessionDao(),
            dailyProgressDao = db.dailyProgressDao(),
            hltbDataDao = db.hltbDataDao(),
            playerProfileDao = db.playerProfileDao(),
            collectionDao = db.collectionDao(),
            hiddenGameDao = db.hiddenGameDao(),
            gamePreferenceDao = db.gamePreferenceDao(),
            excludedSharedGameDao = db.excludedSharedGameDao(),
            settings = settings,
            credentials = object : CredentialsProvider {
                override suspend fun currentCredentials() = null
            },
            time = object : TimeProvider {
                override fun nowMillis() = 1_765_000_000_000L
                override fun zone(): ZoneId = ZoneId.of("UTC")
                override fun today(): LocalDate = LocalDate.of(2026, 12, 8)
            },
            transaction = RoomDatabaseTransactionScope(db),
        ).buildExport()

        val encoded = Json.encodeToString(BackupFile.serializer(), file)
        assertFalse(encoded, encoded.contains("profile_identity", ignoreCase = true))
        assertFalse(encoded, encoded.contains("identityVisible", ignoreCase = true))
    }
}
