package com.example.backlogium.data.repo

import com.example.backlogium.data.local.entity.CachedWishlistBundle
import com.example.backlogium.data.local.entity.WishlistBundleDiscovery
import com.example.backlogium.data.local.entity.WishlistBundleGameOffer
import com.example.backlogium.data.local.entity.WishlistBundleQuote
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleDetails
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WishlistBundleComparisonTest {
    private val scope = BundleStorefront("JP", "JPY")
    private val game = WishlistPriceObservation(
        appId = 42, observedAt = NOW, currency = "JPY", finalMinorUnits = 700000, initialMinorUnits = 700000,
        discountPercent = 0, formatted = "¥7,000", storefrontPolicy = "JP", resolvedStorefront = "JP",
    )
    private val packageProof = WishlistBundleGameOffer(85, listOf(42), 700000, 700000, 0)
    private val details = WishlistBundleDetails(
        WishlistBundleType.COMPLETE_THE_SET,
        listOf(
            WishlistBundleContent(42, "Base game", WishlistBundleContent.Type.GAME),
            WishlistBundleContent(43, "Soundtrack", WishlistBundleContent.Type.SOUNDTRACK, 42),
        ),
        WishlistBundlePrice("¥6,272", 6272, null, null),
        componentPriceChangeAt = null,
    )
    private val quote = WishlistBundleQuote("JP", "JPY", 71, NOW, details)

    @Test fun comparesNormalizedAmountsOnlyInTheSameVerifiedRegionAndCurrency() {
        assertEquals(WishlistBundleComparison(-728, 1), offer().comparison)
        assertNull(offer(game.copy(currency = "USD")).comparison)
        assertNull(offer(game.copy(resolvedStorefront = "US")).comparison)
        assertNull(offer(game.copy(finalMinorUnits = 700001), proof = packageProof.copy(finalMinorUnits = 700001)).comparison)
    }

    @Test fun retainedOrIncompleteEvidenceStillShowsTheOfferWithoutArithmetic() {
        val stale = offer(quote = quote.copy(invalidatedAt = NOW))
        assertEquals(false, stale.current)
        assertEquals("¥6,272", stale.details.price?.formatted)
        assertNull(stale.comparison)
        assertNull(offer(game.copy(observedAt = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1)).comparison)
        assertNull(offer(proof = null).comparison)
        assertNull(offer(quote = quote.copy(details = details.copy(type = WishlistBundleType.UNKNOWN))).comparison)
        assertNull(offer(proof = packageProof.copy(appIds = listOf(42, 43))).comparison)
        assertNull(offer(proof = packageProof.copy(appIds = listOf(42, 51))).comparison)
    }

    private fun offer(
        game: WishlistPriceObservation = this.game,
        quote: WishlistBundleQuote = this.quote,
        proof: WishlistBundleGameOffer? = packageProof,
    ) = WishlistBundleCache(
        listOf(WishlistBundleDiscovery(42, "JP", "JPY", NOW, null, listOf(71), gameOffer = proof)),
        listOf(CachedWishlistBundle(quote, "Bundle")),
        mapOf("JP" to BundleStorefrontCheck(scope, NOW + 100)),
    ).offersFor(42, "JP", NOW, setOf(42), emptySet(), game).single()

    private companion object {
        const val NOW = 1_796_472_000_000L
    }
}
