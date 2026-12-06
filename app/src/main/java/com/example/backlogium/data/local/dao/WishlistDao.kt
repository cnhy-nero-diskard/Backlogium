package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import kotlinx.coroutines.flow.Flow

private const val PERSONALLY_OWNED = "SELECT appId FROM games WHERE source = 'STEAM_OWNED'"

@Dao
interface WishlistDao {

    /**
     * Entries in Steam's own order: prioritized ones first, ascending, then everything
     * unprioritized by when it was added. Priority 0 means "no priority set", so ordering by the
     * column alone would put every unprioritized entry above the player's actual first choice.
     */
    @Query(
        "SELECT * FROM wishlist_items ORDER BY CASE WHEN priority = 0 THEN 1 ELSE 0 END, priority ASC, addedAt ASC",
    )
    fun observeItems(): Flow<List<WishlistItem>>

    @Query(PERSONALLY_OWNED)
    fun observePersonallyOwnedAppIds(): Flow<List<Long>>

    @Query("SELECT appId FROM wishlist_items WHERE appId NOT IN ($PERSONALLY_OWNED)")
    suspend fun wantedAppIds(): List<Long>

    /** A one-shot read, for the refresh that has to merge Steam's entries onto what is stored. */
    @Query("SELECT * FROM wishlist_items")
    suspend fun items(): List<WishlistItem>

    @Upsert
    suspend fun upsertItems(items: List<WishlistItem>)

    /**
     * Drop entries Steam no longer lists. Called only after a wishlist read that actually
     * succeeded — a failed read says nothing about what is still wanted, and clearing on one
     * would empty the section every time the endpoint blinked.
     */
    @Query("DELETE FROM wishlist_items WHERE lastSeenAt < :seenBefore")
    suspend fun deleteItemsNotSeenSince(seenBefore: Long)

    /** The oldest successful wishlist membership read across the retained entries. */
    @Query("SELECT MIN(lastSeenAt) FROM wishlist_items")
    suspend fun oldestLastSeenAt(): Long?

    @Query("DELETE FROM wishlist_items")
    suspend fun deleteAllItems()

    /** Append-only: observations are never updated, so there is no upsert here on purpose. */
    @Insert
    suspend fun insertObservations(observations: List<WishlistPriceObservation>)

    /**
     * The most recent observation per app. `MAX(id)` rather than `MAX(observedAt)` breaks ties in
     * insertion order, so two observations recorded in the same millisecond still resolve to the
     * later one.
     */
    @Query(
        "SELECT * FROM wishlist_price_observations WHERE id IN " +
            "(SELECT MAX(id) FROM wishlist_price_observations GROUP BY appId)",
    )
    fun observeLatestPrices(): Flow<List<WishlistPriceObservation>>

    /** Prefer the active policy/storefront, with a global latest row only as a retained fallback. */
    @Query(
        "SELECT * FROM wishlist_price_observations o WHERE o.id = COALESCE(" +
            "(SELECT MAX(matching.id) FROM wishlist_price_observations matching " +
            "WHERE matching.appId = o.appId AND " +
            "(COALESCE(matching.resolvedStorefront, matching.sale_storefront) = :storefront OR " +
            "(matching.storefrontPolicy = :policy AND " +
            "(COALESCE(matching.resolvedStorefront, matching.sale_storefront) IS NULL OR :storefront IS NULL)))), " +
            "(SELECT MAX(latest.id) FROM wishlist_price_observations latest WHERE latest.appId = o.appId))",
    )
    fun observeLatestPricesForDisplay(
        policy: String,
        storefront: String?,
    ): Flow<List<WishlistPriceObservation>>

    @Query(
        "SELECT * FROM wishlist_price_observations WHERE id IN " +
            "(SELECT MAX(o.id) FROM wishlist_price_observations o " +
            "INNER JOIN wishlist_items i ON i.appId = o.appId " +
            "WHERE COALESCE(o.resolvedStorefront, o.sale_storefront) = :storefront OR (o.storefrontPolicy = :policy " +
            "AND (COALESCE(o.resolvedStorefront, o.sale_storefront) IS NULL OR :storefront IS NULL)) GROUP BY o.appId)",
    )
    suspend fun latestPricesForReplay(policy: String, storefront: String?): List<WishlistPriceObservation>

    /**
     * The oldest usable latest observation across the non-owned wishlist, or null when it holds no
     * entries that will be priced. Missing, expired, or differently scoped observations return 0.
     *
     * Only each app's latest inserted observation participates: an expired historical row cannot
     * invalidate a newer quote. An entry never observed counts as 0. The ownership filter matches
     * `WishlistRepository.refreshPrices()`.
     */
    @Query(
        "SELECT MIN(CASE " +
            "WHEN latest.id IS NULL OR latest.storefrontPolicy IS NOT :storefrontPolicy THEN 0 " +
            "WHEN latest.discountPercent > 0 AND latest.sale_endsAt <= :now THEN 0 " +
            "ELSE latest.observedAt END) " +
            "FROM wishlist_items i LEFT JOIN wishlist_price_observations latest ON latest.id = " +
            "(SELECT MAX(o.id) FROM wishlist_price_observations o WHERE o.appId = i.appId) " +
            "WHERE i.appId NOT IN ($PERSONALLY_OWNED)",
    )
    suspend fun oldestLatestObservationAt(now: Long, storefrontPolicy: String): Long?

    @Query("DELETE FROM wishlist_price_observations")
    suspend fun deleteAllObservations()
}
