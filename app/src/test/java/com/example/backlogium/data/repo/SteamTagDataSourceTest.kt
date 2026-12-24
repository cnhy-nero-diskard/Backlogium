package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamTagApi
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.TagListResponse
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Runs against captured answers, described in `src/test/resources/.../store/README.md`. */
class SteamTagDataSourceTest {

    @Test fun tagsKeepSteamsOrder_andNamesAreTrimmed() = runBlocking {
        val source = SteamTagDataSource(FakeSteamTagApi())
        val names = checkNotNull(source.tagNames())
        val halfLife = checkNotNull(source.tagsFor(CAPTURED_APPS, names)).getValue(220) as SteamTagAnswer.Tags

        assertEquals(20, halfLife.tags.size)
        assertEquals(
            listOf("FPS", "Action", "Sci-fi", "Classic", "Singleplayer", "Story Rich", "Shooter", "First-Person"),
            halfLife.tags.take(8).map { it.name },
        )
        assertEquals(SteamTag(id = 1663, name = "FPS", weight = 1212), halfLife.tags.first())
        // Steam sends this name with a space at the end.
        assertEquals("Dystopian", halfLife.tags[9].name)
    }

    @Test fun aRefusedGameDiffersFromAGameWithoutTags() = runBlocking {
        val source = SteamTagDataSource(FakeSteamTagApi())
        val answers = checkNotNull(source.tagsFor(CAPTURED_APPS, checkNotNull(source.tagNames())))

        assertEquals(CAPTURED_APPS.toSet(), answers.keys)
        assertEquals(SteamTagAnswer.Tags(emptyList()), answers[1178980L])
        assertEquals(SteamTagAnswer.Refused, answers[205930L])
    }

    @Test fun aGameMissingFromAnAnsweredRequestIsRefused() = runBlocking {
        val answers = SteamTagDataSource(FakeSteamTagApi()).tagsFor(listOf(220, 42), emptyMap())

        assertEquals(SteamTagAnswer.Refused, checkNotNull(answers)[42L])
        // An unknown name does not remove the tag, because the ranks of the others depend on it.
        assertEquals("", (answers[220L] as SteamTagAnswer.Tags).tags.first().name)
    }

    @Test fun emptyUnreadableAndFailedAnswersAreFailures() = runBlocking {
        val empty = SteamTagDataSource(FakeSteamTagApi(items = EMPTY, tagList = EMPTY))
        assertNull(empty.tagsFor(listOf(220), emptyMap()))
        assertNull(empty.tagNames())

        val unreadable = SteamTagDataSource(FakeSteamTagApi(items = "<html>", tagList = "<html>"))
        assertNull(unreadable.tagsFor(listOf(220), emptyMap()))
        assertNull(unreadable.tagNames())

        val offline = SteamTagDataSource(FakeSteamTagApi(failure = IOException("offline")))
        assertNull(offline.tagsFor(listOf(220), emptyMap()))
        assertNull(offline.tagNames())
    }

    @Test fun theRequestAsksForTwentyTagsOnAUsPage() = runBlocking {
        val api = FakeSteamTagApi()
        SteamTagDataSource(api).tagsFor(listOf(220, 440), emptyMap())

        val input = Json.parseToJsonElement(api.requested.single()).jsonObject
        assertEquals(
            listOf(220L, 440L),
            input.getValue("ids").jsonArray.map { it.jsonObject.getValue("appid").jsonPrimitive.long },
        )
        val context = input.getValue("context").jsonObject
        assertEquals("english", context.getValue("language").jsonPrimitive.content)
        assertEquals("US", context.getValue("country_code").jsonPrimitive.content)
        val data = input.getValue("data_request").jsonObject
        assertEquals(20, data.getValue("include_tag_count").jsonPrimitive.int)
        assertEquals(setOf("include_tag_count"), data.keys)
    }

    @Test fun oneRequestTakesAtMostAHundredGames() = runBlocking {
        val api = FakeSteamTagApi()
        SteamTagDataSource(api).tagsFor((1L..100L).toList(), emptyMap())
        assertEquals(1, api.requested.size)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { SteamTagDataSource(api).tagsFor((1L..101L).toList(), emptyMap()) }
        }
        assertTrue(checkNotNull(SteamTagDataSource(api).tagsFor(emptyList(), emptyMap())).isEmpty())
        assertEquals(1, api.requested.size)
    }

    private companion object {
        val CAPTURED_APPS = listOf(646570L, 220L, 268500L, 1178980L, 205930L)
        const val EMPTY = """{"response":{}}"""
    }
}

/** Answers with the captured responses unless a test gives its own. */
internal class FakeSteamTagApi(
    private val items: String = storeFixture("getitems-tags.json"),
    private val tagList: String = storeFixture("gettaglist-english.json"),
    private val failure: Throwable? = null,
) : SteamTagApi {
    val requested = mutableListOf<String>()

    override suspend fun getTagList(language: String): TagListResponse {
        failure?.let { throw it }
        return json.decodeFromString(tagList)
    }

    override suspend fun getStoreItems(inputJson: String): StoreItemsResponse {
        requested += inputJson
        failure?.let { throw it }
        return json.decodeFromString(items)
    }

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}

/** A captured Steam response, described in the README beside the files. */
internal fun storeFixture(name: String): String = checkNotNull(
    FakeSteamTagApi::class.java.getResourceAsStream("/com/example/backlogium/data/remote/store/$name"),
) { "missing captured fixture $name" }.use { it.readBytes().decodeToString() }
