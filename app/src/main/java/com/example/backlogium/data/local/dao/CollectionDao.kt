package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.Update
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.CollectionMember
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionTimeBasis
import kotlinx.coroutines.flow.Flow

data class CollectionRouletteRow(
    val mode: CollectionMode,
    val appId: Long?,
    val visibleName: String?,
    val done: Boolean,
)

// One query keeps visibility, membership, and mode on the same database revision.
private const val ROULETTE_ROWS = """
    SELECT c.mode, m.appId, COALESCE(m.done, 0) AS done,
        CASE WHEN h.appId IS NULL AND g.appId IS NOT NULL
            THEN COALESCE(NULLIF(g.name, ''), 'Game ' || m.appId) END AS visibleName
    FROM collections c
    LEFT JOIN collection_members m ON m.collectionId = c.id
    LEFT JOIN games g ON g.appId = m.appId
    LEFT JOIN hidden_games h ON h.appId = m.appId
    WHERE c.id = :collectionId
    ORDER BY m.orderIndex, m.appId
"""

/**
 * Persistence for custom collections and their members (add-custom-collections). Collections
 * are app-owned state: every read/write here is local Room, and the Steam sync worker never
 * touches these tables, so a games-table rebuild cannot reset, drop, or reorder them.
 */
@Dao
interface CollectionDao {

    @Query("SELECT * FROM collections ORDER BY displayOrder ASC, id ASC")
    fun observeCollections(): Flow<List<Collection>>

    @Query("SELECT * FROM collections ORDER BY displayOrder ASC, id ASC")
    suspend fun getAll(): List<Collection>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: Long): Collection?

    @Query("SELECT * FROM collections WHERE id = :id")
    fun observeById(id: Long): Flow<Collection?>

    @Insert
    suspend fun insert(collection: Collection): Long

    @Update
    suspend fun update(collection: Collection)

    /** Insert-or-replace by PK — the backup/restore merge engine's row key (add-backup-restore). */
    @Upsert
    suspend fun upsert(collection: Collection)

    @Upsert
    suspend fun upsertMember(member: CollectionMember)

    @Query(
        "UPDATE collections SET name = :name, mode = :mode, sort = :sort, targetDate = :targetDate, accent = :accent, timeBasis = :timeBasis, description = :description, " +
            "deadlineZone = :deadlineZone " +
            "WHERE id = :id",
    )
    suspend fun updateDetails(
        id: Long,
        name: String,
        mode: CollectionMode,
        sort: CollectionSort,
        targetDate: String?,
        accent: CollectionAccent?,
        timeBasis: CollectionTimeBasis,
        description: String?,
        deadlineZone: String? = null,
    )

    @Query(
        "UPDATE collections SET displayOrder = :displayOrder " +
            "WHERE id = :id",
    )
    suspend fun setDisplayOrder(id: Long, displayOrder: Int)

    /** Persist a new full collection sequence atomically. */
    @Transaction
    suspend fun reorderCollections(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            setDisplayOrder(id, index)
        }
    }

    /** Deleting a collection cascades to its memberships via the FK. */
    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM collection_members WHERE collectionId = :collectionId ORDER BY orderIndex ASC")
    fun observeMembers(collectionId: Long): Flow<List<CollectionMember>>

    @Query("SELECT * FROM collection_members WHERE collectionId = :collectionId ORDER BY orderIndex ASC")
    suspend fun getMembers(collectionId: Long): List<CollectionMember>

    @Query(ROULETTE_ROWS)
    fun observeRouletteRows(collectionId: Long): Flow<List<CollectionRouletteRow>>

    @Query(ROULETTE_ROWS)
    suspend fun getRouletteRows(collectionId: Long): List<CollectionRouletteRow>

    /** All members across every collection, ordered for stable grouping by collectionId. */
    @Query("SELECT * FROM collection_members ORDER BY collectionId ASC, orderIndex ASC")
    fun observeAllMembers(): Flow<List<CollectionMember>>

    @Query("SELECT * FROM collection_members ORDER BY collectionId ASC, orderIndex ASC")
    suspend fun getAllMembers(): List<CollectionMember>

    @Query("DELETE FROM collection_members")
    suspend fun deleteAllMembers()

    @Query("DELETE FROM collections")
    suspend fun deleteAll()

    /** Persist or clear a member's manual done mark (ordered-queue collections). */
    @Query(
        "UPDATE collection_members SET done = :done " +
            "WHERE collectionId = :collectionId AND appId = :appId",
    )
    suspend fun setMemberDone(collectionId: Long, appId: Long, done: Boolean)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMember(member: CollectionMember)

    @Query("DELETE FROM collection_members WHERE collectionId = :collectionId AND appId = :appId")
    suspend fun removeMember(collectionId: Long, appId: Long)

    @Query(
        "UPDATE collection_members SET orderIndex = :orderIndex " +
            "WHERE collectionId = :collectionId AND appId = :appId",
    )
    suspend fun setOrderIndex(collectionId: Long, appId: Long, orderIndex: Int)

    /**
     * Append a member at the end of the current sequence. Ignored (no-op via
     * [OnConflictStrategy.IGNORE]) when the game is already a member — a game can be added to a
     * collection only once, though it may belong to many collections independently.
     */
    @Transaction
    suspend fun addMember(collectionId: Long, appId: Long) {
        check(getById(collectionId) != null) { "Collection no longer exists" }
        val orderIndex = getMembers(collectionId).size
        insertMember(CollectionMember(collectionId = collectionId, appId = appId, orderIndex = orderIndex))
    }

    /**
     * Persist a new full sequence for a collection atomically: each app id's position in
     * [orderedAppIds] becomes its [CollectionMember.orderIndex]. Ids absent from the list keep
     * their existing index, so a partial reorder never corrupts the rest of the sequence.
     */
    @Transaction
    suspend fun reorderMembers(collectionId: Long, orderedAppIds: List<Long>) {
        orderedAppIds.forEachIndexed { index, appId ->
            setOrderIndex(collectionId, appId, index)
        }
    }
}
