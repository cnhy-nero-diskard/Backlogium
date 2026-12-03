package com.example.backlogium.data.local.dao

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameRecoveryState
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.domain.GameSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SteamLibraryStatsDaoTest {
    @Test
    fun reportsOnlyOwnedSteamObservationsForTheSyncedAccount() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
        ).build()
        try {
            val steamId = "76561198000000000"
            val profileDao = database.playerProfileDao()
            val stats = profileDao.observeSteamLibraryStats()
            profileDao.upsert(PlayerProfile(steamId = steamId, personaName = "Player", steamLevel = 24))
            assertNull(stats.first())

            profileDao.updateSyncStatus(lastSyncAt = 100L, lastSyncError = null)
            assertEquals(SteamLibraryStatsRow(steamId, "Player", 24, 0, 0L), stats.first())

            val owned = Game(1L, "Owned", "", Int.MAX_VALUE, 0, Int.MAX_VALUE)
            database.gameDao().upsertAll(listOf(
                owned,
                owned.copy(appId = 2L),
                owned.copy(appId = 3L),
                owned.copy(appId = 4L, source = GameSource.FAMILY_SHARED),
                owned.copy(appId = 5L),
            ))
            database.hiddenGameDao().upsertAll(listOf(HiddenGame(2L, 100L)))
            val observation = GameRecoveryState(steamId, 1L, 1L, Int.MAX_VALUE.toLong(), lastObservationAt = 100L)
            val recoveryDao = database.playtimeRecoveryDao()
            recoveryDao.upsertState(observation)
            recoveryDao.upsertState(observation.copy(appId = 2L))
            recoveryDao.upsertState(observation.copy(account = "76561198000000001", appId = 3L))
            recoveryDao.upsertState(observation.copy(appId = 4L))
            recoveryDao.upsertState(observation.copy(appId = 5L, lastObservationAt = null))

            assertEquals(SteamLibraryStatsRow(steamId, "Player", 24, 2, 4_294_967_294L), stats.first())
        } finally {
            database.close()
        }
    }
}
