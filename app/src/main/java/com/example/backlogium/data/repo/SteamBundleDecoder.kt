package com.example.backlogium.data.repo

import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleDetails
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import com.example.backlogium.domain.normalizedPriceCurrency
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

internal sealed interface SteamBundleResult {
    data class Available(val name: String, val details: WishlistBundleDetails) : SteamBundleResult
    data object Unavailable : SteamBundleResult
}

/** A missing map key is unresolved. A verified app with no options maps to an empty set. */
internal fun decodeBundleCandidates(body: JsonObject?, requested: Set<Long>): Map<Long, Set<Long>> =
    body.exactItems(requested, itemType = 0).mapNotNull { (appId, item) ->
        if (item.num("appid") != appId) return@mapNotNull null
        val candidates = when {
            item.isUnavailable() -> emptySet()
            item.isAvailable() -> item.bundleCandidates() ?: return@mapNotNull null
            else -> return@mapNotNull null
        }
        appId to candidates
    }.toMap()

internal fun decodeRegionalBundles(
    body: JsonObject?,
    requested: Set<Long>,
    currency: String?,
): Map<Long, SteamBundleResult> =
    body.exactItems(requested, itemType = 2).mapNotNull { (bundleId, item) ->
        val result = when {
            item.isUnavailable() -> SteamBundleResult.Unavailable
            item.isAvailable() -> item.bundleListing(bundleId, currency) ?: return@mapNotNull null
            else -> return@mapNotNull null
        }
        bundleId to result
    }.toMap()

internal fun decodeStoreCurrency(body: JsonObject?): String? =
    normalizedPriceCurrency(body.obj("response").str("currency_code"))

internal fun JsonObject?.exactItems(requested: Set<Long>, itemType: Long): Map<Long, JsonObject> =
    obj("response").array("store_items").orEmpty().mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val id = item.num("id") ?: return@mapNotNull null
        if (id !in requested || item.num("item_type") != itemType) return@mapNotNull null
        id to item
    }.groupBy({ it.first }, { it.second }).mapNotNull { (id, items) ->
        items.distinct().singleOrNull()?.let { id to it }
    }.toMap()

internal fun JsonObject.isAvailable(): Boolean =
    num("success") == 1L && get("visible") == JsonPrimitive(true) &&
        get("unvailable_for_country_restriction") != JsonPrimitive(true)

private fun JsonObject.isUnavailable(): Boolean =
    get("unvailable_for_country_restriction") == JsonPrimitive(true) ||
        (num("success") in setOf(1L, 15L) && get("visible") == JsonPrimitive(false))

private fun JsonObject.bundleCandidates(): Set<Long>? {
    val options = get("purchase_options")
    if (options == null && get("best_purchase_option") == null) return emptySet()
    if (options !is JsonArray) return null
    val bundles = mutableSetOf<Long>()
    for (value in options) {
        val option = value as? JsonObject ?: return null
        val bundle = option.num("bundleid")
        if (bundle != null && bundle > 0 && (option["packageid"] == null || option["packageid"] == JsonNull)) {
            bundles += bundle
        } else if (option.num("packageid")?.let { it > 0 } != true ||
            (option["bundleid"] != null && option["bundleid"] != JsonNull)
        ) {
            return null
        }
    }
    return bundles
}

private fun JsonObject.bundleListing(bundleId: Long, currency: String?): SteamBundleResult.Available? {
    val name = str("name")?.takeIf(String::isNotBlank) ?: return null
    val contents = verifiedContents() ?: return null
    val option = array("purchase_options").orEmpty().mapNotNull { it as? JsonObject }
        .filter { it.num("bundleid") == bundleId && (it["packageid"] == null || it["packageid"] == JsonNull) }
        .distinct().singleOrNull()
    val type = when (option?.get("must_purchase_as_set")) {
        JsonPrimitive(true) -> WishlistBundleType.MUST_PURCHASE_TOGETHER
        JsonPrimitive(false) -> WishlistBundleType.COMPLETE_THE_SET
        else -> WishlistBundleType.UNKNOWN
    }
    val optedPrice = option?.publicPrice(currency)
    val details = WishlistBundleDetails(type, contents, optedPrice, option?.firstComponentExpiry())
    return SteamBundleResult.Available(name, details)
}

/** Both Steam lists must describe the same distinct apps before membership is complete. */
internal fun JsonObject.verifiedContents(): List<WishlistBundleContent>? {
    val ids = array("included_appids")?.map { value ->
        (value as? JsonPrimitive)?.takeUnless { it.isString }
            ?.content?.toLongOrNull()?.takeIf { it > 0 } ?: return null
    }?.toSet()?.takeIf { it.isNotEmpty() } ?: return null
    val apps = obj("included_items").array("included_apps")?.map { value ->
        (value as? JsonObject)?.bundleContent() ?: return null
    } ?: return null
    val unique = apps.distinct()
    return unique.takeIf { it.size == ids.size && it.map(WishlistBundleContent::appId).toSet() == ids }
}

private fun JsonObject.bundleContent(): WishlistBundleContent? {
    val appId = num("appid")?.takeIf { it > 0 } ?: return null
    if (num("id") != appId || num("item_type") != 0L || num("success") != 1L) return null
    val type = when (num("type")) {
        0L -> WishlistBundleContent.Type.GAME
        4L -> WishlistBundleContent.Type.DLC
        11L -> WishlistBundleContent.Type.SOUNDTRACK
        null -> WishlistBundleContent.Type.UNKNOWN
        else -> WishlistBundleContent.Type.OTHER
    }
    return WishlistBundleContent(
        appId,
        str("name")?.takeIf(String::isNotBlank),
        type,
        obj("related_items").num("parent_appid")?.takeIf { it > 0 },
    )
}

private fun JsonObject.publicPrice(currency: String?): WishlistBundlePrice? {
    val formatted = str("formatted_final_price")?.takeIf(String::isNotBlank) ?: return null
    val payable = amount("final_price_in_cents")
    val canShowDiscount = get("price_cannot_be_displayed_as_discount") == JsonPrimitive(false) &&
        get("hide_discount_pct_for_compliance") == JsonPrimitive(false)
    val standing = num("bundle_discount_pct")?.takeIf { canShowDiscount && it in 1..100 }?.toInt()
    val reference = payable?.takeIf { canShowDiscount }?.let { verifiedReference(it, standing) }
    return WishlistBundlePrice(formatted, payable?.let { steamComparisonMinorUnits(it, currency) }, standing, reference)
}

private fun JsonObject.verifiedReference(payable: Long, standing: Int?): WishlistBundlePrice.Reference? {
    val percent = num("combined_discount_pct")?.takeIf { it in 1..100 }?.toInt() ?: return null
    val baseline = amount("price_before_bundle_discount")?.takeIf { it > payable } ?: return null
    val display = str("formatted_price_before_bundle_discount")?.takeIf(String::isNotBlank) ?: return null
    val active = array("active_discounts")
    val basis = when {
        !active.isNullOrEmpty() && percent > (standing ?: 0) -> WishlistBundlePrice.Reference.Basis.COMBINED
        (get("active_discounts") == null || active?.isEmpty() == true) && percent == standing ->
            WishlistBundlePrice.Reference.Basis.STANDING
        else -> return null
    }
    if (abs((baseline - payable).toDouble() / baseline * 100 - percent) >= 1) return null
    return WishlistBundlePrice.Reference(display, percent, basis)
}

private fun JsonObject.firstComponentExpiry(): Long? =
    array("active_discounts").orEmpty().mapNotNull {
        val seconds = (it as? JsonObject).num("discount_end_date") ?: return@mapNotNull null
        seconds.takeIf { it in 1..Long.MAX_VALUE / 1_000 }?.times(1_000)
    }.minOrNull()

private val storeAmount = Regex("0|[1-9][0-9]*")

private fun JsonObject.amount(key: String): Long? =
    str(key)?.takeIf(storeAmount::matches)?.toLongOrNull()

/** These currencies have matching GetItems and appdetails scales in the recorded samples. */
internal fun steamComparisonMinorUnits(amount: Long, currency: String?): Long? = when (currency) {
    "USD", "PHP" -> amount.takeIf { it >= 0 }
    "JPY" -> amount.takeIf { it >= 0 && it % 100 == 0L }?.div(100)
    else -> null
}
