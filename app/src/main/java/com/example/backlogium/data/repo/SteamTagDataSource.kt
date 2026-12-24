package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamTagApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** One tag as Steam's players gave it. [name] is blank when Steam's list of names lacks it. */
@Serializable
data class SteamTag(val id: Long, val name: String, val weight: Int)

/** What Steam said about one game in an answered request. */
sealed interface SteamTagAnswer {
    /** The game's tags, strongest first. An empty list means that it has none. */
    data class Tags(val tags: List<SteamTag>) : SteamTagAnswer

    /** Steam would not describe the game, for example because it is no longer on sale. */
    data object Refused : SteamTagAnswer
}

/**
 * Reads the tags that Steam's players give games. Both calls return null when the request failed,
 * so a failure is never mistaken for a game without tags.
 */
@Singleton
class SteamTagDataSource @Inject constructor(
    private val api: SteamTagApi,
) {
    /** Tag names by id. An empty list is a failure too, because Steam has hundreds of tags. */
    suspend fun tagNames(): Map<Long, String>? = answerOrNull {
        api.getTagList().response.tags.associate { it.tagId to it.name.trim() }
    }?.takeIf { it.isNotEmpty() }

    /** One request for up to [MAX_STORE_ITEMS_PER_REQUEST] games. */
    suspend fun tagsFor(appIds: List<Long>, names: Map<Long, String>): Map<Long, SteamTagAnswer>? {
        if (appIds.isEmpty()) return emptyMap()
        val input = storeItemsInput(appIds, mapOf("include_tag_count" to JsonPrimitive(TAGS_PER_GAME)))
        val items = answerOrNull { api.getStoreItems(input).response.storeItems }
            ?.takeIf { it.isNotEmpty() } ?: return null
        val answered = items.filter { it.success == STORE_ITEM_ANSWERED }.associateBy { it.id }
        return appIds.associateWith { appId ->
            answered[appId]?.let { item ->
                SteamTagAnswer.Tags(
                    item.tags.map { SteamTag(it.tagId, names[it.tagId].orEmpty(), it.weight) },
                )
            } ?: SteamTagAnswer.Refused
        }
    }

    private companion object {
        /** The most tags Steam returns for a game. */
        const val TAGS_PER_GAME = 20
    }
}

/** Steam's "the store answered for this app". */
internal const val STORE_ITEM_ANSWERED = 1

internal const val MAX_STORE_ITEMS_PER_REQUEST = 100

/**
 * `GetItems` takes its arguments as one JSON query parameter. It answers with an empty response
 * unless a country is given. Tags and descriptions always ask for the US page: no country that was
 * tried changed a game's tags or answered for more games.
 */
internal fun storeItemsInput(appIds: List<Long>, dataRequest: Map<String, JsonElement>): String {
    require(appIds.size <= MAX_STORE_ITEMS_PER_REQUEST) { "Too many apps for one request" }
    val input = JsonObject(
        mapOf(
            "ids" to JsonArray(appIds.map { JsonObject(mapOf("appid" to JsonPrimitive(it))) }),
            "context" to JsonObject(
                mapOf("language" to JsonPrimitive("english"), "country_code" to JsonPrimitive("US")),
            ),
            "data_request" to JsonObject(dataRequest),
        ),
    )
    return Json.encodeToString(JsonObject.serializer(), input)
}

/** The answer, or null when there was no connection, an error status or an unreadable response. */
internal suspend fun <T> answerOrNull(request: suspend () -> T): T? = try {
    request()
} catch (_: IOException) {
    null
} catch (_: HttpException) {
    null
} catch (_: SerializationException) {
    null
}
