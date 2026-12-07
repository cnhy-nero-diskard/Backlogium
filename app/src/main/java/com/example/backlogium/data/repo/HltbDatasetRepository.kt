package com.example.backlogium.data.repo

import com.example.backlogium.data.backup.DatabaseTransactionScope
import com.example.backlogium.data.hltb.HltbDataset
import com.example.backlogium.data.hltb.HltbDatasetArtifactStore
import com.example.backlogium.data.hltb.HltbDatasetCodec
import com.example.backlogium.data.hltb.HltbDatasetConnectivity
import com.example.backlogium.data.hltb.HltbDatasetEntry
import com.example.backlogium.data.hltb.HltbDatasetRelease
import com.example.backlogium.data.hltb.HltbDatasetUpdateStore
import com.example.backlogium.data.hltb.newestHltbDatasetRelease
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.dao.HltbDatasetDao
import com.example.backlogium.data.local.dao.HltbDatasetSnapshotRow
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDataOrigin
import com.example.backlogium.data.local.entity.HltbDatasetLength
import com.example.backlogium.data.local.entity.HltbDatasetMapping
import com.example.backlogium.data.local.entity.HltbDatasetState
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.updates.GitHubReleaseApi
import com.example.backlogium.data.updates.UpdateDownloader
import com.example.backlogium.data.updates.UpdateVerifier
import com.example.backlogium.data.updates.allReleases
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Dataset-only lookup seam used by [HltbRepository]'s cache -> dataset -> network order. */
fun interface HltbDatasetLookup {
    suspend fun find(appId: Long): HltbData?

    /** Full applied dataset decoded from local Room state; never performs network I/O. */
    suspend fun getAll(): List<HltbData> = emptyList()

    /** Observes the full applied dataset from local Room state; never performs network I/O. */
    fun observeAll(): Flow<List<HltbData>> = flowOf(emptyList())
}

data class AppliedHltbDataset(
    val schemaVersion: Int,
    val datasetVersion: Long,
    val gatheredAt: Long,
    val coveredAppIds: Set<Long>,
)

data class HltbDatasetCoverage(
    val appliedVersion: Long?,
    val gatheredAt: Long?,
    val coveredGameCount: Int,
)

sealed interface HltbDatasetProgress {
    data object Checking : HltbDatasetProgress
    data class Downloading(val bytesRead: Long, val totalBytes: Long?) : HltbDatasetProgress
    data object Verifying : HltbDatasetProgress
    data object Applying : HltbDatasetProgress
}

enum class HltbDatasetFailureStage {
    CHECK,
    DOWNLOAD,
    VERIFICATION,
    APPLICATION,
}

sealed interface HltbDatasetCheckResult {
    data class Applied(
        val dataset: AppliedHltbDataset,
        val gamesGainingLengths: Int,
    ) : HltbDatasetCheckResult

    data class UpToDate(val dataset: AppliedHltbDataset?) : HltbDatasetCheckResult

    data class Failed(
        val stage: HltbDatasetFailureStage,
        val message: String,
    ) : HltbDatasetCheckResult
}

sealed interface HltbDatasetAvailability {
    data class Available(val release: HltbDatasetRelease) : HltbDatasetAvailability
    data class NoUpdate(val appliedVersion: Long?) : HltbDatasetAvailability
    data class Failed(val failure: HltbDatasetCheckResult.Failed) : HltbDatasetAvailability
}

/** Metadata discovery and explicit, verified dataset application. */
@Singleton
class HltbDatasetRepository @Inject constructor(
    private val releaseApi: GitHubReleaseApi,
    private val downloader: UpdateDownloader,
    private val verifier: UpdateVerifier,
    private val artifacts: HltbDatasetArtifactStore,
    private val connectivity: HltbDatasetConnectivity,
    private val datasetDao: HltbDatasetDao,
    private val hltbDataDao: HltbDataDao,
    private val libraryCatalog: HltbLibraryCatalog,
    private val transaction: DatabaseTransactionScope,
    private val updates: HltbDatasetUpdateStore,
) : HltbDatasetLookup {
    private val checkMutex = Mutex()

    val appliedState: Flow<AppliedHltbDataset?> = datasetDao.observeSnapshot().map { rows ->
        rows.toAppliedState()
    }

    /** Coverage for the current library, without exposing dataset or library identifiers upward. */
    val coverage: Flow<HltbDatasetCoverage> = combine(
        appliedState,
        libraryCatalog.observeAppIds(),
    ) { applied, libraryAppIds ->
        HltbDatasetCoverage(
            appliedVersion = applied?.datasetVersion,
            gatheredAt = applied?.gatheredAt,
            coveredGameCount = applied?.coveredAppIds?.count { it in libraryAppIds } ?: 0,
        )
    }

    override fun observeAll(): Flow<List<HltbData>> = datasetDao.observeAllRows()

    override suspend fun getAll(): List<HltbData> = datasetDao.getAllRows()

    override suspend fun find(appId: Long): HltbData? = datasetDao.getRow(appId)

    val dailyAvailabilityEnabled = updates.dailyEnabled

    val availableVersion: Flow<Long?> = combine(updates.state, appliedState) { saved, applied ->
        saved.offer?.version?.takeIf { it > (applied?.datasetVersion ?: 0L) }
    }

    suspend fun checkAvailability(): HltbDatasetAvailability = checkMutex.withLock { discoverAvailability() }

    suspend fun checkDailyAvailability(post: (Long) -> Boolean) {
        val result = checkMutex.withLock {
            if (!updates.dailyEnabled.first()) return
            discoverAvailability()
        }
        if (result is HltbDatasetAvailability.Available) announceIfAvailable(result.release.version, post)
    }

    internal suspend fun announceIfAvailable(version: Long, post: (Long) -> Boolean) = checkMutex.withLock {
        val state = updates.state.first()
        if (!state.dailyEnabled || state.offer?.version != version || version.toString() in state.announcedVersions) {
            return@withLock
        }
        val appliedVersion = datasetDao.getState()?.datasetVersion ?: 0L
        if (version > appliedVersion && post(version)) updates.markAnnounced(version)
    }

    suspend fun downloadAndApply(
        version: Long,
        onProgress: suspend (HltbDatasetProgress) -> Unit = {},
    ): HltbDatasetCheckResult = checkMutex.withLock {
        val release = updates.state.first().offer?.takeIf { it.version == version }
            ?: return@withLock HltbDatasetCheckResult.Failed(
                HltbDatasetFailureStage.CHECK,
                "Check again for an available dataset.",
            )
        applyOffer(release, onProgress)
    }

    suspend fun checkAndApply(
        onProgress: suspend (HltbDatasetProgress) -> Unit = {},
    ): HltbDatasetCheckResult = checkMutex.withLock {
        onProgress(HltbDatasetProgress.Checking)
        when (val availability = discoverAvailability()) {
            is HltbDatasetAvailability.Available -> applyOffer(availability.release, onProgress)
            is HltbDatasetAvailability.NoUpdate -> HltbDatasetCheckResult.UpToDate(datasetDao.getSnapshot().toAppliedState())
            is HltbDatasetAvailability.Failed -> availability.failure
        }
    }

    private suspend fun discoverAvailability(): HltbDatasetAvailability {
        if (!connectivity.isOnline()) {
            return HltbDatasetAvailability.Failed(HltbDatasetCheckResult.Failed(
                HltbDatasetFailureStage.CHECK,
                "Dataset check requires a validated internet connection.",
            ))
        }
        val release = try {
            releaseApi.allReleases().newestHltbDatasetRelease()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return HltbDatasetAvailability.Failed(failure.asResult(HltbDatasetFailureStage.CHECK, "Dataset check failed"))
        }
        val appliedVersion = datasetDao.getState()?.datasetVersion
        val offer = release?.takeIf { it.version > (appliedVersion ?: 0L) }
        if (offer != null && offer.declaredSize > MAX_DATASET_BYTES) {
            return HltbDatasetAvailability.Failed(HltbDatasetCheckResult.Failed(
                HltbDatasetFailureStage.VERIFICATION,
                "Dataset exceeds the supported size.",
            ))
        }
        updates.saveOffer(offer)
        return if (offer != null) HltbDatasetAvailability.Available(offer)
        else HltbDatasetAvailability.NoUpdate(appliedVersion)
    }

    private suspend fun applyOffer(
        release: HltbDatasetRelease,
        onProgress: suspend (HltbDatasetProgress) -> Unit,
    ): HltbDatasetCheckResult {
        val current = datasetDao.getState()
        if (current != null && release.version <= current.datasetVersion) {
            return HltbDatasetCheckResult.UpToDate(datasetDao.getSnapshot().toAppliedState())
        }

        artifacts.clearStaging()
        val staging = artifacts.stagingFile()
        try {
            try {
                downloader.download(release.datasetUrl, staging) { bytesRead, totalBytes ->
                    onProgress(HltbDatasetProgress.Downloading(bytesRead, totalBytes))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return failure.asResult(HltbDatasetFailureStage.DOWNLOAD, "Dataset download failed")
            }

            onProgress(HltbDatasetProgress.Verifying)
            if (staging.length() > MAX_DATASET_BYTES) {
                return HltbDatasetCheckResult.Failed(
                    HltbDatasetFailureStage.VERIFICATION,
                    "Dataset exceeds the supported size.",
                )
            }
            val checksum = try {
                downloader.fetchText(release.checksumUrl)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return failure.asResult(
                    HltbDatasetFailureStage.VERIFICATION,
                    "Dataset checksum download failed",
                )
            }
            val digestMatches = try {
                verifier.hasMatchingDigest(staging, checksum)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return failure.asResult(HltbDatasetFailureStage.VERIFICATION, "Dataset verification failed")
            }
            if (!digestMatches) {
                return HltbDatasetCheckResult.Failed(
                    HltbDatasetFailureStage.VERIFICATION,
                    "Dataset checksum did not match.",
                )
            }

            val payload = try {
                staging.readUtf8()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return failure.asResult(HltbDatasetFailureStage.VERIFICATION, "Dataset could not be read")
            }
            val dataset = try {
                HltbDatasetCodec.decode(payload)
            } catch (failure: Exception) {
                return failure.asResult(HltbDatasetFailureStage.VERIFICATION, "Dataset format is invalid")
            }
            if (dataset.datasetVersion != release.version) {
                return HltbDatasetCheckResult.Failed(
                    HltbDatasetFailureStage.VERIFICATION,
                    "Dataset version does not match ${release.tag}.",
                )
            }

            onProgress(HltbDatasetProgress.Applying)
            val summary = try {
                applyVerified(dataset)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                return failure.asResult(HltbDatasetFailureStage.APPLICATION, "Dataset application failed")
            }
            return HltbDatasetCheckResult.Applied(
                dataset = dataset.toAppliedState(),
                gamesGainingLengths = summary.gamesGainingLengths,
            )
        } finally {
            artifacts.clearStaging()
        }
    }

    private suspend fun applyVerified(dataset: HltbDataset): HltbDatasetApplySummary = transaction.runDeadlineEvidence {
        val existingRows = hltbDataDao.getAll()
        val existingByAppId = existingRows.associateBy(HltbData::appId)
        val libraryAppIds = libraryCatalog.appIds()
        val applicableAppIds = libraryAppIds + existingByAppId.keys
        val manualByAppId = existingRows
            .filter { it.origin == HltbDataOrigin.MANUAL }
            .associateBy(HltbData::appId)

        val datasetRows = dataset.mappings.mapNotNull { (appId, _) ->
            if (appId !in applicableAppIds || appId in manualByAppId) {
                null
            } else {
                dataset.entryFor(appId)?.toHltbData()
            }
        }
        val refreshedManualRows = manualByAppId.values.mapNotNull { manual ->
            val hltbId = manual.hltbId ?: return@mapNotNull null
            val lengths = dataset.lengths[hltbId] ?: return@mapNotNull null
            manual.copy(
                mainStoryMinutes = lengths.mainStoryMinutes,
                mainExtraMinutes = lengths.mainExtraMinutes,
                completionistMinutes = lengths.completionistMinutes,
                allStylesMinutes = lengths.allStylesMinutes,
                fetchedAt = dataset.gatheredAt,
                matchStatus = HltbMatchStatus.RESOLVED,
                candidatesJson = null,
            )
        }

        hltbDataDao.deleteDatasetRows()
        val appliedRows = datasetRows + refreshedManualRows
        if (appliedRows.isNotEmpty()) hltbDataDao.upsertAll(appliedRows)
        datasetDao.deleteMappings()
        datasetDao.deleteLengths()
        datasetDao.upsertMappings(
            dataset.mappings.map { (appId, hltbId) ->
                HltbDatasetMapping(appId = appId, hltbId = hltbId)
            },
        )
        datasetDao.upsertLengths(
            dataset.lengths.map { (hltbId, lengths) ->
                HltbDatasetLength(
                    hltbId = hltbId,
                    mainStoryMinutes = lengths.mainStoryMinutes,
                    mainExtraMinutes = lengths.mainExtraMinutes,
                    completionistMinutes = lengths.completionistMinutes,
                    allStylesMinutes = lengths.allStylesMinutes,
                )
            },
        )
        datasetDao.upsert(
            HltbDatasetState(
                schemaVersion = dataset.schemaVersion,
                datasetVersion = dataset.datasetVersion,
                gatheredAt = dataset.gatheredAt,
            ),
        )

        val afterByAppId = existingRows
            .filterNot { it.origin == HltbDataOrigin.DATASET }
            .associateByTo(mutableMapOf(), HltbData::appId)
            .apply { appliedRows.forEach { put(it.appId, it) } }
        val gamesGainingLengths = libraryAppIds.count { appId ->
            !existingByAppId[appId].hasKnownLength() && afterByAppId[appId].hasKnownLength()
        }
        HltbDatasetApplySummary(gamesGainingLengths)
    }

    private fun List<HltbDatasetSnapshotRow>.toAppliedState(): AppliedHltbDataset? {
        val metadata = firstOrNull() ?: return null
        return AppliedHltbDataset(
            schemaVersion = metadata.schemaVersion,
            datasetVersion = metadata.datasetVersion,
            gatheredAt = metadata.gatheredAt,
            coveredAppIds = mapNotNullTo(linkedSetOf(), HltbDatasetSnapshotRow::appId),
        )
    }

    private fun HltbDataset.toAppliedState() = AppliedHltbDataset(
        schemaVersion = schemaVersion,
        datasetVersion = datasetVersion,
        gatheredAt = gatheredAt,
        coveredAppIds = mappings.keys,
    )

    private fun HltbDatasetEntry.toHltbData() = HltbData(
        appId = appId,
        hltbId = hltbId,
        mainStoryMinutes = lengths?.mainStoryMinutes,
        mainExtraMinutes = lengths?.mainExtraMinutes,
        completionistMinutes = lengths?.completionistMinutes,
        allStylesMinutes = lengths?.allStylesMinutes,
        fetchedAt = gatheredAt,
        matchStatus = HltbMatchStatus.RESOLVED,
        candidatesJson = null,
        origin = HltbDataOrigin.DATASET,
    )

    private suspend fun File.readUtf8(): String = withContext(Dispatchers.IO) {
        readText(Charsets.UTF_8)
    }

    private fun Exception.asResult(stage: HltbDatasetFailureStage, prefix: String) =
        HltbDatasetCheckResult.Failed(stage, message?.let { "$prefix: $it" } ?: prefix)

    private data class HltbDatasetApplySummary(val gamesGainingLengths: Int)

    private companion object {
        const val MAX_DATASET_BYTES = 16L * 1024 * 1024
    }
}

private fun HltbData?.hasKnownLength(): Boolean = this != null && (
    mainStoryMinutes != null || mainExtraMinutes != null ||
        completionistMinutes != null || allStylesMinutes != null
    )
