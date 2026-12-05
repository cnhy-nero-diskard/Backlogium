package com.example.backlogium.data.repo

import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamBundleDecoderTest {
    @Test fun fullPriceAndDiscountedAppsDiscoverTheirDistinctBundles() {
        val bodies = fixture("apps-US").obj("response").array("store_items")!!
        val outerWilds = bodies.filterIsInstance<JsonObject>().single { it.num("id") == 753640L }
        val options = outerWilds.array("purchase_options")!!
        val duplicateCandidate = outerWilds.with("purchase_options", JsonArray(options + options.last()))
        val divinity = bodies.filterIsInstance<JsonObject>().single { it.num("id") == 435150L }
        assertEquals(null, divinity.array("purchase_options")!!.filterIsInstance<JsonObject>().first().num("discount_pct"))
        assertEquals(50L, (options.first() as JsonObject).num("discount_pct"))

        val results = decodeBundleCandidates(envelope(bodies + duplicateCandidate), setOf(1091500, 435150, 373420, 753640, 1902490))
        assertEquals(setOf(32470L), results[1091500])
        assertEquals(setOf(14169L), results[435150])
        assertEquals(setOf(14169L), results[373420])
        assertEquals(emptySet<Long>(), results[1902490])
        val distinct = decodeBundleCandidates(envelope(listOf(duplicateCandidate)), setOf(753640))
        assertEquals(setOf(14052L, 22795L, 72377L, 42065L, 54236L, 90155L, 70688L), distinct[753640])
        assertNull(results[753640])
    }

    @Test fun regionalItemsConfirmTypesMembershipAndExplicitRestrictions() {
        val us = decodeRegionalBundles(fixture("bundles-US"), setOf(32470, 14052), "USD")
        val ultimate = us.available(32470).details
        assertEquals(WishlistBundleType.MUST_PURCHASE_TOGETHER, ultimate.type)
        assertEquals(listOf(WishlistBundleContent.Type.GAME, WishlistBundleContent.Type.DLC), ultimate.contents.map { it.type })
        assertEquals(1091500L, ultimate.contents.last().parentAppId)
        val soundtrack = us.available(14052).details
        assertEquals(WishlistBundleType.COMPLETE_THE_SET, soundtrack.type)
        assertEquals(WishlistBundleContent.Type.SOUNDTRACK, soundtrack.contents.last().type)
        assertTrue(753640L in soundtrack.contents.map { it.appId })

        val de = decodeRegionalBundles(fixture("bundles-DE"), setOf(49425, 87952), "EUR")
        assertEquals(SteamBundleResult.Unavailable, de[49425])
        assertEquals(setOf(534380L, 1537624L, 3008130L), de.available(87952).details.contents.map { it.appId }.toSet())
    }

    @Test fun malformedAndIncompleteResponsesStayUnresolvedOrKeepOnlyVerifiedDetails() {
        val item = fixture("bundles-US").obj("response").array("store_items")!!.first() as JsonObject
        assertEquals(emptyMap<Long, SteamBundleResult>(), decodeRegionalBundles(JsonObject(emptyMap()), setOf(32470), "USD"))
        assertNull(decodeRegionalBundles(envelope(listOf(item.with("item_type", JsonPrimitive(1)))), setOf(32470), "USD")[32470])
        assertNull(decodeRegionalBundles(envelope(listOf(item.without("included_items"))), setOf(32470), "USD")[32470])
        val duplicate = item.with("included_appids", JsonArray(listOf(JsonPrimitive(1091500))))
        assertNull(decodeRegionalBundles(envelope(listOf(item, duplicate)), setOf(32470), "USD")[32470])
        val onlyDetails = decodeRegionalBundles(envelope(listOf(item.without("purchase_options"))), setOf(32470), "USD")
            .available(32470).details
        assertEquals(WishlistBundleType.UNKNOWN, onlyDetails.type)
        assertNull(onlyDetails.price)
        assertEquals(2, onlyDetails.contents.size)

        val apps = fixture("apps-US").obj("response").array("store_items")!!
        val malformed = (apps.first() as JsonObject).with("purchase_options", JsonPrimitive("broken"))
        val candidates = decodeBundleCandidates(envelope(listOf(malformed, apps.last())), setOf(1091500, 1902490))
        assertEquals(mapOf(1902490L to emptySet<Long>()), candidates)
    }

    @Test fun verifiedCurrencyAndScaleMatchUsPhAndJapanQuotes() {
        val samples = listOf(
            Triple("US", "USD", WishlistBundlePrice("$33.10", 3310, 8, combined("$89.98", 63))),
            Triple("PH", "PHP", WishlistBundlePrice("₱1,434.37", 143437, 8, combined("₱3,898.00", 63))),
            Triple("JP", "JPY", WishlistBundlePrice("¥6,272", 6272, 30, standing("¥8,960", 30))),
        )
        for ((country, expectedCurrency, expectedPrice) in samples) {
            val currency = decodeStoreCurrency(fixture("currency-$country"))
            assertEquals(expectedCurrency, currency)
            val bundleId = if (country == "JP") 14169L else 32470L
            val decoded = decodeRegionalBundles(fixture("bundles-$country"), setOf(bundleId), currency)
            assertEquals(expectedPrice, decoded.available(bundleId).details.price)
        }
        assertNull(steamComparisonMinorUnits(627201, "JPY"))
        assertNull(steamComparisonMinorUnits(627200, "EUR"))
    }

    @Test fun unknownAmountsAndComplianceFlagsDoNotInventSavings() {
        val item = fixture("bundles-PH").obj("response").array("store_items")!!.first() as JsonObject
        val option = item.array("purchase_options")!!.single() as JsonObject
        fun decode(quote: JsonObject, currency: String? = "PHP"): WishlistBundlePrice? =
            decodeRegionalBundles(
                envelope(listOf(item.with("purchase_options", JsonArray(listOf(quote))))),
                setOf(32470), currency,
            ).available(32470).details.price

        assertNull(decode(option.without("formatted_final_price")))
        assertNull(decode(option.without("final_price_in_cents"))!!.minorUnits)
        assertNull(decode(option.with("final_price_in_cents", JsonPrimitive(0)))!!.minorUnits)
        assertNull(decode(option, currency = null)!!.minorUnits)
        val explicitZero = option.with("final_price_in_cents", JsonPrimitive("0"))
            .with("formatted_final_price", JsonPrimitive("₱0.00"))
        assertEquals(0L, decode(explicitZero)!!.minorUnits)
        assertNull(decode(explicitZero)!!.reference)
        for (flag in listOf("hide_discount_pct_for_compliance", "price_cannot_be_displayed_as_discount")) {
            val restricted = decode(option.with(flag, JsonPrimitive(true)))!!
            assertEquals("₱1,434.37", restricted.formatted)
            assertNull(restricted.standingDiscountPercent)
            assertNull(restricted.reference)
        }
    }

    @Test fun standingAndComponentOffersKeepSeparateDiscountBases() {
        val ph = decodeRegionalBundles(fixture("bundles-PH"), setOf(14169, 72377), "PHP")
        val divinity = ph.available(14169).details
        assertEquals(2, divinity.contents.count { it.type == WishlistBundleContent.Type.GAME })
        assertEquals(standing("₱2,239.90", 30), divinity.price?.reference)
        assertNull(divinity.componentPriceChangeAt)
        val starless = ph.available(72377).details
        assertEquals(15, starless.price?.standingDiscountPercent)
        assertEquals(combined("₱1,773.95", 52), starless.price?.reference)
        assertEquals(1796493600000L, starless.componentPriceChangeAt)
    }

    private fun fixture(name: String) = bundleFixture(name)

    private fun Map<Long, SteamBundleResult>.available(id: Long) = getValue(id) as SteamBundleResult.Available

    private fun combined(display: String, percent: Int) =
        WishlistBundlePrice.Reference(display, percent, WishlistBundlePrice.Reference.Basis.COMBINED)

    private fun standing(display: String, percent: Int) =
        WishlistBundlePrice.Reference(display, percent, WishlistBundlePrice.Reference.Basis.STANDING)

    private fun JsonObject.with(key: String, value: kotlinx.serialization.json.JsonElement) = JsonObject(this + (key to value))
    private fun JsonObject.without(key: String) = JsonObject(this - key)

    private fun envelope(items: List<kotlinx.serialization.json.JsonElement>) =
        JsonObject(mapOf("response" to JsonObject(mapOf("store_items" to JsonArray(items)))))
}

internal fun bundleFixture(name: String): JsonObject = Json.decodeFromString(
    checkNotNull(SteamBundleDecoderTest::class.java.getResource("/steam/wishlist-bundles/$name.json")).readText(),
)
