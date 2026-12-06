package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import kotlinx.coroutines.flow.Flow

private const val PERSONALLY_OWNED = "SELECT appId FROM games WHERE source = 'STEAM_OWNED'"
private const val CANDIDATE_STOREFRONT =
    "COALESCE(candidate.resolvedStorefront, candidate.sale_storefront, " +
        "CASE WHEN candidate.storefrontPolicy IS NOT NULL AND candidate.storefrontPolicy != 'AUTO' " +
        "THEN candidate.storefrontPolicy END)"
private const val SELECTED_PRICE_OBSERVATION_ID =
    "(SELECT candidate.id FROM wishlist_price_observations candidate " +
        "WHERE candidate.appId = o.appId ORDER BY CASE " +
        "WHEN candidate.storefrontPolicy = :policy AND (:storefront IS NULL OR $CANDIDATE_STOREFRONT = :storefront OR " +
        "(:policy = 'AUTO' AND $CANDIDATE_STOREFRONT IS NULL)) THEN 0 " +
        "WHEN $CANDIDATE_STOREFRONT = :storefront THEN 1 " +
        "WHEN candidate.storefrontPolicy = :policy THEN 2 ELSE 3 END, candidate.id DESC LIMIT 1)"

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

    /** The newest compatible observation wins, including ordinary Auto quotes without regional proof. */
    @Query(
        "SELECT * FROM wishlist_price_observations WHERE id IN " +
            "(SELECT $SELECTED_PRICE_OBSERVATION_ID FROM (SELECT DISTINCT appId FROM wishlist_price_observations) o)",
    )
    fun observeLatestPricesForDisplay(
        policy: String,
        storefront: String?,
    ): Flow<List<WishlistPriceObservation>>

    @Query(
        "SELECT * FROM wishlist_price_observations WHERE id IN " +
            "(SELECT MAX(o.id) FROM wishlist_price_observations o " +
            "INNER JOIN wishlist_items i ON i.appId = o.appId " +
            "WHERE COALESCE(o.resolvedStorefront, o.sale_storefront, " +
            "CASE WHEN o.storefrontPolicy IS NOT NULL AND o.storefrontPolicy != 'AUTO' " +
            "THEN o.storefrontPolicy END) = :storefront GROUP BY o.appId)",
    )
    suspend fun latestPricesForReplay(storefront: String): List<WishlistPriceObservation>

    @Query("DELETE FROM wishlist_price_observations")
    suspend fun deleteAllObservations()
}
