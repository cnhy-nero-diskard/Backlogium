package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamSaleApi
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response
import java.time.LocalDate
import java.time.ZoneId

class SteamSaleDataSourceTest {
    @Test fun autoUsesSteamCountryAndOnlyQuotesTheVerifiedBasePackage() = runBlocking {
        val api = FixtureSaleApi()
        val result = source(api).verifiedOffers(mapOf(42L to price), null).getValue(42L)

        assertEquals("PH", result.saleDeadline?.storefront)
        assertEquals("sub/71", result.saleDeadline?.offerId)
        assertEquals((SALE_NOW_SECONDS + 3_600) * 1_000, result.saleDeadline?.endsAt)
        assertEquals("₱20.00", result.formatted)
        assertEquals(1, api.countryRequests)
        assertEquals(listOf(71L to "ph"), api.packageRequests)
    }

    @Test fun explicitCountrySkipsDiscoveryAndDisagreementKeepsOnlyTheFallback() = runBlocking {
        val api = FixtureSaleApi(packageCurrency = "USD")
        val result = source(api).verifiedOffers(mapOf(42L to price), "PH")

        assertEquals(emptyMap<Long, StorePrice.Amount>(), result)
        assertEquals(0, api.countryRequests)
        assertEquals(listOf(71L to "ph"), api.packageRequests)
    }

    @Test fun ambiguousExpiredAndStaleOffersAreOmittedWithoutDroppingVerifiedOnes() = runBlocking {
        val api = FixtureSaleApi(secondItem = """
            ,{"item_type":0,"id":43,"appid":43,"purchase_options":[$SALE_OFFER]}
        """.trimIndent())
        val input = mapOf(42L to price, 43L to price)
        // Package 71 belongs only to app 42 even though both item quotes match its amount.
        assertEquals(setOf(42L), source(api).verifiedOffers(input, "PH").keys)
        assertEquals(emptySet<Long>(), source(FixtureSaleApi(age = "121")).verifiedOffers(input, "PH").keys)
        assertEquals(
            emptySet<Long>(),
            source(FixtureSaleApi(offer = SALE_OFFER.replace((SALE_NOW_SECONDS + 3_600).toString(), SALE_NOW_SECONDS.toString())))
                .verifiedOffers(input, "PH").keys,
        )
        assertEquals(
            emptySet<Long>(),
            source(FixtureSaleApi(offer = "$SALE_OFFER,${SALE_OFFER.replace("\"packageid\":71", "\"packageid\":72")}"))
                .verifiedOffers(input, "PH").keys,
        )
    }

    @Test fun countryDetectionRequiresUnambiguousAnonymousSteamMetadata() {
        assertEquals("PH", storefrontCountry(SALE_STOREFRONT))
        assertNull(storefrontCountry("PH"))
        assertNull(storefrontCountry(SALE_STOREFRONT + SALE_STOREFRONT))
        assertNull(storefrontCountry(SALE_STOREFRONT.replace("false", "true")))
        assertNull(storefrontCountry(SALE_STOREFRONT.replace("PH", "ZZ")))
    }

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
private val SALE_OFFER = """
    {"packageid":71,"package_group":"default","included_game_count":1,
     "formatted_final_price":"₱20.00","formatted_original_price":"₱40.00",
     "final_price_in_cents":"2000","original_price_in_cents":"4000","discount_pct":50,
     "active_discounts":[{"discount_end_date":${SALE_NOW_SECONDS + 3_600}}]}
""".trimIndent()

internal class FixtureSaleApi(
    private val packageCurrency: String = "PHP",
    private val offer: String = SALE_OFFER,
    private val age: String = "0",
    private val secondItem: String = "",
) : SteamSaleApi {
    var countryRequests = 0
        private set
    val packageRequests = mutableListOf<Pair<Long, String>>()

    override suspend fun storefront(): Response<okhttp3.ResponseBody> {
        countryRequests++
        return Response.success(SALE_STOREFRONT.toResponseBody())
    }

    override suspend fun offers(input: String): Response<JsonObject> {
        check("\"country_code\":\"PH\"" in input)
        val bundle = SALE_OFFER.replace("\"packageid\":71", "\"bundleid\":71")
        return Response.success(
            Json.decodeFromString<JsonObject>("""{"response":{"store_items":[
                {"item_type":0,"id":42,"appid":42,"purchase_options":[$bundle,$offer]}$secondItem
            ]}}"""),
            Headers.headersOf("Age", age),
        )
    }

    override suspend fun packagePrice(packageId: Long, country: String): Response<JsonObject> {
        packageRequests += packageId to country
        return Response.success(Json.decodeFromString("""{"$packageId":{"success":true,"data":{
            "apps":[{"id":42}],
            "price":{"currency":"$packageCurrency","final":2000,"initial":4000,"discount_percent":50}
        }}}"""))
    }
}
