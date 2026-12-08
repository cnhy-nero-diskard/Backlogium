package com.example.backlogium.data.repo

import com.example.backlogium.data.backup.DatabaseTransactionScope
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.dao.CollectionRouletteRow
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionPicker
import com.example.backlogium.domain.CollectionPickerTarget
import com.example.backlogium.domain.CollectionRouletteMember
import com.example.backlogium.domain.CollectionRoulettePool
import com.example.backlogium.domain.MoveNextResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Direct local membership actions, independent of any buffered editor draft. */
@Singleton
class CollectionMembershipRepository @Inject constructor(
    private val database: BacklogiumDatabase,
    private val identity: AccountDataWriteGuard,
    private val transaction: DatabaseTransactionScope,
) {
    suspend fun accountIdentity(): String = identity.capture()
    fun picker(appId: Long): Flow<CollectionPicker> = combine(
        database.collectionDao().observeCollections(), database.collectionDao().observeAllMembers(),
        database.playerProfileDao().observe(),
    ) { collections, members, profile ->
        val existing = members.filter { it.appId == appId }.mapTo(mutableSetOf()) { it.collectionId }
        CollectionPicker(profile?.steamId.orEmpty(), collections.map {
            CollectionPickerTarget(it.id, it.name, it.id in existing)
        })
    }

    suspend fun add(collectionId: Long, appId: Long, steamId: String): Boolean = transaction.runDeadlineEvidence {
        checkTarget(collectionId, appId, steamId)
        val dao = database.collectionDao()
        if (dao.getMembers(collectionId).any { it.appId == appId }) false else {
            dao.addMember(collectionId, appId)
            true
        }
    }

    suspend fun remove(collectionId: Long, appId: Long, steamId: String): Boolean = transaction.runDeadlineEvidence {
        checkTarget(collectionId, appId, steamId)
        val dao = database.collectionDao()
        if (dao.getMembers(collectionId).none { it.appId == appId }) false else {
            dao.removeMember(collectionId, appId)
            dao.getMembers(collectionId).forEachIndexed { index, member ->
                dao.setOrderIndex(collectionId, member.appId, index)
            }
            true
        }
    }

    internal fun observeRoulettePool(collectionId: Long): Flow<CollectionRoulettePool?> =
        database.collectionDao().observeRouletteRows(collectionId)
            .map { it.toRoulettePool() }
            .distinctUntilChanged()

    internal suspend fun roulettePool(collectionId: Long): CollectionRoulettePool? =
        database.collectionDao().getRouletteRows(collectionId).toRoulettePool()

    internal suspend fun moveNext(collectionId: Long, appId: Long, steamId: String): MoveNextResult = transaction.run {
        identity.check(steamId)
        val pool = roulettePool(collectionId)?.takeIf { it.mode == CollectionMode.ORDERED_QUEUE }
            ?: return@run MoveNextResult.INELIGIBLE
        val eligibleIds = pool.eligible.mapTo(mutableSetOf()) { it.appId }
        if (appId !in eligibleIds) return@run MoveNextResult.INELIGIBLE

        val dao = database.collectionDao()
        val memberIds = dao.getMembers(collectionId).map { it.appId }
        val visibleUnfinished = memberIds.filter { it in eligibleIds }
        if (visibleUnfinished.first() == appId) return@run MoveNextResult.ALREADY_NEXT

        val nextOrder = (listOf(appId) + visibleUnfinished.filterNot { it == appId }).iterator()
        dao.reorderMembers(collectionId, memberIds.map { if (it in eligibleIds) nextOrder.next() else it })
        MoveNextResult.MOVED
    }

    private suspend fun checkTarget(collectionId: Long, appId: Long, steamId: String) {
        identity.check(steamId)
        require(database.collectionDao().getById(collectionId) != null) {
            "Collection is no longer available. Refresh and retry."
        }
        require(database.gameDao().getById(appId) != null && !database.hiddenGameDao().isHidden(appId)) {
            "Game is no longer available. Refresh and retry."
        }
    }
}

private fun List<CollectionRouletteRow>.toRoulettePool(): CollectionRoulettePool? {
    val mode = firstOrNull()?.mode ?: return null
    return CollectionRoulettePool.from(mode, mapNotNull { row ->
        row.appId?.let { CollectionRouletteMember(it, row.visibleName, row.done) }
    })
}
