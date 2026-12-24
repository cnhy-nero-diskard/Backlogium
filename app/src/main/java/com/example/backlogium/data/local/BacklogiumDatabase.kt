package com.example.backlogium.data.local

import com.example.backlogium.data.local.dao.AchievementWatchDao
import com.example.backlogium.data.local.dao.AchievementAdmissionDao
import com.example.backlogium.data.local.entity.AchievementWatchWork
import com.example.backlogium.data.local.entity.AchievementAdmissionWork
import com.example.backlogium.data.local.dao.AchievementCatalogueDao
import com.example.backlogium.data.local.entity.AchievementCatalogueEntry
import com.example.backlogium.data.local.entity.AchievementCatalogueCache
import androidx.room.Database
import com.example.backlogium.data.local.dao.DesktopReportDao
import com.example.backlogium.data.local.dao.InstalledGameRow
import com.example.backlogium.data.local.dao.InstalledReportRow
import com.example.backlogium.data.local.dao.GamePreferenceDao
import com.example.backlogium.data.local.entity.GamePreference
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.backlogium.data.diagnostics.NETWORK_REQUEST_STATUS
import com.example.backlogium.data.diagnostics.REQUEST_COUNTER_HOUR_MILLIS
import com.example.backlogium.data.diagnostics.requestRoute
import com.example.backlogium.data.local.dao.AchievementDao
import com.example.backlogium.data.local.dao.CollectionDao
import com.example.backlogium.data.local.dao.DailyProgressDao
import com.example.backlogium.data.local.dao.DailyXpDao
import com.example.backlogium.data.local.dao.DiagnosticsDao
import com.example.backlogium.data.local.dao.CloudReadDao
import com.example.backlogium.data.local.dao.ExcludedSharedGameDao
import com.example.backlogium.data.local.dao.GameAchievementSyncDao
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.GameGenreCacheDao
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.dao.HltbDatasetDao
import com.example.backlogium.data.local.dao.LibraryPollCommitDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.PlaytimeRecoveryDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.dao.PendingCloudEvidenceDao
import com.example.backlogium.data.local.dao.CloudHistoricalDao
import com.example.backlogium.data.local.dao.SteamAssetDao
import com.example.backlogium.data.local.dao.SteamReviewCacheDao
import com.example.backlogium.data.local.dao.WishlistBundleDao
import com.example.backlogium.data.local.dao.WishlistDao
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.CollectionMember
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.ExcludedSharedGame
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameAchievementSync
import com.example.backlogium.data.local.entity.GameGenreCache
import com.example.backlogium.data.local.entity.GameTagCache
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDatasetLength
import com.example.backlogium.data.local.entity.HltbDatasetMapping
import com.example.backlogium.data.local.entity.HltbDatasetState
import com.example.backlogium.data.local.entity.LibraryPollCommit
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.PendingCloudInterval
import com.example.backlogium.data.local.entity.PendingCloudBoundary
import com.example.backlogium.data.local.entity.CloudHistoricalBoundary
import com.example.backlogium.data.local.entity.CloudHistoricalInterval
import com.example.backlogium.data.local.entity.CloudHistoricalJournal
import com.example.backlogium.data.local.entity.CloudHistoricalOperation
import com.example.backlogium.data.local.entity.GameRecoveryState
import com.example.backlogium.data.local.entity.DailyPlaytimeSnapshot
import com.example.backlogium.data.local.entity.PlaytimeContribution
import com.example.backlogium.data.local.entity.TimedContributionPlacement
import com.example.backlogium.data.local.entity.LocalTimingEvidence
import com.example.backlogium.data.local.entity.UnknownTimeAllocation
import com.example.backlogium.data.local.entity.UnknownTimeAllocationRecipe
import com.example.backlogium.data.local.entity.PlaytimeRecoveryJournal
import com.example.backlogium.data.local.entity.WishlistBundleDiscovery
import com.example.backlogium.data.local.entity.WishlistBundleIdentity
import com.example.backlogium.data.local.entity.WishlistBundleQuote
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.data.local.entity.PresenceDecision
import com.example.backlogium.data.local.entity.CloudReadRecord
import com.example.backlogium.data.local.entity.RequestBreakdown
import com.example.backlogium.data.local.entity.RequestTotal
import com.example.backlogium.data.local.entity.SteamAssetDownloadState
import com.example.backlogium.data.local.entity.SteamAssetManifest
import com.example.backlogium.data.local.entity.SteamReviewCache
import com.example.backlogium.data.local.entity.SyncRun

@Database(
    entities = [
        com.example.backlogium.data.notifications.ProgressAlert::class,
        Game::class,
        GamePreference::class,
        Session::class,
        DailyProgress::class,
        PlayerProfile::class,
        LibraryPollCommit::class,
        HltbData::class,
        HltbDatasetState::class,
        HltbDatasetMapping::class,
        HltbDatasetLength::class,
        Achievement::class,
        AchievementWatchWork::class,
        AchievementAdmissionWork::class,
        AchievementCatalogueEntry::class,
        AchievementCatalogueCache::class,
        SyncRun::class,
        RequestBreakdown::class,
        RequestTotal::class,
        PresenceDecision::class,
        CloudReadRecord::class,
        PendingCloudInterval::class,
        PendingCloudBoundary::class,
        Collection::class,
        CollectionMember::class,
        com.example.backlogium.data.local.entity.DeadlineRevision::class,
        com.example.backlogium.data.local.entity.DeadlineRevisionBatch::class,
        com.example.backlogium.data.local.entity.DeadlineArchiveRow::class,
        GameGenreCache::class,
        GameTagCache::class,
        SteamAssetManifest::class,
        SteamAssetDownloadState::class,
        GameAchievementSync::class,
        ExcludedSharedGame::class,
        WishlistItem::class,
        WishlistPriceObservation::class,
        WishlistBundleIdentity::class,
        WishlistBundleQuote::class,
        WishlistBundleDiscovery::class,
        HiddenGame::class,
        SteamReviewCache::class,
        CloudHistoricalOperation::class,
        CloudHistoricalInterval::class,
        CloudHistoricalBoundary::class,
        CloudHistoricalJournal::class,
        GameRecoveryState::class,
        DailyPlaytimeSnapshot::class,
        PlaytimeContribution::class,
        TimedContributionPlacement::class,
        UnknownTimeAllocation::class,
        UnknownTimeAllocationRecipe::class,
        PlaytimeRecoveryJournal::class,
        LocalTimingEvidence::class,
        InstalledGameRow::class,
        InstalledReportRow::class,
    ],
    version = 64,
    exportSchema = true,
)
@TypeConverters(Converters::class, WishlistBundleConverters::class)
abstract class BacklogiumDatabase : RoomDatabase() {
    abstract fun progressAlertDao(): com.example.backlogium.data.local.dao.ProgressAlertDao
    abstract fun gamePreferenceDao(): GamePreferenceDao
    abstract fun dailyActivityDao(): com.example.backlogium.data.local.dao.DailyActivityDao
    abstract fun dailyXpDao(): DailyXpDao
    abstract fun gameDao(): GameDao
    abstract fun sessionDao(): SessionDao
    abstract fun dailyProgressDao(): DailyProgressDao
    abstract fun libraryPollCommitDao(): LibraryPollCommitDao
    abstract fun playerProfileDao(): PlayerProfileDao
    abstract fun hltbDataDao(): HltbDataDao
    abstract fun hltbDatasetDao(): HltbDatasetDao
    abstract fun achievementCatalogueDao(): AchievementCatalogueDao
    abstract fun achievementWatchDao(): AchievementWatchDao
    abstract fun achievementAdmissionDao(): AchievementAdmissionDao
    abstract fun achievementInsightsDao(): com.example.backlogium.data.local.dao.AchievementInsightsDao
    abstract fun achievementDao(): AchievementDao
    abstract fun cloudReadDao(): CloudReadDao
    abstract fun pendingCloudEvidenceDao(): PendingCloudEvidenceDao
    abstract fun cloudHistoricalDao(): CloudHistoricalDao
    abstract fun diagnosticsDao(): DiagnosticsDao
    abstract fun collectionDao(): CollectionDao
    abstract fun deadlineArchiveDao(): com.example.backlogium.data.local.dao.DeadlineArchiveDao
    abstract fun gameGenreCacheDao(): GameGenreCacheDao
    abstract fun gameTagCacheDao(): GameTagCacheDao
    abstract fun gameAchievementSyncDao(): GameAchievementSyncDao
    abstract fun steamAssetDao(): SteamAssetDao
    abstract fun excludedSharedGameDao(): ExcludedSharedGameDao
    abstract fun wishlistDao(): WishlistDao
    abstract fun wishlistBundleDao(): WishlistBundleDao
    abstract fun hiddenGameDao(): HiddenGameDao
    abstract fun steamReviewCacheDao(): SteamReviewCacheDao
    abstract fun playtimeRecoveryDao(): PlaytimeRecoveryDao
    abstract fun desktopReportDao(): DesktopReportDao

    companion object {
        const val NAME = "backlogium.db"

        val MIGRATION_52_53 = object : Migration(52, 53) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE game_achievement_sync ADD COLUMN completedAt INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_achievement_sync_completedAt ON game_achievement_sync(completedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_achievements_unlockedAt ON achievements(unlockedAt)")
            }
        }

        val MIGRATION_54_55 = object : Migration(54, 55) {
            override fun migrate(db: SupportSQLiteDatabase) = DeadlineEvidenceSchema.migrate(db)
        }

        val MIGRATION_55_56 = object : Migration(55, 56) {
            override fun migrate(db: SupportSQLiteDatabase) = DeadlineEvidenceSchema.migrateTransactionBoundaries(db)
        }

        val MIGRATION_56_57 = object : Migration(56, 57) {
            override fun migrate(db: SupportSQLiteDatabase) = DeadlineEvidenceSchema.migrateModeBoundaries(db)
        }

        val MIGRATION_57_58 = object : Migration(57, 58) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE wishlist_price_observations ADD COLUMN explicitZero INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_58_59 = object : Migration(58, 59) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN sale_endsAt INTEGER")
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN sale_verifiedAt INTEGER")
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN sale_source TEXT")
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN sale_storefront TEXT")
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN sale_offerId TEXT")
            }
        }

        val MIGRATION_59_60 = object : Migration(59, 60) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN storefrontPolicy TEXT")
            }
        }

        val MIGRATION_60_61 = object : Migration(60, 61) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `desktop_report` (" +
                        "`id` INTEGER NOT NULL, `pairingId` TEXT NOT NULL, `confirmedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `desktop_installed_games` (" +
                        "`appId` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, PRIMARY KEY(`appId`))",
                )
            }
        }

        val MIGRATION_61_62 = object : Migration(61, 62) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN resolvedStorefront TEXT")
                db.execSQL("ALTER TABLE wishlist_price_observations ADD COLUMN verifiedPackageAppIds TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS wishlist_bundle_identities (" +
                        "bundleId INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS wishlist_bundle_quotes (" +
                        "country TEXT NOT NULL, currency TEXT NOT NULL, bundleId INTEGER NOT NULL, " +
                        "observedAt INTEGER NOT NULL, details TEXT, invalidatedAt INTEGER, " +
                        "PRIMARY KEY(country, currency, bundleId), " +
                        "FOREIGN KEY(bundleId) REFERENCES wishlist_bundle_identities(bundleId) ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_wishlist_bundle_quotes_bundleId ON wishlist_bundle_quotes(bundleId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS wishlist_bundle_discovery (" +
                        "appId INTEGER NOT NULL, country TEXT NOT NULL, currency TEXT NOT NULL, " +
                        "checkedAt INTEGER, retryAt INTEGER, bundleIds TEXT NOT NULL, " +
                        "retainedBundleIds TEXT NOT NULL, gameOffer TEXT, PRIMARY KEY(appId, country, currency), " +
                        "FOREIGN KEY(appId) REFERENCES wishlist_items(appId) ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_wishlist_bundle_discovery_country_currency " +
                        "ON wishlist_bundle_discovery(country, currency)",
                )
            }
        }

        /** Adds the table for optional game tags. It stays empty until the player picks a source. */
        val MIGRATION_62_63 = object : Migration(62, 63) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_tag_cache` (" +
                        "`source` TEXT NOT NULL, `appId` INTEGER NOT NULL, `answerJson` TEXT, " +
                        "`answeredAt` INTEGER, `declinedAt` INTEGER, `askAgainAt` INTEGER, " +
                        "PRIMARY KEY(`source`, `appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_game_tag_cache_appId` ON `game_tag_cache` (`appId`)")
            }
        }

        /** Marks the games that a restore left for Jev to look up. */
        val MIGRATION_63_64 = object : Migration(63, 64) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `game_tag_cache` ADD COLUMN `isOnHold` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_53_54 = object : Migration(53, 54) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN accountGeneration INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN executionId TEXT")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN executionStartedAt INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN achievementProcessed INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN achievementTotal INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN achievementSkipped INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN achievementFailed INTEGER")
                db.execSQL("ALTER TABLE library_poll_commits ADD COLUMN achievementUpdated INTEGER")
            }
        }

        val MIGRATION_51_52 = object : Migration(51, 52) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `progress_alerts` (`eventKey` TEXT NOT NULL, `account` TEXT NOT NULL, `generation` INTEGER NOT NULL, `category` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `appId` INTEGER, `title` TEXT NOT NULL, `text` TEXT NOT NULL, `state` TEXT NOT NULL, `sharedFallbackPending` INTEGER NOT NULL, PRIMARY KEY(`eventKey`))")
            }
        }

        /**
         * v1 → v2: additive only — create the `hltb_data` cache table. No existing data is
         * altered or backfilled (add-hltb-integration).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hltb_data` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`hltbId` INTEGER, " +
                        "`mainStoryMinutes` INTEGER, " +
                        "`mainExtraMinutes` INTEGER, " +
                        "`completionistMinutes` INTEGER, " +
                        "`allStylesMinutes` INTEGER, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "`matchStatus` TEXT NOT NULL, " +
                        "`candidatesJson` TEXT, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
            }
        }

        /**
         * v2 → v3: additive only — create the `achievements` table. No existing data is
         * altered or backfilled (add-steam-achievements).
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `achievements` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`apiName` TEXT NOT NULL, " +
                        "`displayName` TEXT, " +
                        "`iconUrl` TEXT, " +
                        "`unlocked` INTEGER NOT NULL, " +
                        "`unlockedAt` INTEGER, " +
                        "`globalPercent` REAL, " +
                        "`snapshotPercent` REAL, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`, `apiName`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
            }
        }

        /**
         * v3 → v4: additive only — add the opt-in playtime-backfill columns. `games` gains a
         * frozen historical-playtime offset and `player_profile` gains the one-time "imported"
         * flag. Both default to the current (no-backfill) behavior, so existing installs are
         * unchanged until the user opts in (add-playtime-backfill).
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `games` ADD COLUMN `backfillMinutes` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `player_profile` " +
                        "ADD COLUMN `playtimeBackfilled` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v4 → v5: additive only — `player_profile` gains the Steam identity columns backing the
         * profile header. Both nullable with no backfill, so existing installs render the
         * fallback presentation until the next sync populates them (add-steam-profile-header).
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `player_profile` ADD COLUMN `personaName` TEXT")
                db.execSQL("ALTER TABLE `player_profile` ADD COLUMN `avatarUrl` TEXT")
            }
        }

        /**
         * v5 → v6: additive only — index `sessions(appId, startAt, endAt)` for the backup/restore
         * merge engine's natural-key lookup (add-backup-restore). No existing data is altered.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sessions_appId_startAt_endAt` " +
                        "ON `sessions` (`appId`, `startAt`, `endAt`)",
                )
            }
        }

        /**
         * v6 → v7: additive only — `achievements` gains the schema's description and hidden flag
         * (enhance-game-detail). Deliberately not backfilled: populating descriptions eagerly would
         * cost one `GetSchemaForGame` call per owned game with achievements, so existing rows keep
         * a null `description` until their game's next natural fetch. `hidden` defaults to 0, the
         * correct assumption for achievements already visible to the player.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `achievements` ADD COLUMN `description` TEXT")
                db.execSQL(
                    "ALTER TABLE `achievements` ADD COLUMN `hidden` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sync_runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `trigger` TEXT NOT NULL, `requestCount` INTEGER NOT NULL, `requestMillis` INTEGER NOT NULL, `gamesExamined` INTEGER NOT NULL, `gamesUpdated` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `errorMessage` TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_runs_startedAt` ON `sync_runs` (`startedAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `request_breakdowns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `runId` INTEGER NOT NULL, `endpoint` TEXT NOT NULL, `status` INTEGER, `requestCount` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, FOREIGN KEY(`runId`) REFERENCES `sync_runs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_request_breakdowns_runId` ON `request_breakdowns` (`runId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `presence_decisions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `trigger` TEXT NOT NULL, `outcome` TEXT NOT NULL, `appId` INTEGER, `retainedPriorState` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_presence_decisions_at` ON `presence_decisions` (`at`)")
            }
        }

        /**
         * v8 → v9: additive only — create the `collections` and `collection_members` tables
         * (add-custom-collections). No existing table is altered; `isGoal`, `targetMinutes`,
         * and all existing columns are untouched. A fresh install and an upgrade both start with
         * zero collections, so Home renders its empty state until the user creates one.
         *
         * `mode`/`sort` are stored as their enum names (TEXT). The members FK to `collections`
         * with CASCADE drops memberships when a collection is deleted; there is deliberately no
         * FK to `games` (soft app-id reference).
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`sort` TEXT NOT NULL, " +
                        "`targetDate` TEXT, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collection_members` (" +
                        "`collectionId` INTEGER NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`orderIndex` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`collectionId`, `appId`), " +
                        "FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_collection_members_collectionId` " +
                        "ON `collection_members` (`collectionId`)",
                )
            }
        }

        /**
         * v9 → v10: additive only — add an optional accent to collections and a manual done flag
         * to collection_members (refine-collections-ui). No existing data is altered or backfilled:
         * null accent = default styling, 0 done = not done.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `collections` ADD COLUMN `accent` TEXT")
                db.execSQL(
                    "ALTER TABLE `collection_members` ADD COLUMN `done` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /** v10 -> v11: add the selected HLTB basis used for deadline planning. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `collections` ADD COLUMN `timeBasis` TEXT NOT NULL DEFAULT 'COMPLETIONIST'",
                )
            }
        }

        /**
         * v11 -> v12: add the independently refreshed Steam Store genre cache. Existing games
         * deliberately receive no rows, keeping their genres unknown until background enrichment.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_genre_cache` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`genresJson` TEXT NOT NULL, " +
                        "`checkedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
            }
        }

        /**
         * v12 -> v13: add optional collection descriptions and explicit collection display order.
         * Existing rows are seeded in the same `createdAt ASC, id ASC` order used before v13 so
         * the first ordered listing is unchanged for existing installs.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `collections` ADD COLUMN `description` TEXT")
                db.execSQL(
                    "ALTER TABLE `collections` ADD COLUMN `displayOrder` INTEGER NOT NULL DEFAULT 0",
                )

                db.query("SELECT `id` FROM `collections` ORDER BY `createdAt` ASC, `id` ASC").use { cursor ->
                    var displayOrder = 0
                    while (cursor.moveToNext()) {
                        db.execSQL(
                            "UPDATE `collections` SET `displayOrder` = ? WHERE `id` = ?",
                            arrayOf(displayOrder, cursor.getLong(0)),
                        )
                        displayOrder++
                    }
                }
            }
        }

        /**
         * v13 -> v14: tiered achievement refresh.
         *
         * - `sync_runs` gains `hotCount`, `warmCount`, `coldCount`, `neverCount` so tier distribution
         *   is observable per run (task 1.2). Defaults to 0; existing runs have no tier data.
         * - `game_achievement_sync` is the new per-game metadata table keyed by `appId`, holding
         *   per-data-kind freshness timestamps and whether the game has achievements (task 2.1).
         *   Existing rows are not backfilled: a missing row means "no stored achievement data",
         *   which tier selection already treats as eligible.
         * - Existing synthetic `NO_ACHIEVEMENTS_MARKER` rows in `achievements` are translated into
         *   `game_achievement_sync` rows with `hasAchievements = 0` and then deleted (task 2.3).
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `hotCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `warmCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `coldCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `neverCount` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_achievement_sync` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`playerStateFetchedAt` INTEGER, " +
                        "`schemaFetchedAt` INTEGER, " +
                        "`hasAchievements` INTEGER, " +
                        "`checkedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_game_achievement_sync_appId` " +
                        "ON `game_achievement_sync` (`appId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_game_achievement_sync_playerStateFetchedAt` " +
                        "ON `game_achievement_sync` (`playerStateFetchedAt`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_game_achievement_sync_schemaFetchedAt` " +
                        "ON `game_achievement_sync` (`schemaFetchedAt`)",
                )
                // Translate the old "no achievements" sentinel rows into metadata rows.
                db.execSQL(
                    "INSERT OR REPLACE INTO `game_achievement_sync` " +
                        "(`appId`, `playerStateFetchedAt`, `schemaFetchedAt`, `hasAchievements`, `checkedAt`) " +
                        "SELECT `appId`, `fetchedAt`, NULL, 0, `fetchedAt` " +
                        "FROM `achievements` WHERE `apiName` = '__no_achievements__'",
                )
                db.execSQL(
                    "DELETE FROM `achievements` WHERE `apiName` = '__no_achievements__'",
                )
            }
        }

        /** v14 -> v15: record derived-rule provenance and retain retired achievements as tombstones. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `player_profile` " +
                        "ADD COLUMN `gamificationConfigVersion` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE `achievements` ADD COLUMN `retired` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v15 -> v16: track whether a backup merge's raw data has committed without its follow-up
         * gamification recompute having completed yet (auditfix-backup-integrity). Defaults to
         * false; existing installs have no merge in flight, so this is a pure no-op on upgrade.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `player_profile` " +
                        "ADD COLUMN `pendingImportRecompute` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v16 -> v17: make HLTB a standalone title cache. Completion estimates belong to a
         * game title rather than to the current account's ownership, so deleting `games` must not
         * cascade and discard them during an account reset or an ordinary library removal.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hltb_data_new` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`hltbId` INTEGER, " +
                        "`mainStoryMinutes` INTEGER, " +
                        "`mainExtraMinutes` INTEGER, " +
                        "`completionistMinutes` INTEGER, " +
                        "`allStylesMinutes` INTEGER, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "`matchStatus` TEXT NOT NULL, " +
                        "`candidatesJson` TEXT, " +
                        "PRIMARY KEY(`appId`))",
                )
                db.execSQL(
                    "INSERT INTO `hltb_data_new` " +
                        "(`appId`, `hltbId`, `mainStoryMinutes`, `mainExtraMinutes`, " +
                        "`completionistMinutes`, `allStylesMinutes`, `fetchedAt`, " +
                        "`matchStatus`, `candidatesJson`) " +
                        "SELECT `appId`, `hltbId`, `mainStoryMinutes`, `mainExtraMinutes`, " +
                        "`completionistMinutes`, `allStylesMinutes`, `fetchedAt`, " +
                        "`matchStatus`, `candidatesJson` FROM `hltb_data`",
                )
                db.execSQL("DROP TABLE `hltb_data`")
                db.execSQL("ALTER TABLE `hltb_data_new` RENAME TO `hltb_data`")
            }
        }

        /**
         * v17 -> v18: repair `achievements.unlockedAt` rows written by versions before the
         * `AchievementMerge` fix that stored Steam's `unlocktime` (epoch seconds) directly instead
         * of converting to epoch millis (auditfix-account-identity review). No schema change —
         * this is a one-time data-only correction.
         *
         * A stored value is unambiguously second-scale, never a legitimate millis timestamp, if
         * it falls below [com.example.backlogium.data.backup.BackupValidator.EARLIEST_PLAUSIBLE_DATE]
         * (2003-01-01) expressed in millis: today's date in seconds is still three orders of
         * magnitude below that bound, and no correctly-converted millis value for an achievement
         * unlocked after Steam existed can be. Multiplying those rows by 1000 is therefore safe
         * and idempotent — a row already in millis is always >= the bound and untouched.
         */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `achievements` SET `unlockedAt` = `unlockedAt` * 1000 " +
                        "WHERE `unlockedAt` IS NOT NULL AND `unlockedAt` > 0 " +
                        "AND `unlockedAt` < $EARLIEST_PLAUSIBLE_UNLOCK_MILLIS",
                )
            }
        }

        /** v18 -> v19: retain request counts independently of the short raw-run retention. */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `request_totals` (" +
                        "`hourStart` INTEGER NOT NULL, " +
                        "`route` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`ok` INTEGER NOT NULL, " +
                        "`count` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`hourStart`, `route`, `status`))",
                )

                val totals = linkedMapOf<BackfillKey, Int>()
                db.query(
                    "SELECT r.`startedAt`, b.`endpoint`, b.`status`, b.`requestCount` " +
                        "FROM `sync_runs` r INNER JOIN `request_breakdowns` b ON r.`id` = b.`runId`",
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val route = requestRoute(cursor.getString(1)) ?: continue
                        val startedAt = cursor.getLong(0)
                        val hourStart = startedAt - Math.floorMod(startedAt, REQUEST_COUNTER_HOUR_MILLIS)
                        val status = if (cursor.isNull(2)) {
                            NETWORK_REQUEST_STATUS
                        } else {
                            cursor.getInt(2).toString()
                        }
                        val ok = !cursor.isNull(2) && cursor.getInt(2) in 200..299
                        val key = BackfillKey(hourStart, route, status, ok)
                        totals[key] = (totals[key] ?: 0) + cursor.getInt(3)
                    }
                }

                totals.forEach { (key, count) ->
                    db.execSQL(
                        "INSERT INTO `request_totals` " +
                            "(`hourStart`, `route`, `status`, `ok`, `count`) VALUES (?, ?, ?, ?, ?)",
                        arrayOf(key.hourStart, key.route, key.status, if (key.ok) 1 else 0, count),
                    )
                }
            }
        }

        /** v19 -> v20: durable, derived Steam CDN asset manifest and last-run summary. */
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `steam_asset_manifest` (`normalizedUrl` TEXT NOT NULL, `kind` TEXT NOT NULL, `relativePath` TEXT, `byteCount` INTEGER NOT NULL, `checksum` TEXT, `state` TEXT NOT NULL, `lastSuccessAt` INTEGER, `lastCheckedAt` INTEGER NOT NULL, PRIMARY KEY(`normalizedUrl`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `steam_asset_download_state` (`id` INTEGER NOT NULL, `mode` TEXT NOT NULL, `completedAt` INTEGER NOT NULL, `storedCount` INTEGER NOT NULL, `alreadyPresentCount` INTEGER NOT NULL, `unavailableCount` INTEGER NOT NULL, `failedCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        /**
         * v20 -> v21: record recency observations on the games schema. `games` gains
         * `firstSeenAt`, `lastPlayedAt`, and `returnedToPlayAt`, all nullable with no backfill.
         *
         * This must stay exactly the schema `master` already shipped at version 21: an install
         * that upgraded from a genuine `master` build is stamped version 21 with only these three
         * columns, and Room's identity check is content-based, not just the version number. Fold
         * anything else into a later migration instead of editing this one.
         */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `games` ADD COLUMN `firstSeenAt` INTEGER")
                db.execSQL("ALTER TABLE `games` ADD COLUMN `lastPlayedAt` INTEGER")
                db.execSQL("ALTER TABLE `games` ADD COLUMN `returnedToPlayAt` INTEGER")
            }
        }

        /**
         * v21 -> v22: family-shared games (add-family-shared-games).
         *
         * - `games` gains `source`, defaulting to `STEAM_OWNED`. A widening with no data movement:
         *   every existing row *is* an owned game, since the owned-games sync was until now the
         *   only path that could create one. Stored as the enum name, matching `Converters`.
         * - `excluded_shared_games` records app ids the player removed after admission, so a
         *   removal survives further play. Deliberately no foreign key to `games` — the row exists
         *   precisely because the game row does not — and `name` is carried so Settings can list a
         *   removal with nothing else left to read it from.
         *
         * `source` is added conditionally: an install that ran this branch before the v21/v22
         * split (a build between the family-shared feature landing and this fix) is *also*
         * stamped version 21, but its `games` table already has `source` — that earlier build's
         * `MIGRATION_20_21` put it there. An unconditional `ADD COLUMN` would fail on that shape
         * with a duplicate-column error, so this checks first rather than assuming master's
         * recency-only v21 is the only one that exists in the wild.
         */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!db.hasColumn("games", "source")) {
                    db.execSQL(
                        "ALTER TABLE `games` ADD COLUMN `source` TEXT NOT NULL " +
                            "DEFAULT 'STEAM_OWNED'",
                    )
                }
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `excluded_shared_games` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`excludedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
            }
        }

        /**
         * v22 -> v23: an optional store-region setting on `player_profile` (add-wishlist-section).
         *
         * Additive and deliberately unbackfilled. The public profile location in
         * `GetPlayerSummaries` is not the payment-derived Store Country, so NULL is the safe
         * default and the price request asserts no region until an explicit setting exists.
         */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `player_profile` ADD COLUMN `storeRegion` TEXT")
            }
        }

        /**
         * v23 -> v24: the wishlist's own two tables (add-wishlist-section).
         *
         * Neither carries a foreign key to `games`, and that is the point rather than an
         * oversight: a wishlisted app id is one the player does not own, so there is no parent row
         * to reference. Keeping wants out of `games` keeps them out of every library count, XP
         * denominator, completion figure, and analytic without any of those queries having to
         * learn to exclude them.
         *
         * `wishlist_price_observations` is append-only — one row per app per observation — because
         * price history is cheap to start accumulating now and impossible to reconstruct later.
         */
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wishlist_items` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`artworkUrl` TEXT NOT NULL, " +
                        "`priority` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "`lastSeenAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wishlist_price_observations` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`observedAt` INTEGER NOT NULL, " +
                        "`currency` TEXT, " +
                        "`finalMinorUnits` INTEGER, " +
                        "`initialMinorUnits` INTEGER, " +
                        "`discountPercent` INTEGER, " +
                        "`formatted` TEXT, " +
                        "`listFormatted` TEXT)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_wishlist_price_observations_appId_observedAt` " +
                        "ON `wishlist_price_observations` (`appId`, `observedAt`)",
                )
            }
        }

        /** v24 -> v25: persist the last successful wishlist membership read. */
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `player_profile` ADD COLUMN " +
                        "`lastSuccessfulWishlistReadAt` INTEGER",
                )
            }
        }

        /** v25 -> v26: record whether each HLTB correspondence is dataset, automatic, or manual. */
        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `hltb_data` ADD COLUMN " +
                        "`origin` TEXT NOT NULL DEFAULT 'AUTOMATIC'",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hltb_dataset_state` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`schemaVersion` INTEGER NOT NULL, " +
                        "`datasetVersion` INTEGER NOT NULL, " +
                        "`gatheredAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hltb_dataset_mappings` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`hltbId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_hltb_dataset_mappings_hltbId` " +
                        "ON `hltb_dataset_mappings` (`hltbId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hltb_dataset_lengths` (" +
                        "`hltbId` INTEGER NOT NULL, " +
                        "`mainStoryMinutes` INTEGER, " +
                        "`mainExtraMinutes` INTEGER, " +
                        "`completionistMinutes` INTEGER, " +
                        "`allStylesMinutes` INTEGER, " +
                        "PRIMARY KEY(`hltbId`))",
                )
            }
        }

        /**
         * v26 -> v27: a family-shared game's own freely-editable hours-played estimate, additive
         * with tracked time. Independent of `backfillMinutes` — see `Game.manualSharedMinutes`'s
         * doc for why it cannot share that column (add-shared-game-playtime-and-filter).
         */
        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `games` ADD COLUMN `manualSharedMinutes` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v27 -> v28: a per-run count of session boundaries clamped for a backward clock movement
         * (auditfix-session-ledger-integrity, #115) — the existing tier-count pattern
         * (`hotCount`/`warmCount`/...), scoped to this new cause, so a clamp is recorded through
         * app-diagnostics rather than discarded silently.
         */
        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `clockRollbackCount` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v28 -> v29: `player_profile.totalXp` widens from Int to Long in Kotlin
         * (auditfix-session-ledger-integrity, #114) so XP accumulation cannot silently wrap. No
         * `ALTER` for that column itself: SQLite's INTEGER affinity already stores up to 64 bits
         * regardless of the Kotlin-declared width, so every existing 32-bit-range value is
         * already a valid 64-bit one, and Room's exported schema is unchanged (`totalXp` and an
         * already-`Long` column like `lastSyncAt` both export as plain `INTEGER`).
         *
         * What this migration does add is `pendingXpIntegrityCorrection`, set for every row whose
         * `totalXp` is `0` right now — indistinguishable at the SQL level from an actual overflow
         * victim, so every such row is treated as one. The next completed recompute consumes and
         * clears it (`PlayerProfileDao.updateGamification`), declaring
         * [com.example.backlogium.domain.RecomputeSource.XP_INTEGRITY_CORRECTION] so a large
         * upward correction reseeds the delivery baseline instead of firing a cascade of level-up
         * events for progress earned long ago (design.md Decision 3). A device already at `0`
         * because it is simply new pays no cost: its first-ever recompute already seeds rather
         * than emits, flag or not.
         */
        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `player_profile` ADD COLUMN " +
                        "`pendingXpIntegrityCorrection` INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "UPDATE `player_profile` SET `pendingXpIntegrityCorrection` = 1 " +
                        "WHERE `totalXp` = 0",
                )
            }
        }

        /** v29 -> v30: preserve the originating worker trigger while recording retry attempts. */
        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sync_runs` ADD COLUMN `attempt` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v30 -> v31: additive only — create the `hidden_games` table (add-hidden-games). No
         * existing row is altered: an upgrade starts with nothing hidden, which is the previous
         * behaviour exactly. Deliberately no foreign key to `games`, so a hide outlives a game
         * temporarily leaving the library and is never cascade-deleted by an ownership change.
         */
        val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hidden_games` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`hiddenAt` INTEGER NOT NULL, " +
                        "`fromBulkAction` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
            }
        }

        /**
         * v31 -> v32: additive only — `game_genre_cache` gains the app's store `type`
         * (add-hidden-games). Deliberately not backfilled: the value arrives with each game's next
         * natural store-enrichment pass, and a null type means *unknown*, which the non-game review
         * treats as "not offered" rather than guessing either way.
         */
        val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `game_genre_cache` ADD COLUMN `appType` TEXT")
            }
        }

        /**
         * v32 -> v33: additive only — `game_genre_cache` gains the same `appdetails` response's
         * participation categories, and the independent `steam_review_cache` table is created
         * (add-gap-plan-suggestions).
         *
         * Existing genre rows are deliberately **left with a null `categoriesJson` and an
         * untouched `checkedAt`**. Null is the honest value: those rows were written by a build
         * that never asked for categories, so they carry unknown categories rather than "this app
         * advertises none", and only the latter may be read as single-player.
         *
         * Resetting `checkedAt` to force a refetch was rejected — it would discard genre freshness
         * that is still perfectly valid. Instead `GameGenreCacheDao.eligibleAppIds` treats a null
         * category payload as work to do regardless of freshness, so these rows are picked up by
         * the next enrichment batch rather than waiting out as much as 30 more days with the
         * multiplayer path inert on exactly the installs that have the most data.
         *
         * `steam_review_cache` starts empty, which is the correct state: no row means "never
         * checked", never "no reviews".
         */
        val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `game_genre_cache` ADD COLUMN `categoriesJson` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `steam_review_cache` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`description` TEXT, " +
                        "`positive` INTEGER, " +
                        "`negative` INTEGER, " +
                        "`total` INTEGER, " +
                        "`available` INTEGER NOT NULL, " +
                        "`checkedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
            }
        }

        /** v33 -> v34: retain refused review attempts without presenting them as unavailable. */
        val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `steam_review_cache` ADD COLUMN `declinedAt` INTEGER")
            }
        }

        /**
         * v34 -> v35: cool down refused category checks and distinguish review facts from markers.
         * The default preserves every old definitive row; v34 refusal rows are identified by their
         * non-null `declinedAt` and corrected to factless markers after the new column is added.
         */
        val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `game_genre_cache` ADD COLUMN `categoriesDeclinedAt` INTEGER")
                db.execSQL(
                    "ALTER TABLE `steam_review_cache` " +
                        "ADD COLUMN `hasFact` INTEGER NOT NULL DEFAULT 1",
                )
                db.execSQL(
                    "UPDATE `steam_review_cache` SET `hasFact` = 0 " +
                        "WHERE `declinedAt` IS NOT NULL",
                )
            }

        }

        /** v35 -> v36: bounded cloud-reader audit records. */
        val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_read_records` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`at` INTEGER NOT NULL, " +
                        "`trigger` TEXT NOT NULL, " +
                        "`outcome` TEXT NOT NULL, " +
                        "`windowStart` INTEGER, " +
                        "`windowEnd` INTEGER, " +
                        "`observationCount` INTEGER NOT NULL, " +
                        "`nextPosition` TEXT)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cloud_read_records_at` " +
                        "ON `cloud_read_records` (`at`)",
                )
            }
        }
        /** v36 -> v37: legacy sessions have unknown, not absent, cloud contribution evidence. */
        val MIGRATION_36_37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `recoveredSharedPlay` TEXT")
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `timingInformedSteamPlay` TEXT")
            }
        }

        /** v37 -> v38: persist account-bound pending intervals and cross-page boundaries. */
        val MIGRATION_37_38 = object : Migration(37, 38) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_cloud_intervals` (" +
                        "`account` TEXT NOT NULL, `generation` INTEGER NOT NULL, " +
                        "`appId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, " +
                        "`ongoing` INTEGER NOT NULL, `coverage` TEXT NOT NULL, " +
                        "`observedUntil` INTEGER, `coverageLapseFrom` INTEGER, " +
                        "`coverageLapseRecoveredAt` INTEGER, `mayHaveStartedBefore` INTEGER NOT NULL, " +
                        "`gameName` TEXT, `windowStart` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`account`, `generation`, `appId`, `startAt`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_cloud_boundaries` (" +
                        "`account` TEXT NOT NULL, `generation` INTEGER NOT NULL, `at` INTEGER NOT NULL, " +
                        "`appId` INTEGER, `gameName` TEXT, `personastate` INTEGER, " +
                        "`previousLastObservedAt` INTEGER, `previousCoverageLapseFrom` INTEGER, " +
                        "`previousCoverageLapseRecoveredAt` INTEGER, `schemaVersion` INTEGER, " +
                        "PRIMARY KEY(`account`, `generation`))",
                )
            }
        }

        /** v38 -> v39: enforce one open session per game without constraining closed natural keys. */
        val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `openAppId` INTEGER")
                // Keep the most recently inserted row open if an older database already contains
                // duplicates; retain every row, closing only the stale open copies.
                db.execSQL(
                    "UPDATE `sessions` SET `open` = 0 WHERE `open` = 1 AND EXISTS (" +
                        "SELECT 1 FROM `sessions` AS `newer` " +
                        "WHERE `newer`.`appId` = `sessions`.`appId` " +
                        "AND `newer`.`open` = 1 AND `newer`.`id` > `sessions`.`id`)",
                )
                db.execSQL("UPDATE `sessions` SET `openAppId` = `appId` WHERE `open` = 1")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_sessions_openAppId` " +
                        "ON `sessions` (`openAppId`)",
                )
            }
        }

        /** v39 -> v40: durable, identity-bound historical cloud acquisition and apply journal. */
        val MIGRATION_39_40 = object : Migration(39, 40) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_historical_operations` (" +
                        "`operationId` TEXT NOT NULL, `account` TEXT NOT NULL, " +
                        "`readerGeneration` INTEGER NOT NULL, `endpointIdentity` TEXT NOT NULL, " +
                        "`selectedStartAt` INTEGER NOT NULL, `fromAt` INTEGER NOT NULL, " +
                        "`throughAt` INTEGER NOT NULL, `confirmedCutoffAt` INTEGER, " +
                        "`frozenCurrentObservedAt` INTEGER, `frozenCurrentAppId` INTEGER, " +
                        "`frozenCurrentGameName` TEXT, `frozenCurrentPersonastate` INTEGER, " +
                        "`frozenCurrentSince` INTEGER, `frozenCurrentCoverageLapseFrom` INTEGER, " +
                        "`frozenCurrentCoverageLapseRecoveredAt` INTEGER, " +
                        "`frozenCurrentSchemaVersion` INTEGER, `lastPositionAt` INTEGER, " +
                        "`pagesFetched` INTEGER NOT NULL, `transitionsFetched` INTEGER NOT NULL, " +
                        "`coveredStartAt` INTEGER, `coveredEndAt` INTEGER, " +
                        "`acquisitionComplete` INTEGER NOT NULL, `state` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`operationId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_cloud_historical_operations_account_readerGeneration_endpointIdentity_state` " +
                        "ON `cloud_historical_operations` (`account`, `readerGeneration`, `endpointIdentity`, `state`)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_cloud_historical_operations_operationId_account_readerGeneration_endpointIdentity` " +
                        "ON `cloud_historical_operations` (`operationId`, `account`, `readerGeneration`, `endpointIdentity`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_historical_intervals` (" +
                        "`operationId` TEXT NOT NULL, `account` TEXT NOT NULL, " +
                        "`readerGeneration` INTEGER NOT NULL, `endpointIdentity` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, " +
                        "`ongoing` INTEGER NOT NULL, `coverage` TEXT NOT NULL, " +
                        "`observedUntil` INTEGER, `coverageLapseFrom` INTEGER, " +
                        "`coverageLapseRecoveredAt` INTEGER, " +
                        "`mayHaveStartedBefore` INTEGER NOT NULL, `gameName` TEXT, " +
                        "`windowStart` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`operationId`, `appId`, `startAt`), " +
                        "FOREIGN KEY(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "REFERENCES `cloud_historical_operations`(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_cloud_historical_intervals_operationId_account_readerGeneration_endpointIdentity` " +
                        "ON `cloud_historical_intervals` (`operationId`, `account`, `readerGeneration`, `endpointIdentity`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_historical_boundaries` (" +
                        "`operationId` TEXT NOT NULL, `account` TEXT NOT NULL, " +
                        "`readerGeneration` INTEGER NOT NULL, `endpointIdentity` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `at` INTEGER NOT NULL, `appId` INTEGER, " +
                        "`gameName` TEXT, `personastate` INTEGER, `previousLastObservedAt` INTEGER, " +
                        "`previousCoverageLapseFrom` INTEGER, " +
                        "`previousCoverageLapseRecoveredAt` INTEGER, `schemaVersion` INTEGER, " +
                        "PRIMARY KEY(`operationId`, `kind`), " +
                        "FOREIGN KEY(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "REFERENCES `cloud_historical_operations`(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_cloud_historical_boundaries_operationId_account_readerGeneration_endpointIdentity` " +
                        "ON `cloud_historical_boundaries` (`operationId`, `account`, `readerGeneration`, `endpointIdentity`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_historical_journals` (" +
                        "`operationId` TEXT NOT NULL, `account` TEXT NOT NULL, " +
                        "`readerGeneration` INTEGER NOT NULL, `endpointIdentity` TEXT NOT NULL, " +
                        "`state` TEXT NOT NULL, `payloadVersion` INTEGER NOT NULL, `payloadJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`operationId`), " +
                        "FOREIGN KEY(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "REFERENCES `cloud_historical_operations`(`operationId`, `account`, `readerGeneration`, `endpointIdentity`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_cloud_historical_journals_operationId_account_readerGeneration_endpointIdentity` " +
                        "ON `cloud_historical_journals` (`operationId`, `account`, `readerGeneration`, `endpointIdentity`)",
                )
            }
        }

        /** v40 -> v41: retain the confirmed start-choice context for historical apply/receipt. */
        val MIGRATION_40_41 = object : Migration(40, 41) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `cloud_historical_operations` " +
                        "ADD COLUMN `startChoice` TEXT NOT NULL DEFAULT 'RECENT_31_DAYS'",
                )
                db.execSQL(
                    "ALTER TABLE `cloud_historical_operations` " +
                        "ADD COLUMN `zoneId` TEXT NOT NULL DEFAULT 'UTC'",
                )
            }
        }

        /** v41 -> v42: checkpoint shared-game historical ingest independently per page. */
        val MIGRATION_41_42 = object : Migration(41, 42) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `cloud_historical_operations` " +
                        "ADD COLUMN `lastIngestedPageNumber` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /**
         * v42 → v43: trustworthy observation state and funded contribution storage
         * (recover-missed-playtime, design.md Decisions 2-4, 6-8).
         *
         * Additive: eight new tables, no existing row altered. The only backfill is the honest
         * seeding of `game_recovery_state` from the pre-recovery detector baseline: for every
         * matching-account owned game the existing `lastPlaytime` is the quantity high-water (the
         * value the session differ already diffs beyond), `lastSyncedAt` is the last trustworthy
         * observation instant when one exists, and the historical zone/date are left NULL —
         * recorded as `UNKNOWN` rather than claiming the pre-recovery install ever captured a
         * timezone. A blank profile identity seeds nothing: the next successful owned read is a
         * genuine first baseline. Family-shared games are never seeded because they carry no owned
         * cumulative total.
         *
         * Unknown-time allocations, recipes, timed placements, local timing evidence and the
         * replacement journal start empty; they are only ever produced by the attribution
         * committer and the live observer.
         */
        val MIGRATION_42_43 = object : Migration(42, 43) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_recovery_state` (" +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`baselineEpoch` INTEGER NOT NULL, " +
                        "`highWaterMinutes` INTEGER NOT NULL, " +
                        "`lastObservationAt` INTEGER, " +
                        "`lastObservationDate` TEXT, " +
                        "`lastObservationZone` TEXT, " +
                        "`clockState` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`account`, `appId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playtime_daily_snapshots` (" +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`date` TEXT NOT NULL, " +
                        "`zone` TEXT NOT NULL, " +
                        "`absoluteMinutes` INTEGER NOT NULL, " +
                        "`observedAt` INTEGER NOT NULL, " +
                        "`classification` TEXT NOT NULL, " +
                        "PRIMARY KEY(`account`, `appId`, `date`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playtime_contributions` (" +
                        "`contributionId` TEXT NOT NULL, " +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`baselineEpoch` INTEGER NOT NULL, " +
                        "`fromMinutes` INTEGER NOT NULL, " +
                        "`toMinutes` INTEGER NOT NULL, " +
                        "`windowStartAt` INTEGER, " +
                        "`windowEndAt` INTEGER NOT NULL, " +
                        "`authorizedMinutes` INTEGER NOT NULL, " +
                        "`revision` INTEGER NOT NULL, " +
                        "`provenance` TEXT NOT NULL, " +
                        "`zone` TEXT, " +
                        "`observedZone` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`contributionId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_playtime_contributions_account_appId` " +
                        "ON `playtime_contributions` (`account`, `appId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recovery_timed_placements` (" +
                        "`placementId` TEXT NOT NULL, " +
                        "`contributionId` TEXT NOT NULL, " +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`revision` INTEGER NOT NULL, " +
                        "`sessionId` INTEGER, " +
                        "`minutes` INTEGER NOT NULL, " +
                        "`creditedDate` TEXT NOT NULL, " +
                        "`zone` TEXT NOT NULL, " +
                        "`evidenceIdentity` TEXT, " +
                        "`evidenceQuality` TEXT NOT NULL, " +
                        "`hiddenAtCredit` INTEGER NOT NULL, " +
                        "`goalAtCredit` INTEGER NOT NULL, " +
                        "`superseded` INTEGER NOT NULL, " +
                        "`protected` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`placementId`), " +
                        "FOREIGN KEY(`contributionId`) REFERENCES `playtime_contributions`(`contributionId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_timed_placements_contributionId` " +
                        "ON `recovery_timed_placements` (`contributionId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_timed_placements_account_appId` " +
                        "ON `recovery_timed_placements` (`account`, `appId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_timed_placements_sessionId` " +
                        "ON `recovery_timed_placements` (`sessionId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recovery_unknown_allocations` (" +
                        "`placementId` TEXT NOT NULL, " +
                        "`contributionId` TEXT NOT NULL, " +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`revision` INTEGER NOT NULL, " +
                        "`date` TEXT, " +
                        "`minutes` INTEGER NOT NULL, " +
                        "`method` TEXT NOT NULL, " +
                        "`zone` TEXT, " +
                        "`windowStartAt` INTEGER, " +
                        "`windowEndAt` INTEGER, " +
                        "`pendingDate` INTEGER NOT NULL, " +
                        "`hiddenAtCredit` INTEGER NOT NULL, " +
                        "`goalAtCredit` INTEGER NOT NULL, " +
                        "`superseded` INTEGER NOT NULL, " +
                        "`protected` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`placementId`), " +
                        "FOREIGN KEY(`contributionId`) REFERENCES `playtime_contributions`(`contributionId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_unknown_allocations_contributionId` " +
                        "ON `recovery_unknown_allocations` (`contributionId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_unknown_allocations_account_appId` " +
                        "ON `recovery_unknown_allocations` (`account`, `appId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_recovery_unknown_allocations_account_date` " +
                        "ON `recovery_unknown_allocations` (`account`, `date`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recovery_allocation_recipes` (" +
                        "`contributionId` TEXT NOT NULL, " +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`revision` INTEGER NOT NULL, " +
                        "`method` TEXT NOT NULL, " +
                        "`quotient` INTEGER, " +
                        "`remainderCount` INTEGER, " +
                        "`dateStart` TEXT, " +
                        "`dateEnd` TEXT, " +
                        "`eligibleCount` INTEGER NOT NULL, " +
                        "`zone` TEXT, " +
                        "`windowStartAt` INTEGER, " +
                        "`windowEndAt` INTEGER, " +
                        "`excludedDatesCsv` TEXT, " +
                        "`pending` INTEGER NOT NULL, " +
                        "`materializedMinutes` INTEGER NOT NULL, " +
                        "`materializedThroughDate` TEXT, " +
                        "`hiddenAtCredit` INTEGER NOT NULL, " +
                        "`goalAtCredit` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`contributionId`), " +
                        "FOREIGN KEY(`contributionId`) REFERENCES `playtime_contributions`(`contributionId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recovery_journal` (" +
                        "`operationId` TEXT NOT NULL, " +
                        "`contributionId` TEXT NOT NULL, " +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`priorRevision` INTEGER, " +
                        "`currentRevision` INTEGER NOT NULL, " +
                        "`affectedDatesCsv` TEXT NOT NULL, " +
                        "`replacedPlacementIdsCsv` TEXT, " +
                        "`replacedRecipeJson` TEXT, " +
                        "`derivedStatus` TEXT NOT NULL, " +
                        "`payloadJson` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`operationId`), " +
                        "FOREIGN KEY(`contributionId`) REFERENCES `playtime_contributions`(`contributionId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recovery_journal_contributionId` " +
                        "ON `recovery_journal` (`contributionId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recovery_journal_account_derivedStatus` " +
                        "ON `recovery_journal` (`account`, `derivedStatus`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recovery_local_evidence` (" +
                        "`account` TEXT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`generation` INTEGER NOT NULL, " +
                        "`firstSampleAt` INTEGER, " +
                        "`lastSuccessAt` INTEGER, " +
                        "`observedUntil` INTEGER, " +
                        "`continuityLossFrom` INTEGER, " +
                        "`continuityLossRecoveredAt` INTEGER, " +
                        "`windowStart` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`account`, `appId`, `generation`))",
                )
                // Seed matching-account owned high-water state honestly: zone/date stay unknown
                // rather than inventing a historical timezone. No lifetime total is imported —
                // `lastPlaytime` is the committing diff baseline, so the next reading only ever
                // recovers post-baseline minutes exactly as the previous differ would have.
                db.execSQL(
                    "INSERT INTO `game_recovery_state` " +
                        "(`account`, `appId`, `baselineEpoch`, `highWaterMinutes`, " +
                        "`lastObservationAt`, `lastObservationDate`, `lastObservationZone`, " +
                        "`clockState`, `updatedAt`) " +
                        "SELECT p.`steamId`, g.`appId`, 1, g.`lastPlaytime`, " +
                        "CASE WHEN g.`lastSyncedAt` > 0 THEN g.`lastSyncedAt` ELSE NULL END, " +
                        "NULL, NULL, 'UNKNOWN', g.`lastSyncedAt` " +
                        "FROM `games` g INNER JOIN `player_profile` p ON p.`id` = 0 " +
                        "WHERE p.`steamId` <> '' AND g.`source` = 'STEAM_OWNED' AND g.`lastPlaytime` >= 0",
                )
            }
        }

        /** Additive: never turn historical achievements into delivery events on upgrade. */
        val MIGRATION_43_44 = object : Migration(43, 44) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `achievement_watch_work` (" +
                        "`eventId` TEXT NOT NULL, `account` TEXT NOT NULL, `appId` INTEGER NOT NULL, " +
                        "`epoch` TEXT NOT NULL, `observedAt` INTEGER NOT NULL, " +
                        "`recomputeNeeded` INTEGER NOT NULL, `payload` TEXT, " +
                        "`deliveryState` TEXT NOT NULL, `epochClosed` INTEGER NOT NULL, PRIMARY KEY(`eventId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_achievement_watch_work_account_observedAt` " +
                        "ON `achievement_watch_work` (`account`, `observedAt`)",
                )
            }
        }

        val MIGRATION_44_45 = object : Migration(44, 45) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `achievement_catalogue` (" +
                    "`appId` INTEGER NOT NULL, `apiName` TEXT NOT NULL, `displayName` TEXT NOT NULL, " +
                    "`iconUrl` TEXT, `description` TEXT, `hidden` INTEGER NOT NULL, `globalPercent` REAL, " +
                    "PRIMARY KEY(`appId`, `apiName`), FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `achievement_catalogue_cache` (" +
                    "`appId` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`appId`), " +
                    "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("ALTER TABLE `achievement_watch_work` ADD COLUMN `recomputeSource` TEXT NOT NULL DEFAULT 'SYNC'")
            }
        }

        /** v45 -> v46: add app-owned favorites and cover preferences, independent of the games table. */
        val MIGRATION_45_46 = object : Migration(45, 46) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_preferences` (" +
                        "`appId` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, " +
                        "`artworkVariant` TEXT, PRIMARY KEY(`appId`))",
                )
            }
        }

        val MIGRATION_46_47 = object : Migration(46, 47) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `library_poll_commits` (" +
                        "`operationId` TEXT NOT NULL, `workId` TEXT NOT NULL, " +
                        "`steamId` TEXT NOT NULL, `committedAt` INTEGER NOT NULL, " +
                        "`gameCount` INTEGER NOT NULL, `finalized` INTEGER NOT NULL, PRIMARY KEY(`operationId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_library_poll_commits_steamId` " +
                        "ON `library_poll_commits` (`steamId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_library_poll_commits_workId_finalized` " +
                        "ON `library_poll_commits` (`workId`, `finalized`)",
                )
            }
        }

        val MIGRATION_47_48 = object : Migration(47, 48) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE player_profile ADD COLUMN historyImportRequestId TEXT")
                db.execSQL("ALTER TABLE player_profile ADD COLUMN historyImportGeneration INTEGER")
                db.execSQL("ALTER TABLE player_profile ADD COLUMN historyImportCaptured INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_48_49 = object : Migration(48, 49) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `achievement_admission_work` (" +
                        "`steamId` TEXT NOT NULL, `accountGeneration` INTEGER NOT NULL, " +
                        "`appId` INTEGER NOT NULL, `admittedAt` INTEGER NOT NULL, " +
                        "`attempts` INTEGER NOT NULL, `nextEligibleAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`steamId`, `accountGeneration`, `appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_achievement_admission_work_appId` " +
                        "ON `achievement_admission_work` (`appId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_achievement_admission_work_steamId_accountGeneration_nextEligibleAt_admittedAt` " +
                        "ON `achievement_admission_work` (`steamId`, `accountGeneration`, `nextEligibleAt`, `admittedAt`)",
                )
            }
        }

        val MIGRATION_49_50 = object : Migration(49, 50) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE achievement_admission_work ADD COLUMN cataloguePending INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE achievement_admission_work ADD COLUMN personalStatePending INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE achievement_admission_work ADD COLUMN globalPercentagesPending INTEGER NOT NULL DEFAULT 1")
            }
        }

        /** v50 → v51: track global achievement observations independently from player-state checks. */
        val MIGRATION_50_51 = object : Migration(50, 51) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `game_achievement_sync` ADD COLUMN `globalPercentagesFetchedAt` INTEGER")
            }
        }

        private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean {
            query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) == column) return true
                }
            }
            return false
        }

        private data class BackfillKey(
            val hourStart: Long,
            val route: String,
            val status: String,
            val ok: Boolean,
        )

        /**
         * 2003-01-01T00:00:00Z in epoch millis — mirrors
         * [com.example.backlogium.data.backup.BackupValidator.EARLIEST_PLAUSIBLE_DATE]. Kept as a
         * literal constant here (rather than importing that object) so this migration's behavior
         * never shifts if the validator's plausibility window is later tuned for an unrelated
         * reason.
         */
        private const val EARLIEST_PLAUSIBLE_UNLOCK_MILLIS = 1_041_379_200_000L
    }
}
