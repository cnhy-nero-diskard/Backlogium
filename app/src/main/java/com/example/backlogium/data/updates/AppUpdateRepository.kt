package com.example.backlogium.data.updates

import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.di.ApplicationScope
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import javax.inject.Inject
import javax.inject.Singleton

interface AppUpdateRepository {
    val state: Flow<AppUpdateState>

    suspend fun check(force: Boolean): UpdateCheckResult

    suspend fun checkForStartup(): String?

    suspend fun loadHistory(tag: String, retry: Boolean = false)

    suspend fun notifyAvailable(tag: String)

    suspend fun previewPresented(tag: String)

    fun releaseForegroundClaim(tag: String)

    suspend fun decline(tag: String)
}

@Singleton
class DataStoreAppUpdateRepository @Inject constructor(
    private val api: GitHubReleaseApi,
    private val dataStore: UpdateStateStore,
    private val installedPackage: InstalledPackageInfoProvider,
    private val notifier: UpdateNotifier,
    private val artifactStore: UpdateArtifactStore,
    private val time: TimeProvider,
    @ApplicationScope private val scope: CoroutineScope,
) : AppUpdateRepository {
    private val discoveryMutex = Mutex()
    private var discovery: Deferred<UpdateCheckResult>? = null
    private val announcementMutex = Mutex()
    private var startupInProgress = 0
    private val foregroundTag = MutableStateFlow<String?>(null)
    private val historyMutex = Mutex()
    private val loadingHistoryTag = MutableStateFlow<String?>(null)
    override val state: Flow<AppUpdateState> = combine(dataStore.state, loadingHistoryTag) { state, tag ->
        state.copy(available = eligibleOffer(state.available), loadingHistoryTag = tag)
    }

    override suspend fun check(force: Boolean): UpdateCheckResult {
        val request = discoveryMutex.withLock {
            discovery?.takeUnless { it.isCompleted }?.let { return@withLock it }
            val before = dataStore.state.first()
            val now = time.nowMillis()
            if (!UpdateCheckPolicy.shouldRun(before.lastAttemptAtMillis, now, force)) {
                return UpdateCheckResult.SkippedRecent(eligibleOffer(before.available))
            }
            scope.async { discover(before, now) }.also { discovery = it }
        }
        return request.await()
    }

    override suspend fun checkForStartup(): String? {
        announcementMutex.withLock { startupInProgress++ }
        try {
            val result = check(force = true) as? UpdateCheckResult.Available ?: return null
            val tag = result.update.tag
            return announcementMutex.withLock {
                if (!state.first().canAnnounce(tag) || foregroundTag.value == tag) return@withLock null
                foregroundTag.value = tag
                tag
            }
        } finally {
            withContext(NonCancellable) { announcementMutex.withLock { startupInProgress-- } }
        }
    }

    private suspend fun discover(saved: AppUpdateState, now: Long): UpdateCheckResult {
        dataStore.recordAttempt(now)
        val installed = try {
            installedPackage.installed()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            return UpdateCheckResult.Failed(failure)
        }
        dataStore.clearAvailableThrough(installed.versionCode)
        val before = saved.available?.takeIf { it.versionCode > installed.versionCode }
        artifactStore.sweep(before, dataStore.state.first().installStatus.activeTag)

        return try {
            val catalog = api.allReleases().publishedAppReleases()
            val newest = catalog.firstOrNull()
            if (newest == null) {
                dataStore.recordCheck(
                    atMillis = now,
                    seenTag = null,
                    available = null,
                )
                artifactStore.sweep(null, dataStore.state.first().installStatus.activeTag)
                return UpdateCheckResult.NoUpdate(NoUpdateReason.INVALID_RELEASE)
            }
            val available = newest.release.toAvailableUpdate(installed.versionCode)?.let { offer ->
                val retained = before?.releaseHistory.orEmpty().associateBy { it.tag }
                val history = catalog.releaseHistory(installed.versionCode, offer.versionCode).map { row ->
                    val entry = row.withRetainedNotes(retained[row.tag])
                    if (row.tag == offer.tag) enrichWithStructuredNotes(entry) else entry
                }
                offer.withHistory(history).copy(historyComplete = true)
            }
            dataStore.recordCheck(
                atMillis = now,
                seenTag = newest.version.tag,
                available = available,
            )
            artifactStore.sweep(available, dataStore.state.first().installStatus.activeTag)
            if (available == null) {
                UpdateCheckResult.NoUpdate(
                    if (newest.version.versionCode <= installed.versionCode) NoUpdateReason.CURRENT_VERSION
                    else NoUpdateReason.MISSING_ASSET,
                )
            } else {
                UpdateCheckResult.Available(available)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            before?.let { offer ->
                dataStore.updateAvailable(offer.tag) { it.copy(historyComplete = false) }
            }
            UpdateCheckResult.Failed(failure, dataStore.state.first().available)
        }
    }

    override suspend fun notifyAvailable(tag: String) = announcementMutex.withLock {
        if (startupInProgress > 0 || foregroundTag.value == tag) return@withLock
        val current = state.first()
        if (current.canAnnounce(tag) && notifier.notify(requireNotNull(current.available))) {
            dataStore.recordAnnouncement(tag)
        }
    }

    override suspend fun previewPresented(tag: String) {
        announcementMutex.withLock {
            val current = state.first()
            if (current.available?.tag == tag && tag !in current.announcedTags) {
                dataStore.recordAnnouncement(tag)
            }
            releaseForegroundClaim(tag)
        }
    }

    override fun releaseForegroundClaim(tag: String) {
        foregroundTag.compareAndSet(tag, null)
    }

    override suspend fun loadHistory(tag: String, retry: Boolean) = historyMutex.withLock {
        val offer = dataStore.state.first().available?.takeIf { it.tag == tag } ?: return@withLock
        if (offer.releaseHistory.none { it.needsNotes(retry) } && !(retry && !offer.historyComplete)) {
            return@withLock
        }
        loadingHistoryTag.value = tag
        try {
            if (retry && !offer.historyComplete) check(force = true)
            val current = dataStore.state.first().available?.takeIf { it.tag == tag } ?: return@withLock
            val enriched = current.releaseHistory.map { row ->
                if (row.needsNotes(retry)) enrichWithStructuredNotes(row) else row
            }.associateBy { it.tag }
            dataStore.updateAvailable(tag) { latest ->
                latest.withHistory(latest.releaseHistory.map { row ->
                    val loaded = enriched[row.tag]?.takeIf { it.structuredNotesUrl == row.structuredNotesUrl }
                    if (loaded != null) row.copy(
                        structuredNotes = loaded.structuredNotes ?: row.structuredNotes,
                        notesRetryable = loaded.notesRetryable,
                    ) else row
                })
            }
        } finally {
            loadingHistoryTag.value = null
        }
    }

    override suspend fun decline(tag: String) {
        announcementMutex.withLock {
            dataStore.setDeclinedTag(tag)
            releaseForegroundClaim(tag)
            dataStore.clearInstallStatus(tag)
        }
    }

    private fun eligibleOffer(offer: AvailableUpdate?): AvailableUpdate? {
        if (offer == null) return null
        val installed = runCatching { installedPackage.installed() }.getOrNull() ?: return null
        return offer.takeIf { it.versionCode > installed.versionCode }
    }

    private suspend fun enrichWithStructuredNotes(entry: ReleaseHistoryEntry): ReleaseHistoryEntry {
        val url = entry.structuredNotesUrl ?: return entry
        val notes = try {
            val response = api.structuredNotes(url)
            if (response.isSuccessful) {
                response.body()?.let { readBounded(it) }?.let { parseStructuredReleaseNotes(it, entry.tag) }
            } else {
                response.errorBody()?.close()
                null
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
        return entry.copy(
            structuredNotes = notes ?: entry.structuredNotes,
            notesRetryable = notes == null,
        )
    }

    private suspend fun readBounded(body: ResponseBody): String? = withContext(Dispatchers.IO) {
        body.use { responseBody ->
            if (responseBody.contentLength() > ReleaseNotesContract.MAX_DOWNLOAD_BYTES) return@withContext null
            responseBody.byteStream().use { input ->
                val output = ByteArrayOutputStream(ReleaseNotesContract.MAX_DOWNLOAD_BYTES)
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    total += count
                    if (total > ReleaseNotesContract.MAX_DOWNLOAD_BYTES) return@withContext null
                    output.write(buffer, 0, count)
                }
                output.toByteArray().toString(StandardCharsets.UTF_8)
            }
        }
    }
}

private fun ReleaseHistoryEntry.needsNotes(retry: Boolean): Boolean =
    structuredNotesUrl != null && if (notesRetryable) retry else structuredNotes == null

private fun ReleaseHistoryEntry.withRetainedNotes(retained: ReleaseHistoryEntry?): ReleaseHistoryEntry =
    copy(
        legacyNotes = legacyNotes.ifBlank { retained?.legacyNotes.orEmpty() },
        structuredNotes = retained?.structuredNotes,
        notesRetryable = retained?.notesRetryable == true && structuredNotesUrl == retained.structuredNotesUrl,
    )

private fun AvailableUpdate.withHistory(entries: List<ReleaseHistoryEntry>): AvailableUpdate {
    val target = entries.first { it.tag == tag }
    return copy(
        releaseNotes = target.legacyNotes,
        structuredNotes = target.structuredNotes,
        history = entries,
    )
}
