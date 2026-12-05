package com.example.backlogium.domain

import kotlinx.serialization.Serializable

@Serializable
enum class WishlistBundleType { COMPLETE_THE_SET, MUST_PURCHASE_TOGETHER, UNKNOWN }

@Serializable
data class WishlistBundleContent(
    val appId: Long,
    val name: String?,
    val type: Type,
    val parentAppId: Long? = null,
) {
    @Serializable
    enum class Type { GAME, DLC, SOUNDTRACK, OTHER, UNKNOWN }
}

@Serializable
data class WishlistBundlePrice(
    val formatted: String,
    val minorUnits: Long?,
    val standingDiscountPercent: Int?,
    val reference: Reference?,
) {
    @Serializable
    data class Reference(val formatted: String, val percent: Int, val basis: Basis) {
        @Serializable
        enum class Basis { STANDING, COMBINED }
    }
}

@Serializable
data class WishlistBundleDetails(
    val type: WishlistBundleType,
    val contents: List<WishlistBundleContent>,
    val price: WishlistBundlePrice?,
    val componentPriceChangeAt: Long?,
) {
    internal fun wantedCount(wantedAppIds: Set<Long>): Int =
        contents.map { it.appId }.toSet().count { it in wantedAppIds }
}

data class WishlistBundleOffer(
    val bundleId: Long,
    val name: String,
    val country: String,
    val currency: String?,
    val observedAt: Long,
    val current: Boolean,
    val details: WishlistBundleDetails,
    val wantedCount: Int,
    val comparison: WishlistBundleComparison? = null,
) {
    val storeUrl: String get() = "https://store.steampowered.com/bundle/$bundleId/"
}

data class WishlistBundleComparison(val minorUnitsDifference: Long, val additionalItems: Int)
