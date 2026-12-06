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
    val storeUrl: String get() = steamStoreAppUrl(appId)

    @Serializable
    enum class Type { GAME, DLC, SOUNDTRACK, OTHER, UNKNOWN }
}

internal fun steamStoreAppUrl(appId: Long): String = "https://store.steampowered.com/app/$appId"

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
)

data class WishlistBundleOffer(
    val bundleId: Long,
    val name: String,
    val country: String,
    val currency: String?,
    val observedAt: Long,
    val current: Boolean,
    val details: WishlistBundleDetails,
    val wishlistedAppIds: Set<Long> = emptySet(),
    val ownedAppIds: Set<Long> = emptySet(),
    val comparison: WishlistBundleComparison? = null,
) {
    val storeUrl: String get() = "https://store.steampowered.com/bundle/$bundleId/"
}

data class WishlistBundleComparison(val minorUnitsDifference: Long, val additionalItems: Int)
