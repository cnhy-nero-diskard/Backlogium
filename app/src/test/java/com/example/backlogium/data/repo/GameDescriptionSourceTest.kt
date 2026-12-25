package com.example.backlogium.data.repo

import com.example.backlogium.data.diagnostics.RedactingTimingInterceptor
import com.example.backlogium.data.remote.SteamStoreApi
import com.example.backlogium.data.remote.SteamStorePageApi
import com.example.backlogium.data.remote.SteamTagApi
import com.example.backlogium.di.NetworkModule
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Runs against captured answers, described in `src/test/resources/.../store/README.md`. */
@RunWith(RobolectricTestRunner::class)
class GameDescriptionSourceTest {
    @get:Rule val server = MockWebServer()

    private val retrofit by lazy {
        Retrofit.Builder().baseUrl(server.url("/"))
            .client(NetworkModule.provideOkHttpClient(RedactingTimingInterceptor()))
            .addConverterFactory(NetworkModule.provideJson().asConverterFactory("application/json".toMediaType()))
            .build()
    }
    private val source by lazy {
        GameDescriptionSource(retrofit.create(SteamTagApi::class.java), retrofit.create(SteamStorePageApi::class.java))
    }

    @Test fun oneRequestDescribesManyGamesAndLeavesSomeOut() = runBlocking {
        reply(storeFixture("getitems-descriptions.json"))

        val descriptions = checkNotNull(source.forMany(listOf(220, 70, 205930)))

        assertEquals(setOf(220L), descriptions.keys)
        assertTrue(descriptions.getValue(220).startsWith("Reawakened from stasis in the occupied metropolis"))
        val input = checkNotNull(server.takeRequest().requestUrl?.queryParameter("input_json"))
        assertEquals(
            Json.parseToJsonElement(
                """{"ids":[{"appid":220},{"appid":70},{"appid":205930}],
                    "context":{"language":"english","country_code":"US"},
                    "data_request":{"include_basic_info":true}}""",
            ),
            Json.parseToJsonElement(input),
        )
    }

    @Test fun theGamesOwnPageHasWhatTheListLeavesOut() = runBlocking {
        reply(storeFixture("appdetails-70-basic.json"))

        val page = source.onStorePage(70) as StorePageDescription.Found

        assertTrue(page.text.startsWith("Named Game of the Year by over 50 publications, Valve's debut title"))
        assertEquals("/api/appdetails?appids=70&filters=basic&l=english&cc=US", server.takeRequest().path)
    }

    @Test fun htmlCodesOnAPageAreDecoded() = runBlocking {
        reply(page(5, "Run &amp; jump through &quot;Dr. Crane&#39;s&quot; caf&eacute;&trade;.<br>\\r\\nThen rest."))
        assertEquals(
            StorePageDescription.Found("Run & jump through \"Dr. Crane's\" café™.\nThen rest."),
            source.onStorePage(5),
        )
    }

    @Test fun aRefusedOrEmptyPageHasNoDescription() = runBlocking {
        for (body in listOf("""{"5":{"success":false}}""", page(5, ""), page(5, "  &nbsp; "), """{"5":{"success":true}}""")) {
            reply(body)
            assertEquals(body, StorePageDescription.None, source.onStorePage(5))
        }
    }

    @Test fun aFailedOrEmptyAnswerIsNotAMissingDescription() = runBlocking {
        // Steam answers "null" when it limits requests.
        for (body in listOf("null", "{}", "[]", "", "<html>")) {
            reply(body)
            assertEquals(body, StorePageDescription.Failed, source.onStorePage(5))
        }
        for (body in listOf("""{"response":{}}""", "null", "", "<html>")) {
            reply(body)
            assertNull(body, source.forMany(listOf(5)))
        }
        for (status in listOf(403, 429, 500)) {
            repeat(2) { server.enqueue(MockResponse().setResponseCode(status)) }
            assertEquals(StorePageDescription.Failed, source.onStorePage(5))
            assertNull(source.forMany(listOf(5)))
        }
        server.shutdown()
        assertEquals(StorePageDescription.Failed, source.onStorePage(5))
        assertNull(source.forMany(listOf(5)))
    }

    @Test fun genreRequestsStayAsTheyWere() = runBlocking {
        reply(storeFixture("appdetails-400.json"))
        val genres = SteamStoreGenreDataSource(retrofit.create(SteamStoreApi::class.java)).genresFor(400)
        assertTrue((genres as StoreGenreResult.Details).genres.isNotEmpty())
        assertEquals("/api/appdetails?appids=400&l=english", server.takeRequest().path)
    }

    private fun reply(body: String) = server.enqueue(MockResponse().setBody(body))

    private fun page(appId: Long, description: String) =
        """{"$appId":{"success":true,"data":{"type":"game","name":"Game","short_description":"$description"}}}"""
}
