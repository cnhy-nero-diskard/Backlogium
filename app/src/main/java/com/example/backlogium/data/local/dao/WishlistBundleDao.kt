package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.backlogium.data.local.entity.CachedWishlistBundle
import com.example.backlogium.data.local.entity.WishlistBundleDiscovery
import com.example.backlogium.data.local.entity.WishlistBundleIdentity
import com.example.backlogium.data.local.entity.WishlistBundleQuote
import kotlinx.coroutines.flow.Flow

private const val QUOTES_WITH_IDENTITY =
    "SELECT q.*, i.name FROM wishlist_bundle_quotes q INNER JOIN wishlist_bundle_identities i USING (bundleId)"

@Dao
interface WishlistBundleDao {
    @Query("SELECT * FROM wishlist_bundle_discovery")
    fun observeDiscoveries(): Flow<List<WishlistBundleDiscovery>>

    @Query(QUOTES_WITH_IDENTITY)
    fun observeQuotes(): Flow<List<CachedWishlistBundle>>

    @Query("SELECT * FROM wishlist_bundle_discovery WHERE country = :country AND currency = :currency")
    suspend fun discoveries(country: String, currency: String): List<WishlistBundleDiscovery>

    @Query("$QUOTES_WITH_IDENTITY WHERE q.country = :country AND q.currency = :currency")
    suspend fun quotes(country: String, currency: String): List<CachedWishlistBundle>

    @Query("SELECT appId FROM wishlist_items WHERE appId IN (:appIds)")
    suspend fun existingWishlistIds(appIds: List<Long>): List<Long>

    @Upsert
    suspend fun upsertIdentities(identities: List<WishlistBundleIdentity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIdentities(identities: List<WishlistBundleIdentity>)

    @Upsert
    suspend fun upsertQuotes(quotes: List<WishlistBundleQuote>)

    @Upsert
    suspend fun upsertDiscoveries(discoveries: List<WishlistBundleDiscovery>)

    @Query(
        "UPDATE wishlist_bundle_quotes SET invalidatedAt = :now " +
            "WHERE country = :country AND currency = :currency AND bundleId IN (:bundleIds) AND observedAt <= :now",
    )
    suspend fun invalidateQuotes(country: String, currency: String, bundleIds: List<Long>, now: Long)

    @Transaction
    suspend fun saveBatch(
        identities: List<WishlistBundleIdentity>,
        quotes: List<WishlistBundleQuote>,
        discoveries: List<WishlistBundleDiscovery>,
    ) {
        upsertIdentities(identities.filter { it.name.isNotBlank() })
        insertIdentities(identities.filter { it.name.isBlank() })
        val merged = quotes.groupBy { it.country to it.currency }.flatMap { (scope, newQuotes) ->
            val previous = quotes(scope.first, scope.second).associateBy { it.quote.bundleId }
            newQuotes.map { quote ->
                val invalidatedAt = previous[quote.bundleId]?.quote?.invalidatedAt
                if (invalidatedAt != null && invalidatedAt > quote.observedAt) quote.copy(invalidatedAt = invalidatedAt)
                else quote
            }
        }
        upsertQuotes(merged)
        val existing = existingWishlistIds(discoveries.map { it.appId }).toHashSet()
        upsertDiscoveries(discoveries.filter { it.appId in existing })
    }
}
