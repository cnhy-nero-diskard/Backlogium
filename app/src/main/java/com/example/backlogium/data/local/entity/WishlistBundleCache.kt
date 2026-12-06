package com.example.backlogium.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.backlogium.domain.WishlistBundleDetails
import kotlinx.serialization.Serializable

/** StoreBrowse is called in English, in Steam realm 1, for the anonymous public offer. */
@Entity(tableName = "wishlist_bundle_identities")
data class WishlistBundleIdentity(@PrimaryKey val bundleId: Long, val name: String)

@Entity(
    tableName = "wishlist_bundle_quotes",
    primaryKeys = ["country", "currency", "bundleId"],
    foreignKeys = [ForeignKey(
        entity = WishlistBundleIdentity::class,
        parentColumns = ["bundleId"],
        childColumns = ["bundleId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("bundleId")],
)
data class WishlistBundleQuote(
    val country: String,
    /** Empty when Steam has not supplied the storefront's currency. */
    val currency: String,
    val bundleId: Long,
    val observedAt: Long,
    /** Null only for an explicitly unavailable bundle. Unresolved requests leave the quote intact. */
    val details: WishlistBundleDetails?,
    val invalidatedAt: Long? = null,
)

data class CachedWishlistBundle(@Embedded val quote: WishlistBundleQuote, val name: String)

@Entity(
    tableName = "wishlist_bundle_discovery",
    primaryKeys = ["appId", "country", "currency"],
    foreignKeys = [ForeignKey(
        entity = WishlistItem::class,
        parentColumns = ["appId"],
        childColumns = ["appId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["country", "currency"])],
)
data class WishlistBundleDiscovery(
    val appId: Long,
    val country: String,
    val currency: String,
    /** Null until some membership evidence is available. An empty completed result has a timestamp. */
    val checkedAt: Long?,
    val retryAt: Long?,
    val bundleIds: List<Long>,
    val retainedBundleIds: List<Long> = emptyList(),
    val gameOffer: WishlistBundleGameOffer? = null,
)

/** Exact regional package evidence for comparing a game purchase with a public bundle. */
@Serializable
data class WishlistBundleGameOffer(
    val packageId: Long,
    val appIds: List<Long>,
    val finalMinorUnits: Long,
    val initialMinorUnits: Long,
    val discountPercent: Int,
    val priceObservationId: Long? = null,
    val priceObservedAt: Long? = null,
    val offerEndsAt: Long? = null,
)
