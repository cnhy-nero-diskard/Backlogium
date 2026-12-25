package com.example.backlogium.data.repo

import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The account-owned Room reset. Keeping this transaction separate from credential promotion
 * makes the durable account-change protocol directly testable and keeps retry behavior explicit.
 */
@Singleton
class AccountRoomReset @Inject constructor(
    private val database: BacklogiumDatabase,
) {
    suspend fun resetForAccountChange(steamId: String) {
        database.withTransaction {
            database.gamePreferenceDao().deleteAll()
            database.sessionDao().deleteAll()
            database.achievementDao().deleteAll()
            database.achievementWatchDao().deleteAll()
            database.achievementAdmissionDao().deleteAll()
            database.progressAlertDao().deleteAll()
            database.achievementCatalogueDao().clearEntries()
            database.achievementCatalogueDao().clearCache()
            database.gameGenreCacheDao().deleteAll()
            database.gameTagCacheDao().deleteAll()
            database.gameAchievementSyncDao().deleteAll()
            database.collectionDao().deleteAllMembers()
            // A hide is a statement about one account's library. Carrying it across would hide
            // whatever the new account happens to own under the same app ids.
            database.hiddenGameDao().deleteAll()
            database.collectionDao().deleteAll()
            database.deadlineArchiveDao().deleteAll()
            database.dailyProgressDao().deleteAll()
            database.diagnosticsDao().deleteAll()
            database.libraryPollCommitDao().clear()
            // Cloud read audit rows describe one account's accepted timeline. Keeping them
            // would leave the previous account's success visible as Healthy in Settings and
            // its intervals visible in Diagnostics until the new account reads.
            database.cloudReadDao().deleteAll()
            // Pending placement evidence is account-bound, even when no reader is configured.
            database.pendingCloudEvidenceDao().deleteAllIntervals()
            database.pendingCloudEvidenceDao().deleteAllBoundaries()
            // Historical staging and its apply/undo journal belong to the old Steam identity.
            database.cloudHistoricalDao().deleteAllOperations()
            database.gameDao().deleteAll()
            // Which shared games were removed is a decision about one person's borrowed library;
            // carrying it to another account would silently refuse to admit their games.
            database.excludedSharedGameDao().deleteAll()
            // Recovery observation state, funded contributions and their placements are about one
            // Steam identity's quantity history; a new account must start with a fresh detector
            // baseline, never diff against the previous account's high-water marks.
            database.playtimeRecoveryDao().clearAll()
            // What the previous account wanted, and what those games cost while they wanted it,
            // is that account's data — and the new account's wishlist is a different list.
            database.wishlistDao().deleteAllItems()
            database.wishlistDao().deleteAllObservations()
            database.playerProfileDao().insertIfMissing()
            // longestStreak is a historical fact only within one Steam identity. Carrying it to
            // another person would attribute the old account's record to the new account.
            database.playerProfileDao().resetForAccountChange(steamId)
        }
    }
}
