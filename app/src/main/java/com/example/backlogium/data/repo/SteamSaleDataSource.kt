package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.SteamSaleApi
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistSaleDeadline
import com.example.backlogium.domain.steamStoreCountry
import kotlinx.coroutines.suspendCancellableCoroutine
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
import okhttp3.Headers
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

internal data class VerifiedSalePrices(
    /** Detected/enrichment country, not a claim about every anonymous appdetails result. */
    val detectedStorefront: String?,
    val prices: Map<Long, StorePrice.Amount>,
    /** Anonymous appdetails results whose amounts matched a request for [detectedStorefront]. */
    val corroboratedStorefronts: Map<Long, String> = emptyMap(),
)

@Singleton
class SteamSaleDataSource @Inject constructor(
    private val api: SteamSaleApi,
    private val time: TimeProvider,
) {
    /** Enrichment is optional and bounded by batch size and time. */
    internal suspend fun verifiedOffers(
        prices: Map<Long, StorePrice>,
        overrideCountry: String?,
        regionalPrices: suspend (List<Long>, String) -> Map<Long, StorePrice>,
    ): VerifiedSalePrices {
        val candidates = prices.mapNotNull { (appId, price) ->
            (price as? StorePrice.Amount)?.takeIf {
                it.discountPercent > 0 && it.currency != null &&
                    it.finalMinorUnits != null && it.initialMinorUnits != null
            }?.let { appId to it }
        }
        val ordinary = prices.mapNotNull { (appId, price) ->
            (price as? StorePrice.Amount)?.takeIf {
                it.discountPercent == 0 && it.currency != null &&
                    it.finalMinorUnits != null && it.initialMinorUnits == it.finalMinorUnits &&
                    (it.finalMinorUnits > 0 || it.explicitZero)
            }?.let { appId to it }
        }
        val override = steamStoreCountry(overrideCountry)
        if (candidates.isEmpty() && ordinary.isEmpty()) return VerifiedSalePrices(override, emptyMap())

        var storefront = override
        val verified = mutableMapOf<Long, StorePrice.Amount>()
        val corroboratedStorefronts = mutableMapOf<Long, String>()
        withTimeoutOrNull(LOOKUP_TIMEOUT) {
            val country = override ?: detectCountry() ?: return@withTimeoutOrNull
            storefront = country
            for (batch in candidates.chunked(BATCH_SIZE)) {
                // Check discounted Auto quotes even when StoreBrowse has already removed their
                // matching sale option; this is also the evidence needed to suppress stale replays.
                val confirmedPrices = if (override == null) {
                    regionalPrices(batch.map { it.first }, country.lowercase(Locale.ROOT))
                } else {
                    prices
                }
                val regionalMatches = batch.filter { (appId, price) ->
                    price.agreesWith(confirmedPrices[appId])
                }
                if (override == null) {
                    regionalMatches.forEach { (appId, _) -> corroboratedStorefronts[appId] = country }
                }
                if (regionalMatches.isEmpty()) continue

                val apps = storeItems(regionalMatches.map { it.first }, country, StoreBrowseItemType.APP)
                val matches = regionalMatches.mapNotNull { (appId, price) ->
                    val item = apps[appId]?.takeIf { it.num("appid") == appId } ?: return@mapNotNull null
                    val offer = item.matchingOffers(price).singleOrNull()
                        ?.takeIf { it.endSeconds != null } ?: return@mapNotNull null
                    Triple(appId, price, offer)
                }
                if (matches.isEmpty()) continue

                val packages = storeItems(matches.map { it.third.packageId }.distinct(), country, StoreBrowseItemType.PACKAGE)
                for ((appId, price, offer) in matches) {
                    val item = packages[offer.packageId] ?: continue
                    val quote = verifiedQuote(appId, price, offer, country, item) ?: continue
                    verified[appId] = quote
                }
            }
            if (override == null) {
                // Ordinary Auto quotes need their own matching regional observation before they
                // can carry a country into package comparison. Discounted replay checks run first.
                for (batch in ordinary.chunked(BATCH_SIZE)) {
                    val confirmedPrices = regionalPrices(batch.map { it.first }, country.lowercase(Locale.ROOT))
                    batch.filter { (appId, price) -> price.agreesWith(confirmedPrices[appId]) }
                        .forEach { (appId, _) -> corroboratedStorefronts[appId] = country }
                }
            }
        }
        return VerifiedSalePrices(storefront, verified, corroboratedStorefronts)
    }

    private suspend fun storeItems(ids: List<Long>, country: String, kind: StoreBrowseItemType): Map<Long, JsonObject> {
        val request = offerRequest(ids, country, kind)
        val response = storefrontRequest { api.offers(request).freshBody() }
        return response.exactItems(ids.toSet(), kind.itemType)
    }

    private fun StorePrice.Amount.agreesWith(other: StorePrice?): Boolean =
        other is StorePrice.Amount && currency == other.currency &&
            finalMinorUnits == other.finalMinorUnits && initialMinorUnits == other.initialMinorUnits &&
            discountPercent == other.discountPercent

    internal suspend fun detectCountry(): String? = suspendCancellableCoroutine { continuation ->
        val call = api.storefront()
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>,
            ) {
                val country = try {
                    if (!response.isSuccessful) {
                        response.errorBody()?.close()
                        null
                    } else {
                        response.body()?.use { body ->
                            val html = body.byteStream().readNBytes(96 * 1024).toString(Charsets.UTF_8)
                            storefrontCountry(html)
                        }
                    }
                } catch (_: IOException) {
                    null
                }
                continuation.resume(country)
            }

            override fun onFailure(call: Call<ResponseBody>, error: Throwable) {
                continuation.resume(null)
            }
        })
    }

    private fun Response<JsonObject>.freshBody(): JsonObject? {
        if (!isSuccessful) {
            errorBody()?.close()
            return null
        }
        return body().takeIf { headers().areFreshStoreBrowseHeaders(time.nowMillis()) }
    }

    private fun verifiedQuote(
        appId: Long,
        price: StorePrice.Amount,
        offer: PurchaseOffer,
        country: String,
        item: JsonObject,
    ): StorePrice.Amount? {
        val containsApp = item.obj("included_items").array("included_apps").orEmpty().any { element ->
            val app = element as? JsonObject
            app.num("item_type") == 0L && app.num("id") == appId && app.num("appid") == appId
        }
        if (!containsApp) return null

        val packageQuote = item.matchingOffers(price).singleOrNull { it.packageId == offer.packageId }
            ?.takeIf { it.endSeconds == offer.endSeconds } ?: return null
        val now = time.nowMillis()
        val end = (packageQuote.endSeconds ?: return null) * 1_000L
        if (now <= 0 || end <= now) return null
        return price.copy(
            formatted = packageQuote.formatted,
            listFormatted = packageQuote.listFormatted,
            saleDeadline = WishlistSaleDeadline(end, now, "Steam StoreBrowse", country, "sub/${offer.packageId}"),
            verifiedPackageAppIds = item.verifiedContents()?.map { it.appId },
        )
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val LOOKUP_TIMEOUT = 10_000L
    }
}

internal data class PurchaseOffer(
    val packageId: Long,
    val formatted: String,
    val listFormatted: String?,
    val endSeconds: Long?,
)

internal fun JsonObject.matchingOffers(price: StorePrice.Amount): List<PurchaseOffer> =
    array("purchase_options").orEmpty().mapNotNull { (it as? JsonObject)?.toOffer(price) }.distinct()

private fun JsonObject.toOffer(price: StorePrice.Amount): PurchaseOffer? {
    val packageId = num("packageid")?.takeIf { it > 0 } ?: return null
    if (get("bundleid") != null && get("bundleid") != JsonNull ||
        str("package_group") != "default" ||
        get("is_free_to_keep") == JsonPrimitive(true) || get("recurrence_info") is JsonObject ||
        get("price_cannot_be_displayed_as_discount") == JsonPrimitive(true)
    ) return null
    val final = str("final_price_in_cents")?.toLongOrNull()?.takeIf { it >= 0 } ?: return null
    val original = if (get("original_price_in_cents") == null && price.discountPercent == 0) final
    else str("original_price_in_cents")?.toLongOrNull()
    val discount = if (get("discount_pct") == null && price.discountPercent == 0) 0L else num("discount_pct")
    if (final != price.finalMinorUnits || original != price.initialMinorUnits ||
        discount != price.discountPercent.toLong()
    ) return null
    val end = array("active_discounts")?.map { (it as? JsonObject).num("discount_end_date") }
        ?.distinct()?.singleOrNull()?.takeIf { it in 1..Long.MAX_VALUE / 1000 }
    val formatted = str("formatted_final_price")?.takeIf(String::isNotBlank) ?: return null
    return PurchaseOffer(packageId, formatted, str("formatted_original_price")?.takeIf(String::isNotBlank), end)
}

internal fun Headers.areFreshStoreBrowseHeaders(now: Long): Boolean {
    val age = get("Age")
    if (age != null && age.toLongOrNull() !in 0L..120L) return false
    val date = get("Date") ?: return true
    val timestamp = parseStoreHttpDate(date) ?: return false
    return now - timestamp in -300_000L..300_000L
}

internal fun parseStoreHttpDate(value: String): Long? = runCatching {
    ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
}.getOrNull()

private val userInfo = Regex("""\bdata-userinfo="([^"]*)"""")

internal fun storefrontCountry(html: String): String? {
    val metadata = userInfo.findAll(html).singleOrNull()?.groupValues?.get(1) ?: return null
    val json = runCatching { Json.parseToJsonElement(metadata.replace("&quot;", "\"")) }.getOrNull() as? JsonObject
    if (json?.get("logged_in") != JsonPrimitive(false)) return null
    return steamStoreCountry(json.str("country_code"))
}

internal enum class StoreBrowseItemType(val idKey: String, val itemType: Long) {
    APP("appid", 0), PACKAGE("packageid", 1), BUNDLE("bundleid", 2),
}

internal fun offerRequest(ids: List<Long>, country: String, kind: StoreBrowseItemType): String = buildJsonObject {
    putJsonArray("ids") { ids.forEach { add(buildJsonObject { put(kind.idKey, it) }) } }
    putJsonObject("context") {
        put("language", "english")
        put("country_code", country)
        put("steam_realm", 1)
    }
    putJsonObject("data_request") {
        put("include_all_purchase_options", true)
        if (kind != StoreBrowseItemType.APP) put("include_included_items", true)
        if (kind == StoreBrowseItemType.BUNDLE) {
            putJsonObject("included_item_data_request") { put("include_related_items", true) }
        }
    }
}.toString()

internal fun JsonObject?.obj(key: String) = this?.get(key) as? JsonObject
internal fun JsonObject?.array(key: String) = this?.get(key) as? JsonArray
internal fun JsonObject?.str(key: String): String? =
    (this?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject?.num(key: String): Long? =
    (this?.get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toLongOrNull()

private suspend fun <T> storefrontRequest(call: suspend () -> T?): T? = try {
    call()
} catch (_: IOException) {
    null
} catch (_: SerializationException) {
    null
}
