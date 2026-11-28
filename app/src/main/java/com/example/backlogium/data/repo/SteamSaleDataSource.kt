package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamSaleApi
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistSaleDeadline
import com.example.backlogium.domain.steamStoreCountry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import retrofit2.Response
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SteamSaleDataSource @Inject constructor(
    private val api: SteamSaleApi,
    private val time: TimeProvider,
) {
    /** Enrichment is optional and bounded independently of the normal batch price lookup. */
    suspend fun verifiedOffers(
        prices: Map<Long, StorePrice>,
        overrideCountry: String?,
    ): Map<Long, StorePrice.Amount> {
        val candidates = prices.entries.asSequence()
            .mapNotNull { (id, price) ->
                (price as? StorePrice.Amount)?.takeIf {
                    it.discountPercent > 0 && it.currency != null &&
                        it.finalMinorUnits != null && it.initialMinorUnits != null
                }?.let { id to it }
            }
            .take(MAX_PACKAGES)
            .toMap()
        if (candidates.isEmpty()) return emptyMap()

        val verified = mutableMapOf<Long, StorePrice.Amount>()
        withTimeoutOrNull(LOOKUP_TIMEOUT) {
            val country = steamStoreCountry(overrideCountry) ?: detectCountry() ?: return@withTimeoutOrNull
            val browse = storefrontRequest { api.offers(offerRequest(candidates.keys, country)).freshBody() }
            val items = browse.obj("response").array("store_items").orEmpty()
                .mapNotNull { it as? JsonObject }
                .filter { it.num("item_type") == 0L && it.num("id") == it.num("appid") }
                .groupBy { it.num("appid") }

            val offers = candidates.mapNotNull { (appId, price) ->
                val entry = items[appId]?.singleOrNull() ?: return@mapNotNull null
                val matches = entry.array("purchase_options").orEmpty().mapNotNull { element ->
                    (element as? JsonObject)?.toOffer(price)
                }.distinct()
                matches.singleOrNull()?.takeIf { it.endSeconds != null }?.let { Triple(appId, price, it) }
            }
            for (group in offers.chunked(3)) {
                coroutineScope {
                    group.map { (appId, price, offer) ->
                        async {
                            val result = storefrontRequest {
                                api.packagePrice(offer.packageId, country.lowercase(Locale.ROOT)).freshBody()
                            }
                            verifiedQuote(appId, price, offer, country, result)?.let { appId to it }
                        }
                    }.awaitAll().filterNotNull().forEach { (appId, price) -> verified[appId] = price }
                }
            }
        }
        return verified
    }

    private suspend fun detectCountry(): String? = storefrontRequest {
        val response = api.storefront()
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            return@storefrontRequest null
        }
        withContext(Dispatchers.IO) {
            response.body()?.use { body ->
                val html = body.byteStream().readNBytes(96 * 1024).toString(Charsets.UTF_8)
                storefrontCountry(html)
            }
        }
    }

    private fun Response<JsonObject>.freshBody(): JsonObject? {
        if (!isSuccessful) {
            errorBody()?.close()
            return null
        }
        val age = headers()["Age"]
        if (age != null && age.toLongOrNull() !in 0L..MAX_CACHE_SECONDS) return null
        val responseDate = headers()["Date"]
        if (responseDate != null) {
            val timestamp = runCatching {
                ZonedDateTime.parse(responseDate, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            }.getOrNull() ?: return null
            if (time.nowMillis() - timestamp !in -MAX_RESPONSE_AGE..MAX_RESPONSE_AGE) return null
        }
        return body()
    }

    private fun verifiedQuote(
        appId: Long,
        fallback: StorePrice.Amount,
        offer: PurchaseOffer,
        country: String,
        response: JsonObject?,
    ): StorePrice.Amount? {
        val entry = response.obj(offer.packageId.toString())
        if (entry?.get("success") != JsonPrimitive(true)) return null
        val data = entry.obj("data")
        val app = data.array("apps")?.singleOrNull() as? JsonObject
        val price = data.obj("price")
        if (app.num("id") != appId || price.str("currency") != fallback.currency ||
            price.num("final") != fallback.finalMinorUnits || price.num("initial") != fallback.initialMinorUnits ||
            price.num("discount_percent") != fallback.discountPercent.toLong()
        ) return null
        val now = time.nowMillis()
        val end = (offer.endSeconds ?: return null) * 1_000L
        if (now <= 0 || end <= now) return null
        return fallback.copy(
            formatted = offer.formatted,
            listFormatted = offer.listFormatted,
            saleDeadline = WishlistSaleDeadline(end, now, "Steam StoreBrowse", country, "sub/${offer.packageId}"),
        )
    }

    private fun JsonObject.toOffer(price: StorePrice.Amount): PurchaseOffer? {
        val packageId = num("packageid")?.takeIf { it > 0 } ?: return null
        if (get("bundleid") != null && get("bundleid") != JsonNull ||
            str("package_group") != "default" || num("included_game_count") != 1L ||
            get("is_free_to_keep") == JsonPrimitive(true) || get("recurrence_info") is JsonObject ||
            get("price_cannot_be_displayed_as_discount") == JsonPrimitive(true)
        ) return null
        if (str("final_price_in_cents")?.toLongOrNull() != price.finalMinorUnits ||
            str("original_price_in_cents")?.toLongOrNull() != price.initialMinorUnits ||
            num("discount_pct") != price.discountPercent.toLong()
        ) return null
        val end = array("active_discounts")?.map { (it as? JsonObject).num("discount_end_date") }
            ?.distinct()?.singleOrNull()?.takeIf { it in 1..Long.MAX_VALUE / 1000 }
        val formatted = str("formatted_final_price")?.takeIf(String::isNotBlank) ?: return null
        return PurchaseOffer(packageId, formatted, str("formatted_original_price")?.takeIf(String::isNotBlank), end)
    }

    private data class PurchaseOffer(
        val packageId: Long,
        val formatted: String,
        val listFormatted: String?,
        val endSeconds: Long?,
    )

    private companion object {
        const val MAX_PACKAGES = 24
        const val LOOKUP_TIMEOUT = 10_000L
        const val MAX_CACHE_SECONDS = 120L
        const val MAX_RESPONSE_AGE = 5 * 60_000L
    }
}

private val userInfo = Regex("""\bdata-userinfo="([^"]*)"""")

internal fun storefrontCountry(html: String): String? {
    val metadata = userInfo.findAll(html).singleOrNull()?.groupValues?.get(1) ?: return null
    val json = runCatching { Json.parseToJsonElement(metadata.replace("&quot;", "\"")) }.getOrNull() as? JsonObject
    if (json?.get("logged_in") != JsonPrimitive(false)) return null
    return steamStoreCountry(json.str("country_code"))
}

private fun offerRequest(appIds: Set<Long>, country: String): String = buildJsonObject {
    putJsonArray("ids") { appIds.forEach { add(buildJsonObject { put("appid", it) }) } }
    putJsonObject("context") {
        put("language", "english")
        put("country_code", country)
        put("steam_realm", 1)
    }
    putJsonObject("data_request") { put("include_all_purchase_options", true) }
}.toString()

private fun JsonObject?.obj(key: String) = this?.get(key) as? JsonObject
private fun JsonObject?.array(key: String) = this?.get(key) as? JsonArray
private fun JsonObject?.str(key: String): String? =
    (this?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject?.num(key: String): Long? =
    (this?.get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toLongOrNull()

private suspend fun <T> storefrontRequest(call: suspend () -> T?): T? = try {
    call()
} catch (_: IOException) {
    null
} catch (_: SerializationException) {
    null
}
