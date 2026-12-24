package com.example.backlogium.data.repo

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.remote.SteamTagApi
import com.example.backlogium.data.remote.dto.StoreItemBasicInfoDto
import com.example.backlogium.data.remote.dto.StoreItemDto
import com.example.backlogium.data.remote.dto.StoreItemTagDto
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.StoreItemsResult
import com.example.backlogium.data.remote.dto.TagListResponse
import com.example.backlogium.domain.TimeProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate
import java.time.ZoneId

/** Room leaves foreign keys off for in-memory databases, while the shipped one has them on. */
internal fun tagTestDatabase(): BacklogiumDatabase = Room.inMemoryDatabaseBuilder(
    RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
).allowMainThreadQueries().build()
    .also { it.openHelper.writableDatabase.setForeignKeyConstraintsEnabled(true) }

internal fun tagTestGame(appId: Long, name: String = "Game $appId") = Game(
    appId = appId, name = name, iconUrl = "", playtimeForever = 0, playtime2Weeks = 0, lastPlaytime = 0,
)

/** The real library over [db], with [tags] joined in and no network. */
internal fun tagTestLibrary(
    db: BacklogiumDatabase,
    tags: GameTagRepository,
    time: TimeProvider = TagTestTime(),
): GameRepository {
    val hidden = HiddenGamesRepository(db.hiddenGameDao(), db.gameDao(), db.gameGenreCacheDao(), time)
    return GameRepository(
        gameDao = db.gameDao(),
        hltbRepository = HltbRepository(
            OfflineHltbSource, db.hltbDataDao(), HltbDatasetLookup { null }, db.hiddenGameDao(), Json, time,
        ),
        gameGenreRepository = GameGenreRepository(
            db.gameGenreCacheDao(), SteamStoreGenreDataSource(OfflineStoreApi), time,
        ),
        hiddenGamesRepository = hidden,
        steamApi = OfflineSteamApiDouble,
        sessionRepository = SessionRepository(db.sessionDao(), hidden, time, database = db),
        time = time,
        tags = tags,
    )
}

/** A clock that tests can move. */
internal class TagTestTime(var now: Long = 1_800_000_000_000L) : TimeProvider {
    override fun nowMillis(): Long = now
    override fun zone(): ZoneId = ZoneId.of("UTC")
    override fun today(): LocalDate = LocalDate.of(2027, 1, 15)

    companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}

/** Answers for any app id with [tagIds], and records what was asked. Names are Steam's real ones. */
internal class LibraryTagApi(var tagIds: (Long) -> List<Long>? = { listOf(STORY_RICH) }) : SteamTagApi {
    /** Null for a game that this answer describes only on its own Store page. */
    var description: (Long) -> String? = { "About game $it" }

    val batches = mutableListOf<List<Long>>()
    var nameRequests = 0

    /** Runs before a batch is answered, for example to fail it. */
    var beforeBatch: suspend (index: Int) -> Unit = {}

    override suspend fun getTagList(language: String): TagListResponse {
        nameRequests++
        return json.decodeFromString(storeFixture("gettaglist-english.json"))
    }

    override suspend fun getStoreItems(inputJson: String): StoreItemsResponse {
        val ids = Json.parseToJsonElement(inputJson).jsonObject.getValue("ids").jsonArray
            .map { it.jsonObject.getValue("appid").jsonPrimitive.long }
        batches += ids
        beforeBatch(batches.lastIndex)
        return StoreItemsResponse(StoreItemsResult(ids.map(::item)))
    }

    private fun item(appId: Long): StoreItemDto {
        val tags = tagIds(appId) ?: return StoreItemDto(id = appId, appId = 0, success = REFUSED)
        return StoreItemDto(
            id = appId, appId = appId, success = STORE_ITEM_ANSWERED,
            tags = tags.mapIndexed { index, id -> StoreItemTagDto(id, weight = 1000 - index) },
            basicInfo = StoreItemBasicInfoDto(description(appId)),
        )
    }

    companion object {
        const val REFUSED = 15
        const val STORY_RICH = 1742L
        const val HORROR = 1667L
        const val RPG = 122L
        const val TURN_BASED_TACTICS = 14139L
        private val json = Json { ignoreUnknownKeys = true }
    }
}
