package com.example.backlogium.di

import com.example.backlogium.data.credentials.CloudCredentialsStore
import com.example.backlogium.data.credentials.EncryptedCredentialStore
import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.data.backup.BackupExportGateway
import com.example.backlogium.data.backup.ScheduledBackupGateway
import com.example.backlogium.data.backup.BackupRepository
import com.example.backlogium.data.backup.DatabaseTransactionScope
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.repo.CloudPendingEvidence
import com.example.backlogium.data.repo.RoomCloudPendingEvidence
import com.example.backlogium.data.repo.CloudHistoricalStore
import com.example.backlogium.data.repo.RoomCloudHistoricalStore
import com.example.backlogium.data.repo.AccountChangeCoordinator
import com.example.backlogium.data.repo.AccountChangeGateway
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsStateSource
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.OnboardingCredentialsGateway
import com.example.backlogium.data.repo.DataStoreProgressMarksStore
import com.example.backlogium.data.repo.AndroidSharedGameNotifier
import com.example.backlogium.data.repo.DataStoreSettingsRepository
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.GameNotificationTargetValidator
import com.example.backlogium.data.repo.GameNotificationTargets
import com.example.backlogium.data.repo.PresenceObserver
import com.example.backlogium.data.repo.PresenceSessionRecorder
import com.example.backlogium.data.repo.SessionEndOutbox
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.SharedGameNotifier
import com.example.backlogium.data.repo.CloudPresencePlacementReader
import com.example.backlogium.data.repo.RepositoryCloudPresencePlacementReader
import com.example.backlogium.domain.gapplan.CurrentPlayerCounts
import com.example.backlogium.domain.gapplan.GapPlanSeeds
import com.example.backlogium.data.updates.AndroidInstalledPackageInfoProvider
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.DataStoreAppUpdateRepository
import com.example.backlogium.data.updates.AndroidUpdateNotifier
import com.example.backlogium.data.updates.AppUpdateManager
import com.example.backlogium.data.updates.FileUpdateArtifactStore
import com.example.backlogium.data.updates.InstalledPackageInfoProvider
import com.example.backlogium.data.updates.InstalledReleaseHighlights
import com.example.backlogium.data.updates.InstalledReleaseRepository
import com.example.backlogium.data.updates.OkHttpUpdateDownloader
import com.example.backlogium.data.updates.PackageInstallerUpdateInstaller
import com.example.backlogium.data.updates.PackageUpdateVerifier
import com.example.backlogium.data.updates.UpdateArtifactStore
import com.example.backlogium.data.updates.UpdateDownloader
import com.example.backlogium.data.updates.UpdateInstaller
import com.example.backlogium.data.updates.UpdateNotifier
import com.example.backlogium.data.updates.UpdateDataStore
import com.example.backlogium.data.updates.UpdateManager
import com.example.backlogium.data.updates.UpdateStateStore
import com.example.backlogium.data.updates.UpdateVerifier
import com.example.backlogium.data.local.PostPlayGenerationStore
import com.example.backlogium.domain.PostPlayGenerations
import com.example.backlogium.domain.ProgressMarksStore
import com.example.backlogium.domain.SystemTimeProvider
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.work.setup.FirstRunSetupGateway
import com.example.backlogium.work.setup.SetupCoordinator
import com.example.backlogium.work.PostPlayWorkEnqueuer
import com.example.backlogium.work.WorkManagerPostPlayWorkEnqueuer
import com.example.backlogium.work.AchievementAdmissionWorkScheduler
import com.example.backlogium.work.WorkManagerAchievementAdmissionScheduler
import com.example.backlogium.work.CloudRoutineWorkCancellation
import com.example.backlogium.work.CloudRoutineWorkCanceller
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    abstract fun bindGameNotificationTargetValidator(impl: GameNotificationTargets): GameNotificationTargetValidator

    @Binds
    @Singleton
    abstract fun bindAchievementUnlockNotifier(impl: com.example.backlogium.data.achievement.AndroidAchievementUnlockNotifier):
        com.example.backlogium.data.achievement.AchievementUnlockNotifier

    @Binds
    @Singleton
    abstract fun bindAchievementWatch(impl: com.example.backlogium.data.achievement.AchievementWatchCoordinator):
        com.example.backlogium.data.achievement.AchievementWatchLifecycle

    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    @Binds
    @Singleton
    abstract fun bindCloudRoutineWorkCancellation(
        impl: CloudRoutineWorkCanceller,
    ): CloudRoutineWorkCancellation

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindCloudPresencePlacementReader(
        impl: RepositoryCloudPresencePlacementReader,
    ): CloudPresencePlacementReader

    @Binds
    @Singleton
    abstract fun bindCloudCredentialsStore(impl: EncryptedCredentialStore): CloudCredentialsStore

    @Binds
    @Singleton
    abstract fun bindJevKeyStore(impl: EncryptedCredentialStore): JevKeyStore

    @Binds
    @Singleton
    abstract fun bindSessionEndOutbox(impl: DataStoreSettingsRepository): SessionEndOutbox

    @Binds
    @Singleton
    abstract fun bindAppUpdateRepository(impl: DataStoreAppUpdateRepository): AppUpdateRepository

    @Binds
    @Singleton
    abstract fun bindAppUpdateManager(impl: UpdateManager): AppUpdateManager

    @Binds
    @Singleton
    abstract fun bindUpdateStateStore(impl: UpdateDataStore): UpdateStateStore

    @Binds
    @Singleton
    abstract fun bindInstalledReleaseHighlights(impl: InstalledReleaseRepository): InstalledReleaseHighlights

    @Binds
    @Singleton
    abstract fun bindInstalledPackageInfoProvider(
        impl: AndroidInstalledPackageInfoProvider,
    ): InstalledPackageInfoProvider

    @Binds
    @Singleton
    abstract fun bindUpdateArtifactStore(impl: FileUpdateArtifactStore): UpdateArtifactStore

    @Binds
    @Singleton
    abstract fun bindUpdateDownloader(impl: OkHttpUpdateDownloader): UpdateDownloader

    @Binds
    @Singleton
    abstract fun bindUpdateVerifier(impl: PackageUpdateVerifier): UpdateVerifier

    @Binds
    @Singleton
    abstract fun bindUpdateInstaller(impl: PackageInstallerUpdateInstaller): UpdateInstaller

    @Binds
    @Singleton
    abstract fun bindUpdateNotifier(impl: AndroidUpdateNotifier): UpdateNotifier

    @Binds
    @Singleton
    abstract fun bindProgressMarksStore(impl: DataStoreProgressMarksStore): ProgressMarksStore

    @Binds
    @Singleton
    abstract fun bindPostPlayGenerations(impl: PostPlayGenerationStore): PostPlayGenerations

    @Binds
    @Singleton
    abstract fun bindPostPlayWorkEnqueuer(
        impl: WorkManagerPostPlayWorkEnqueuer,
    ): PostPlayWorkEnqueuer

    @Binds
    @Singleton
    abstract fun bindAchievementAdmissionWorkScheduler(
        impl: WorkManagerAchievementAdmissionScheduler,
    ): AchievementAdmissionWorkScheduler

    @Binds
    @Singleton
    abstract fun bindCredentialsProvider(impl: CredentialsRepository): CredentialsProvider

    @Binds
    @Singleton
    abstract fun bindCredentialsStateSource(impl: CredentialsRepository): CredentialsStateSource

    @Binds
    @Singleton
    abstract fun bindOnboardingCredentialsGateway(
        impl: CredentialsRepository,
    ): OnboardingCredentialsGateway

    @Binds
    @Singleton
    abstract fun bindBackupExportGateway(impl: BackupRepository): BackupExportGateway

    @Binds
    abstract fun bindScheduledBackupGateway(impl: BackupRepository): ScheduledBackupGateway

    @Binds
    @Singleton
    abstract fun bindAccountChangeGateway(impl: AccountChangeCoordinator): AccountChangeGateway

    @Binds
    @Singleton
    abstract fun bindFirstRunSetupGateway(impl: SetupCoordinator): FirstRunSetupGateway

    @Binds
    @Singleton
    abstract fun bindDatabaseTransactionScope(impl: RoomDatabaseTransactionScope): DatabaseTransactionScope

    @Binds
    abstract fun bindCloudPendingEvidence(impl: RoomCloudPendingEvidence): CloudPendingEvidence

    @Binds
    @Singleton
    abstract fun bindCloudHistoricalStore(impl: RoomCloudHistoricalStore): CloudHistoricalStore

    @Binds
    @Singleton
    abstract fun bindPresenceObserver(impl: PresenceSessionRecorder): PresenceObserver

    @Binds
    @Singleton
    abstract fun bindSharedGameNotifier(impl: AndroidSharedGameNotifier): SharedGameNotifier

    companion object {
        /**
         * The gap-plan enrichment's only window onto the network, wired to the same non-persisted
         * lookup the game detail screen polls. The seam keeps that bounded request policy from
         * being able to reach anything else in the library, and lets its bounds be tested against
         * a stub that stalls or fails on demand (add-gap-plan-suggestions).
         */
        @Provides
        @Singleton
        fun provideCurrentPlayerCounts(repository: GameRepository): CurrentPlayerCounts =
            CurrentPlayerCounts(repository::currentPlayerCount)

        /**
         * Seeds for gap-plan generation. Nothing is persisted: a seed lives only as long as the
         * result it produced, which is what makes rebuilding a reroll rather than a replay
         * (add-gap-plan-suggestions).
         */
        @Provides
        @Singleton
        fun provideGapPlanSeeds(): GapPlanSeeds = GapPlanSeeds { Random.nextLong() }

        /**
         * Process-lifetime scope for shared repository flows. A [SupervisorJob] keeps one failing
         * flow from tearing down the others; nothing here is ever cancelled by design.
         */
        @Provides
        @Singleton
        @ApplicationScope
        fun provideApplicationScope(): CoroutineScope =
            CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
