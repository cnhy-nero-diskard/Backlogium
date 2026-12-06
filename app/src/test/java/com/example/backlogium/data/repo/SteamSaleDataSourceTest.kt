package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamSaleApi
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ForwardingSource
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Retrofit
import retrofit2.Response
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SteamSaleDataSourceTest {
    @Test fun autoConfirmsTheRegionalPriceAndAcceptsExtraContentInTheExactPackage() = runBlocking {
        val api = FixtureSaleApi()
        val verified = source(api).verifiedOffers(mapOf(42L to price), null) { ids, country ->
            assertEquals(listOf(42L), ids)
            assertEquals("ph", country)
            mapOf(42L to price)
        }
        val result = verified.prices.getValue(42L)

        assertEquals(mapOf(42L to "PH"), verified.corroboratedStorefronts)
        assertEquals("PH", result.saleDeadline?.storefront)
        assertEquals("sub/71", result.saleDeadline?.offerId)
        assertEquals((SALE_NOW_SECONDS + 3_600) * 1_000, result.saleDeadline?.endsAt)
        assertEquals("₱20.00", result.formatted)
        assertEquals(1, api.countryRequests)
        assertEquals(listOf(listOf(71L)), api.packageRequests)
    }

    @Test fun explicitCountrySkipsDiscoveryAndRegionalRecheck() = runBlocking {
        val api = FixtureSaleApi()
        val result = source(api).verifiedOffers(mapOf(42L to price), "PH") { _, _ ->
            error("The app price was already requested in the configured storefront")
        }

        assertEquals(setOf(42L), result.prices.keys)
        assertEquals(0, api.countryRequests)
        assertEquals(listOf(listOf(71L)), api.packageRequests)
    }

    @Test fun automaticStorefrontDisagreementLeavesTheDeadlineUnknown() = runBlocking {
        val api = FixtureSaleApi()
        val result = source(api).verifiedOffers(mapOf(42L to price), null) { _, _ ->
            mapOf(42L to price.copy(currency = "USD"))
        }

        assertEquals("PH", result.detectedStorefront)
        assertEquals(emptySet<Long>(), result.prices.keys)
        assertEquals(emptyMap<Long, String>(), result.corroboratedStorefronts)
        assertEquals(emptyList<List<Long>>(), api.packageRequests)
    }

    @Test fun wrongPackageMembershipStaleExpiryAndAmbiguityKeepTheOrdinaryPrice() = runBlocking {
        val input = mapOf(42L to price, 43L to price)
        val partial = FixtureSaleApi(membersOf = { listOf(42L, 9000L) })
        assertEquals(setOf(42L), verified(partial, input).keys)
        assertEquals(emptySet<Long>(), verified(FixtureSaleApi(age = "121"), input).keys)
        assertEquals(
            emptySet<Long>(),
            verified(FixtureSaleApi(end = SALE_NOW_SECONDS), input).keys,
        )
        assertEquals(
            emptySet<Long>(),
            verified(FixtureSaleApi(packageEnd = SALE_NOW_SECONDS + 7_200), input).keys,
        )
        assertEquals(
            emptySet<Long>(),
            verified(FixtureSaleApi(ambiguous = true), input).keys,
        )
    }

    @Test fun aLargeDiscountedWishlistUsesBatchesAndKeepsVerifiedEarlierResults() = runBlocking {
        val input = (1L..55L).associateWith { price }
        val api = FixtureSaleApi()
        assertEquals(input.keys, verified(api, input).keys)
        assertEquals(listOf(50, 5), api.appRequests.map { it.size })
        assertEquals(listOf(50, 5), api.packageRequests.map { it.size })

        val partial = FixtureSaleApi(failAppBatch = 2)
        assertEquals((1L..50L).toSet(), verified(partial, input).keys)
        assertEquals(listOf(50), partial.packageRequests.map { it.size })
    }

    @Test fun countryDetectionRequiresUnambiguousAnonymousSteamMetadata() {
        assertEquals("PH", storefrontCountry(SALE_STOREFRONT))
        assertNull(storefrontCountry("PH"))
        assertNull(storefrontCountry(SALE_STOREFRONT + SALE_STOREFRONT))
        assertNull(storefrontCountry(SALE_STOREFRONT.replace("false", "true")))
        assertNull(storefrontCountry(SALE_STOREFRONT.replace("PH", "ZZ")))
    }

    @Test fun aStalledStreamIsCancelledWithinTheEnrichmentBudgetAndKeepsAppdetailsPrice() = runBlocking {
        val server = MockWebServer()
        val bodyClosed = CountDownLatch(1)
        server.enqueue(
            MockResponse()
                .setBodyDelay(12, TimeUnit.SECONDS)
                .setChunkedBody(SALE_STOREFRONT, 32),
        )
        server.start()
        try {
            val client = OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).addInterceptor { chain ->
                val request = chain.request().newBuilder().url(server.url("/")).build()
                val response = chain.proceed(request)
                val body = checkNotNull(response.body)
                val source = object : ForwardingSource(body.source()) {
                    override fun close() {
                        try {
                            super.close()
                        } finally {
                            bodyClosed.countDown()
                        }
                    }
                }.buffer()
                response.newBuilder().body(object : ResponseBody() {
                    override fun contentType() = body.contentType()
                    override fun contentLength() = body.contentLength()
                    override fun source() = source
                }).build()
            }.build()
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .build()
                .create(SteamSaleApi::class.java)
            val time = object : TimeProvider {
                override fun nowMillis() = SALE_NOW_SECONDS * 1_000
                override fun zone(): ZoneId = ZoneId.of("UTC")
                override fun today(): LocalDate = LocalDate.of(2026, 11, 28)
            }
            val saleSource = SteamSaleDataSource(api, time)
            val priceApi = FakePriceApi { _, _ ->
                Response.success(
                    Json.decodeFromString<JsonObject>(
                        """{"42":{"success":true,"data":{"price_overview":{"currency":"PHP","initial":4000,"final":2000,"discount_percent":50,"initial_formatted":"P40.00","final_formatted":"P20.00"}}}}""",
                    ),
                )
            }
            val startedAt = System.nanoTime()

            val result = SteamStorePriceDataSource(priceApi, saleSource).pricesFor(listOf(42), null)

            val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
            assertTrue("optional sale lookup took ${elapsedMillis}ms", elapsedMillis < 11_500)
            assertEquals("P20.00", (result.prices.getValue(42L) as StorePrice.Amount).formatted)
            assertNull((result.prices.getValue(42L) as StorePrice.Amount).saleDeadline)
            assertTrue("stream body was not closed after cancellation", bodyClosed.await(1, TimeUnit.SECONDS))
        } finally {
            server.shutdown()
        }
    }

    private suspend fun verified(api: FixtureSaleApi, prices: Map<Long, StorePrice>) =
        source(api).verifiedOffers(prices, "PH") { _, _ -> error("Unexpected regional lookup") }.prices

    private fun source(api: FixtureSaleApi) = SteamSaleDataSource(api, object : TimeProvider {
        override fun nowMillis() = SALE_NOW_SECONDS * 1_000
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.of(2026, 11, 28)
    })

    private val price = StorePrice.Amount("PHP", 2000, 4000, 50, "P20.00", "P40.00")
}

internal const val SALE_NOW_SECONDS = 1_796_000_000L
private const val SALE_STOREFRONT =
    """<div data-userinfo="{&quot;logged_in&quot;:false,&quot;country_code&quot;:&quot;PH&quot;}"></div>"""

internal class FixtureSaleApi(
    private val age: String = "0",
    private val membersOf: (Long) -> List<Long> = { listOf(it - 29, 9000L) },
    var end: Long = SALE_NOW_SECONDS + 3_600,
    var packageEnd: Long = end,
    private val ambiguous: Boolean = false,
    private val failAppBatch: Int? = null,
    var country: String = "PH",
) : SteamSaleApi {
    var regularPrice = false
    var countryRequests = 0
        private set
    val appRequests = mutableListOf<List<Long>>()
    val packageRequests = mutableListOf<List<Long>>()

    override fun storefront(): Call<ResponseBody> {
        countryRequests++
        return FixtureResponseCall(Response.success(SALE_STOREFRONT.replace("PH", country).toResponseBody()))
    }

    override suspend fun offers(input: String): Response<JsonObject> {
        val request = Json.decodeFromString<JsonObject>(input)
        check((request["context"] as JsonObject)["country_code"] == JsonPrimitive(country))
        val ids = (request["ids"] as JsonArray).map { it as JsonObject }
        val packages = ids.first().containsKey("packageid")
        val key = if (packages) "packageid" else "appid"
        val numbers = ids.map { (it.getValue(key) as JsonPrimitive).content.toLong() }
        val items = if (packages) {
            check((request["data_request"] as JsonObject)["include_included_items"] == JsonPrimitive(true))
            packageRequests += numbers
            numbers.joinToString(",") { id ->
                val members = membersOf(id).joinToString(",") { appId ->
                    """{"item_type":0,"id":$appId,"appid":$appId}"""
                }
                """{"item_type":1,"id":$id,"purchase_options":[${offer(id, packageEnd)}],
                   "included_items":{"included_apps":[$members]}}"""
            }
        } else {
            appRequests += numbers
            if (appRequests.size == failAppBatch) return Response.error(503, "".toResponseBody())
            numbers.joinToString(",") { appId ->
                val packageId = appId + 29
                val quote = offer(packageId, end)
                val bundle = quote.replace("\"packageid\"", "\"bundleid\"")
                val alternative = if (ambiguous) ",${offer(packageId + 100, end)}" else ""
                """{"item_type":0,"id":$appId,"appid":$appId,
                   "purchase_options":[$bundle,$quote$alternative]}"""
            }
        }
        return Response.success(
            Json.decodeFromString<JsonObject>("""{"response":{"store_items":[$items]}}"""),
            Headers.headersOf("Age", age),
        )
    }

    private fun offer(packageId: Long, end: Long) = if (regularPrice) """
        {"packageid":$packageId,"package_group":"default","discount_pct":0,
         "formatted_final_price":"₱40.00","final_price_in_cents":"4000","original_price_in_cents":"4000",
         "active_discounts":[]}
    """.trimIndent() else """
        {"packageid":$packageId,"package_group":"default","included_game_count":2,
         "formatted_final_price":"₱20.00","formatted_original_price":"₱40.00",
         "final_price_in_cents":"2000","original_price_in_cents":"4000","discount_pct":50,
         "active_discounts":[{"discount_end_date":$end}]}
    """.trimIndent()
}

private class FixtureResponseCall<T>(private val response: Response<T>) : Call<T> {
    private var canceled = false

    override fun enqueue(callback: Callback<T>) = callback.onResponse(this, response)
    override fun execute(): Response<T> = response
    override fun cancel() { canceled = true }
    override fun isExecuted() = true
    override fun isCanceled() = canceled
    override fun clone() = FixtureResponseCall(response)
    override fun request() = Request.Builder().url("https://store.steampowered.com/").build()
    override fun timeout() = Timeout.NONE
}
