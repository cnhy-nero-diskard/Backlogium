package com.example.backlogium.di

import android.content.Context
import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.dao.AchievementDao
import com.example.backlogium.data.local.dao.AchievementAdmissionDao
import com.example.backlogium.data.local.dao.CollectionDao
import com.example.backlogium.data.local.dao.DailyProgressDao
import com.example.backlogium.data.local.dao.DiagnosticsDao
import com.example.backlogium.data.local.dao.CloudReadDao
import com.example.backlogium.data.local.dao.ExcludedSharedGameDao
import com.example.backlogium.data.local.dao.GameAchievementSyncDao
import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.local.dao.GamePreferenceDao
import com.example.backlogium.data.local.dao.GameGenreCacheDao
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.dao.HltbDatasetDao
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.PlaytimeRecoveryDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.dao.PendingCloudEvidenceDao
import com.example.backlogium.data.local.dao.CloudHistoricalDao
import com.example.backlogium.data.local.dao.SteamAssetDao
import com.example.backlogium.data.local.dao.SteamReviewCacheDao
import com.example.backlogium.data.local.dao.WishlistDao
import com.example.backlogium.data.local.dao.AchievementWatchDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BacklogiumDatabase =
        Room.databaseBuilder(context, BacklogiumDatabase::class.java, BacklogiumDatabase.NAME)
            .addCallback(com.example.backlogium.data.local.DeadlineEvidenceSchema)
            .addMigrations(
                BacklogiumDatabase.MIGRATION_1_2,
                BacklogiumDatabase.MIGRATION_2_3,
                BacklogiumDatabase.MIGRATION_3_4,
                BacklogiumDatabase.MIGRATION_4_5,
                BacklogiumDatabase.MIGRATION_5_6,
                BacklogiumDatabase.MIGRATION_6_7,
                BacklogiumDatabase.MIGRATION_7_8,
                BacklogiumDatabase.MIGRATION_8_9,
                BacklogiumDatabase.MIGRATION_9_10,
                BacklogiumDatabase.MIGRATION_10_11,
                BacklogiumDatabase.MIGRATION_11_12,
                BacklogiumDatabase.MIGRATION_12_13,
                BacklogiumDatabase.MIGRATION_13_14,
                BacklogiumDatabase.MIGRATION_14_15,
                BacklogiumDatabase.MIGRATION_15_16,
                BacklogiumDatabase.MIGRATION_16_17,
                BacklogiumDatabase.MIGRATION_17_18,
                BacklogiumDatabase.MIGRATION_18_19,
                BacklogiumDatabase.MIGRATION_19_20,
                BacklogiumDatabase.MIGRATION_20_21,
                BacklogiumDatabase.MIGRATION_21_22,
                BacklogiumDatabase.MIGRATION_22_23,
                BacklogiumDatabase.MIGRATION_23_24,
                BacklogiumDatabase.MIGRATION_24_25,
                BacklogiumDatabase.MIGRATION_25_26,
                BacklogiumDatabase.MIGRATION_26_27,
                BacklogiumDatabase.MIGRATION_27_28,
                BacklogiumDatabase.MIGRATION_28_29,
                BacklogiumDatabase.MIGRATION_29_30,
                BacklogiumDatabase.MIGRATION_30_31,
                BacklogiumDatabase.MIGRATION_31_32,
                BacklogiumDatabase.MIGRATION_32_33,
                BacklogiumDatabase.MIGRATION_33_34,
                BacklogiumDatabase.MIGRATION_34_35,
                BacklogiumDatabase.MIGRATION_35_36,
                BacklogiumDatabase.MIGRATION_36_37,
                BacklogiumDatabase.MIGRATION_37_38,
                BacklogiumDatabase.MIGRATION_38_39,
                BacklogiumDatabase.MIGRATION_39_40,
                BacklogiumDatabase.MIGRATION_40_41,
                BacklogiumDatabase.MIGRATION_41_42,
                BacklogiumDatabase.MIGRATION_42_43,
                BacklogiumDatabase.MIGRATION_43_44,
                BacklogiumDatabase.MIGRATION_44_45,
                BacklogiumDatabase.MIGRATION_45_46,
                BacklogiumDatabase.MIGRATION_46_47,
                BacklogiumDatabase.MIGRATION_47_48,
                BacklogiumDatabase.MIGRATION_48_49,
                BacklogiumDatabase.MIGRATION_49_50,
                BacklogiumDatabase.MIGRATION_50_51,
                BacklogiumDatabase.MIGRATION_51_52,
                BacklogiumDatabase.MIGRATION_52_53,
                BacklogiumDatabase.MIGRATION_53_54,
                BacklogiumDatabase.MIGRATION_54_55,
                BacklogiumDatabase.MIGRATION_55_56,
                BacklogiumDatabase.MIGRATION_56_57,
                BacklogiumDatabase.MIGRATION_57_58,
                BacklogiumDatabase.MIGRATION_58_59,
                BacklogiumDatabase.MIGRATION_59_60,
                BacklogiumDatabase.MIGRATION_60_61,
                BacklogiumDatabase.MIGRATION_61_62,
                BacklogiumDatabase.MIGRATION_62_63,
                BacklogiumDatabase.MIGRATION_63_64,
            )
            // Never silently replace a user's database when a branch has an unexpected schema
            // version. A real version bump must ship and register its migration; otherwise the
            // mismatch should surface so the app can use its explicit backup/restore path.
            .build()

    @Provides
    fun provideDeadlineArchiveDao(db: BacklogiumDatabase) = db.deadlineArchiveDao()

    @Provides
    fun provideLibraryPollCommitDao(db: BacklogiumDatabase) = db.libraryPollCommitDao()

    @Provides
    fun provideGameDao(db: BacklogiumDatabase): GameDao = db.gameDao()

    @Provides
    fun provideGamePreferenceDao(db: BacklogiumDatabase): GamePreferenceDao = db.gamePreferenceDao()

    @Provides
    fun provideGameGenreCacheDao(db: BacklogiumDatabase): GameGenreCacheDao = db.gameGenreCacheDao()

    @Provides
    fun provideGameTagCacheDao(db: BacklogiumDatabase): GameTagCacheDao = db.gameTagCacheDao()

    @Provides
    fun provideSessionDao(db: BacklogiumDatabase): SessionDao = db.sessionDao()

    @Provides
    fun provideDailyProgressDao(db: BacklogiumDatabase): DailyProgressDao = db.dailyProgressDao()

    @Provides
    fun providePlayerProfileDao(db: BacklogiumDatabase): PlayerProfileDao = db.playerProfileDao()

    @Provides
    fun provideHltbDataDao(db: BacklogiumDatabase): HltbDataDao = db.hltbDataDao()

    @Provides
    fun provideHltbDatasetDao(db: BacklogiumDatabase): HltbDatasetDao = db.hltbDatasetDao()

    @Provides
    fun provideAchievementWatchDao(db: BacklogiumDatabase): AchievementWatchDao = db.achievementWatchDao()

    @Provides
    fun provideAchievementAdmissionDao(db: BacklogiumDatabase): AchievementAdmissionDao = db.achievementAdmissionDao()

    @Provides
    fun provideAchievementDao(db: BacklogiumDatabase): AchievementDao = db.achievementDao()

    @Provides
    fun provideGameAchievementSyncDao(db: BacklogiumDatabase): GameAchievementSyncDao = db.gameAchievementSyncDao()

    @Provides
    fun provideDiagnosticsDao(db: BacklogiumDatabase): DiagnosticsDao = db.diagnosticsDao()

    @Provides
    fun provideCloudReadDao(db: BacklogiumDatabase): CloudReadDao = db.cloudReadDao()

    @Provides
    fun providePendingCloudEvidenceDao(db: BacklogiumDatabase): PendingCloudEvidenceDao =
        db.pendingCloudEvidenceDao()

    @Provides
    fun provideCloudHistoricalDao(db: BacklogiumDatabase): CloudHistoricalDao =
        db.cloudHistoricalDao()

    @Provides
    fun provideCollectionDao(db: BacklogiumDatabase): CollectionDao = db.collectionDao()

    @Provides
    fun provideSteamAssetDao(db: BacklogiumDatabase): SteamAssetDao = db.steamAssetDao()

    @Provides
    fun provideExcludedSharedGameDao(db: BacklogiumDatabase): ExcludedSharedGameDao =
        db.excludedSharedGameDao()

    @Provides
    fun provideWishlistDao(db: BacklogiumDatabase): WishlistDao = db.wishlistDao()

    @Provides
    fun provideWishlistBundleDao(db: BacklogiumDatabase) = db.wishlistBundleDao()

    @Provides
    fun provideHiddenGameDao(db: BacklogiumDatabase): HiddenGameDao = db.hiddenGameDao()

    @Provides
    fun provideSteamReviewCacheDao(db: BacklogiumDatabase): SteamReviewCacheDao =
        db.steamReviewCacheDao()

    @Provides
    fun providePlaytimeRecoveryDao(db: BacklogiumDatabase): PlaytimeRecoveryDao =
        db.playtimeRecoveryDao()
}
