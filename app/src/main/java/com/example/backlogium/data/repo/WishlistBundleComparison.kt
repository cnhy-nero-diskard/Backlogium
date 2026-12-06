package com.example.backlogium.data.repo

import com.example.backlogium.data.local.entity.WishlistBundleGameOffer
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleDetails
import com.example.backlogium.domain.WishlistBundleType
import com.example.backlogium.domain.normalizedPriceCurrency
import com.example.backlogium.domain.steamStoreCountry
import kotlinx.serialization.json.JsonObject

internal fun WishlistPriceObservation.country() =
    resolvedStorefront ?: saleDeadline?.storefront ?: steamStoreCountry(storefrontPolicy)

internal fun WishlistPriceObservation.currentAmount(storefront: BundleStorefront, now: Long): StorePrice.Amount? {
    val country = country()
    val currency = normalizedPriceCurrency(currency) ?: return null
    if (country != null && country != storefront.country || currency != storefront.currency) return null
    if (now - observedAt !in 0L..WishlistRepository.FRESHNESS_WINDOW_MILLIS) return null
    if (saleDeadline?.endsAt?.let { it <= now } == true) return null
    val display = formatted?.takeIf(String::isNotBlank) ?: return null
    val payable = finalMinorUnits?.takeIf { it > 0 || it == 0L && explicitZero } ?: return null
    val regular = initialMinorUnits?.takeIf { it >= payable } ?: return null
    val discount = discountPercent?.takeIf { it in 0..100 } ?: return null
    return StorePrice.Amount(currency, payable, regular, discount, display, listFormatted, saleDeadline)
}

internal fun WishlistPriceObservation.salePackage(storefront: BundleStorefront, now: Long): WishlistBundleGameOffer? {
    val deadline = saleDeadline?.takeIf { it.storefront == storefront.country && it.endsAt > now } ?: return null
    val id = deadline.offerId.takeIf { it.startsWith("sub/") }?.substringAfter('/')?.toLongOrNull() ?: return null
    val members = verifiedPackageAppIds?.takeIf { appId in it } ?: return null
    return currentAmount(storefront, now)?.gameOffer(this, id, members, deadline.endsAt)
}

internal fun JsonObject.matchingCurrentOffer(price: StorePrice.Amount, now: Long): PurchaseOffer? =
    matchingOffers(price).singleOrNull()?.takeIf { offer ->
        if (price.discountPercent > 0) {
            val endsAt = offer.endSeconds?.times(1_000) ?: return@takeIf false
            endsAt > now && (price.saleDeadline == null || price.saleDeadline.endsAt == endsAt)
        } else {
            offer.endSeconds == null && price.finalMinorUnits == price.initialMinorUnits
        }
    }

internal fun StorePrice.Amount.gameOffer(
    observation: WishlistPriceObservation,
    packageId: Long,
    members: List<Long>,
    offerEndsAt: Long?,
): WishlistBundleGameOffer? {
    if (observation.id <= 0) return null
    val payable = finalMinorUnits ?: return null
    val regular = initialMinorUnits ?: return null
    return WishlistBundleGameOffer(
        packageId, members, payable, regular, discountPercent,
        observation.id, observation.observedAt, offerEndsAt,
    )
}

internal fun WishlistBundleGameOffer.matches(price: StorePrice.Amount): Boolean =
    finalMinorUnits == price.finalMinorUnits && initialMinorUnits == price.initialMinorUnits &&
        discountPercent == price.discountPercent

internal fun WishlistBundleGameOffer.matches(
    observation: WishlistPriceObservation,
    price: StorePrice.Amount,
    now: Long,
): Boolean = observation.id > 0 && priceObservationId == observation.id &&
    priceObservedAt == observation.observedAt && offerEndsAt?.let { it > now } != false &&
    (price.saleDeadline?.let { it.offerId == "sub/$packageId" && it.endsAt == offerEndsAt } ?: true) &&
    matches(price)

internal fun compareBundleToPackage(
    appId: Long,
    bundle: WishlistBundleDetails,
    storefront: BundleStorefront,
    game: StorePrice.Amount,
    proof: WishlistBundleGameOffer,
): WishlistBundleComparison? {
    if (bundle.type == WishlistBundleType.UNKNOWN || !proof.matches(game) || appId !in proof.appIds) return null
    val bundlePrice = bundle.price?.minorUnits ?: return null
    val gamePrice = steamComparisonMinorUnits(proof.finalMinorUnits, storefront.currency) ?: return null
    val base = proof.appIds.toSet()
    if (!bundle.contents.mapTo(mutableSetOf()) { it.appId }.containsAll(base)) return null
    val additional = bundle.contents.filterNot { it.appId in base }.distinctBy { it.appId }
    if (additional.isEmpty() || additional.any { it.type == WishlistBundleContent.Type.UNKNOWN }) return null
    return WishlistBundleComparison(bundlePrice - gamePrice, additional.size)
}
