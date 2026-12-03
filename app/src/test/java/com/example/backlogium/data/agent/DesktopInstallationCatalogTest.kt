package com.example.backlogium.data.agent

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.remote.dto.StoreItemAssetsDto
import com.example.backlogium.data.remote.dto.StoreItemDto
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.StoreItemsResult
import com.example.backlogium.data.repo.FakeWishlistApi
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.SteamWishlistDataSource
import com.example.backlogium.domain.SystemTimeProvider
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DesktopInstallationCatalogTest {
    @Test
    fun localGamesAppearFirstAndMissingVisibleAppsAreLookedUpTogether() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java)
            .build()
        try {
            val games = db.gameDao()
            val hiddenDao = db.hiddenGameDao()
            val localIcon = "https://fixture.example/portal.jpg"
            games.upsertAll(listOf(Game(620, "Portal 2", localIcon, 0, 0, 0)))
            hiddenDao.upsertAll(listOf(HiddenGame(42, 0)))
            val communityIcon = "35d1377200084a4034238c05b0c8930451e2fb40"
            val api = FakeWishlistApi(storeItems = {
                StoreItemsResponse(StoreItemsResult(listOf(
                    StoreItemDto(appId = 413150, success = 1, name = "Stardew Valley",
                        assets = StoreItemAssetsDto(communityIcon = communityIcon)),
                )))
            })
            val catalog = DesktopInstallationCatalog(
                games,
                HiddenGamesRepository(hiddenDao, games, db.gameGenreCacheDao(), SystemTimeProvider()),
                SteamWishlistDataSource(api),
            )
            val report = InstalledReport("desktop", 123L, mapOf(620L to 123L, 413150L to 456L, 42L to 789L, 99L to 111L))
            val (initial, resolved) = withTimeout(5_000) {
                catalog.observe(flowOf(report)).take(2).toList()
            }

            assertTrue(initial.findingDetails)
            assertEquals(DesktopInstallation(620, 123, "Portal 2", localIcon),
                initial.installations.single { it.appId == 620L })
            assertEquals(setOf(413150L, 99L), Json.parseToJsonElement(api.lastStoreItemsInput!!)
                .jsonObject.getValue("ids").jsonArray.map { it.jsonObject.getValue("appid").jsonPrimitive.long }.toSet())
            assertEquals(setOf(620L, 413150L, 99L), resolved.installations.map { it.appId }.toSet())
            assertEquals(
                DesktopInstallation(
                    413150,
                    456,
                    "Stardew Valley",
                    "https://media.steampowered.com/steamcommunity/public/images/apps/413150/$communityIcon.jpg",
                ),
                resolved.installations.single { it.appId == 413150L },
            )
            assertNull(resolved.installations.single { it.appId == 99L }.name)
        } finally {
            db.close()
        }
    }
}
