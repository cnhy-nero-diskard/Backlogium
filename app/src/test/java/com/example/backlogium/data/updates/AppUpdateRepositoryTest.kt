package com.example.backlogium.data.updates

import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import com.example.backlogium.domain.TimeProvider

class AppUpdateRepositoryTest {
    @Test
    fun failedResponsesRecordOnlyAttemptTimeAndKeepExistingOffer() = runTest {
        listOf(
            IOException("offline"),
            HttpException(Response.error<GitHubReleaseDto>(429, "rate limited".toResponseBody())),
            HttpException(Response.error<GitHubReleaseDto>(500, "server error".toResponseBody())),
        ).forEach { failure ->
            val time = FakeTime(now = 5_000L)
            val existing = release("v1.8.0").toAvailableUpdate(1L)!!
            val store = FakeUpdateStateStore(
                AppUpdateState(
                    available = existing,
                    lastAttemptAtMillis = 1_000L,
                    lastCheckAtMillis = 1_000L,
                    lastCheckOutcome = UpdateCheckOutcome.AVAILABLE,
                    lastSeenTag = existing.tag,
                    declinedTag = null,
                ),
            )
            val api = FakeReleaseApi().apply { this.failure = failure }
            val repository = repository(api, store, time)

            val result = repository.check(force = true)

            assertTrue(result is UpdateCheckResult.Failed)
            assertEquals(time.now, store.state.first().lastAttemptAtMillis)
            assertEquals(1_000L, store.state.first().lastCheckAtMillis)
            assertEquals(UpdateCheckOutcome.AVAILABLE, store.state.first().lastCheckOutcome)
            assertEquals(existing, store.state.first().available)
            assertEquals(1, api.calls)
        }
    }

    @Test
    fun automaticCadenceSkipsRecentRunAndManualCheckBypassesIt() = runTest {
        val time = FakeTime(now = 100L * 60L * 60L * 1_000L)
        val store = FakeUpdateStateStore(
            AppUpdateState(lastAttemptAtMillis = time.now - 19L * 60L * 60L * 1_000L),
        )
        val api = FakeReleaseApi().apply { response = release("v0.0.1") }
        val repository = repository(api, store, time)

        assertTrue(repository.check(force = false) is UpdateCheckResult.SkippedRecent)
        assertEquals(0, api.calls)

        time.now += 2L * 60L * 60L * 1_000L
        assertTrue(repository.check(force = false) is UpdateCheckResult.NoUpdate)
        assertEquals(1, api.calls)
        assertEquals(time.now, store.state.first().lastCheckAtMillis)
        assertEquals(UpdateCheckOutcome.NO_UPDATE, store.state.first().lastCheckOutcome)

        time.now += 1L * 60L * 60L * 1_000L
        assertTrue(repository.check(force = true) is UpdateCheckResult.NoUpdate)
        assertEquals(2, api.calls)
        assertEquals(time.now, store.state.first().lastCheckAtMillis)
    }

    @Test
    fun overlappingImmediateAndDueChecksShareTheSameRequestAndRecentAttempt() = runTest {
        val time = FakeTime(now = 10_000L)
        val store = FakeUpdateStateStore()
        val api = FakeReleaseApi().apply {
            response = release("v1.8.0")
            catalogGate = CompletableDeferred()
        }
        val repository = repository(api, store, time)
        val startup = async { repository.check(force = true) }
        store.state.first { it.lastAttemptAtMillis == time.now }
        val manual = async { repository.check(force = true) }
        val worker = async { repository.check(force = false) }
        time.now += 1_000L
        launch { api.catalogGate!!.complete(Unit) }.join()

        val result = startup.await()
        assertTrue(result is UpdateCheckResult.Available)
        assertEquals(result, manual.await())
        assertEquals(result, worker.await())
        assertEquals(1, api.calls)
        assertEquals(10_000L, store.state.first().lastAttemptAtMillis)
        assertEquals(11_000L, store.state.first().lastCheckAtMillis)
        assertTrue(repository.check(force = false) is UpdateCheckResult.SkippedRecent)
        assertEquals(1, api.calls)
    }

    @Test
    fun offlineLaunchHidesAndClearsTheOfferMadeObsoleteByAnAndroidUpgrade() = runTest {
        val offer = release("v1.8.0").toAvailableUpdate(1L)!!
        val store = FakeUpdateStateStore(AppUpdateState(available = offer))
        val installed = FakeInstalledPackageInfoProvider(offer.versionCode)
        val api = FakeReleaseApi().apply { failure = IOException("offline") }
        val repository = repository(api, store, FakeTime(10_000L), installed = installed)

        assertEquals(null, repository.state.first().available)
        assertEquals(null, (repository.check(force = true) as UpdateCheckResult.Failed).update)
        assertEquals(null, store.state.first().available)
        assertEquals(null, store.state.first().lastCheckAtMillis)
        assertEquals(10_000L, store.state.first().lastAttemptAtMillis)
    }

    @Test
    fun declinedVersionRemainsAvailableWithoutAnotherNotification() = runTest {
        val time = FakeTime(now = 10_000L)
        val store = FakeUpdateStateStore()
        val api = FakeReleaseApi().apply { response = release("v1.8.0") }
        val notifier = RecordingNotifier()
        val repository = repository(api, store, time, notifier)

        val first = repository.check(force = true)
        repository.notifyAvailable("v1.8.0")
        repository.decline("v1.8.0")
        val second = repository.check(force = true)
        repository.notifyAvailable("v1.8.0")

        assertTrue(first is UpdateCheckResult.Available)
        assertTrue(second is UpdateCheckResult.Available)
        assertEquals(1, notifier.tags.size)
        assertEquals("v1.8.0", notifier.tags.single())
        assertEquals(first, second)
    }

    @Test
    fun foregroundClaimWinsTheSharedCheckAndRecordsDeliveryOnlyWhenPresented() = runTest {
        val api = FakeReleaseApi().apply {
            response = release("v1.8.0")
            catalogGate = CompletableDeferred()
        }
        val store = FakeUpdateStateStore()
        val notifier = RecordingNotifier()
        val repository = repository(api, store, FakeTime(10_000L), notifier)
        val startup = async { repository.checkForStartup() }
        store.state.first { it.lastAttemptAtMillis != null }
        val worker = launch {
            val result = repository.check(force = false) as UpdateCheckResult.Available
            repository.notifyAvailable(result.update.tag)
        }
        launch { api.catalogGate!!.complete(Unit) }.join()

        assertEquals("v1.8.0", startup.await())
        worker.join()
        assertEquals(1, api.calls)
        assertTrue(notifier.tags.isEmpty())
        assertTrue(store.state.first().announcedTags.isEmpty())

        repository.previewPresented("v1.8.0")
        assertEquals(setOf("v1.8.0"), store.state.first().announcedTags)
        assertEquals(null, repository.checkForStartup())
        repository.notifyAvailable("v1.8.0")
        assertTrue(notifier.tags.isEmpty())
    }

    @Test
    fun notificationDenialLeavesTheOfferAndOnlySuccessfulDeliverySuppressesItAcrossRestarts() = runTest {
        val api = FakeReleaseApi().apply { response = release("v1.8.0") }
        val store = FakeUpdateStateStore()
        val notifier = RecordingNotifier().apply { allowed = false }
        val repository = repository(api, store, FakeTime(10_000L), notifier)

        repository.check(force = true)
        repository.notifyAvailable("v1.8.0")
        assertEquals("v1.8.0", store.state.first().available?.tag)
        assertTrue(store.state.first().announcedTags.isEmpty())

        notifier.allowed = true
        val restarted = repository(api, store, FakeTime(20_000L), notifier)
        restarted.notifyAvailable("v1.8.0")
        restarted.notifyAvailable("v1.8.0")
        assertEquals(listOf("v1.8.0"), notifier.tags)
        restarted.decline("v1.8.0")
        api.response = release("v1.9.0")
        restarted.check(force = true)
        restarted.notifyAvailable("v1.9.0")
        assertEquals(listOf("v1.8.0", "v1.9.0"), notifier.tags)
    }

    @Test
    fun validStructuredNotesEnhanceAnOtherwiseOfferableUpdate() = runTest {
        val api = FakeReleaseApi().apply {
            response = release("v1.8.0", includeStructuredNotes = true)
            notesResponse = Response.success(notesJson().toResponseBody())
        }
        val store = FakeUpdateStateStore()

        val result = repository(api, store, FakeTime(10_000L)).check(force = true)

        val update = (result as UpdateCheckResult.Available).update
        assertEquals("A readable update.", update.structuredNotes?.firstUserFacingItem())
        assertEquals(update, store.state.first().available)
    }

    @Test
    fun malformedOrOversizedStructuredNotesKeepTheLegacyOffer() = runTest {
        listOf(
            "not json".toResponseBody(),
            "x".repeat(ReleaseNotesContract.MAX_DOWNLOAD_BYTES + 1).toResponseBody(),
        ).forEach { notes ->
            val api = FakeReleaseApi().apply {
                response = release("v1.8.0", includeStructuredNotes = true)
                notesResponse = Response.success(notes)
            }

            val result = repository(api, FakeUpdateStateStore(), FakeTime(10_000L)).check(force = true)

            val update = (result as UpdateCheckResult.Available).update
            assertEquals(null, update.structuredNotes)
            assertEquals("Release notes", update.releaseNotes)
        }
    }

    @Test
    fun newerDatasetPublicationDoesNotMaskNewestEligibleAppRelease() = runTest {
        val api = FakeReleaseApi().apply {
            responses = listOf(
                GitHubReleaseDto(tagName = "hltb-dataset-v20"),
                release("v1.8.0"),
                release("v1.7.0"),
            )
        }

        val result = repository(api, FakeUpdateStateStore(), FakeTime(10_000L))
            .check(force = true)

        assertTrue(result is UpdateCheckResult.Available)
        assertEquals("v1.8.0", (result as UpdateCheckResult.Available).update.tag)
        assertEquals(1, api.calls)
    }

    @Test
    fun oneHundredDatasetPublicationsDoNotHideAppReleaseOnSecondPage() = runTest {
        val api = FakeReleaseApi().apply {
            responses = List(100) { index ->
                GitHubReleaseDto(tagName = "hltb-dataset-v${index + 1}")
            } + release("v1.8.0")
        }

        val result = repository(api, FakeUpdateStateStore(), FakeTime(10_000L))
            .check(force = true)

        assertTrue(result is UpdateCheckResult.Available)
        assertEquals("v1.8.0", (result as UpdateCheckResult.Available).update.tag)
        assertEquals(2, api.calls)
    }

    @Test
    fun historySpansPagesAndKeepsTheLastConfirmedRowsWhenPaginationFails() = runTest {
        val api = FakeReleaseApi().apply {
            responses = listOf(release("v1.10.0"), release("v1.9.0").copy(assets = emptyList())) +
                List(98) { GitHubReleaseDto(tagName = "hltb-dataset-v${it + 1}") } +
                listOf(release("v1.9.0"), release("v1.8.0"))
        }
        val store = FakeUpdateStateStore()
        val repository = repository(api, store, FakeTime(10_000))
        val confirmed = (repository.check(force = true) as UpdateCheckResult.Available).update
        assertEquals(listOf("v1.10.0", "v1.9.0", "v1.8.0"), confirmed.history.map { it.tag })
        assertEquals(ReleaseChange.MINOR, confirmed.history.first().change)
        assertTrue(confirmed.historyComplete)

        api.failOnPage = 2
        val failed = repository.check(force = true) as UpdateCheckResult.Failed
        assertEquals(confirmed.copy(historyComplete = false), failed.update)
        assertEquals(failed.update, repository.state.first().available)

        api.failOnPage = null
        repository.loadHistory(confirmed.tag, retry = true)
        assertEquals(confirmed, repository.state.first().available)
    }

    @Test
    fun historicalNotesShowLoadingAndCanRetryAMissingAsset() = runTest {
        val api = FakeReleaseApi().apply {
            responses = listOf(release("v1.9.0"), release("v1.8.0", includeStructuredNotes = true).copy(body = null))
        }
        val store = FakeUpdateStateStore()
        val repository = repository(api, store, FakeTime(10_000))
        val confirmed = (repository.check(force = true) as UpdateCheckResult.Available).update
        assertEquals(0, api.notesCalls)
        val paused = CompletableDeferred<Unit>()
        api.notesGate = paused
        val load = launch { repository.loadHistory(confirmed.tag) }
        val loading = repository.state.first { it.loadingHistoryTag == confirmed.tag }
        assertEquals(confirmed, loading.available)
        paused.complete(Unit)
        load.join()
        val missing = repository.state.first().available!!.history.last()
        assertEquals("", missing.legacyNotes)
        assertEquals(null, missing.structuredNotes)
        assertTrue(missing.notesRetryable)

        api.notesResponse = Response.success(notesJson().toResponseBody())
        repository.loadHistory(confirmed.tag, retry = true)
        val ready = repository.state.first()
        assertEquals(null, ready.loadingHistoryTag)
        assertEquals("A readable update.", ready.available?.history?.last()?.structuredNotes?.firstUserFacingItem())
        assertFalse(ready.available!!.history.last().notesRetryable)
    }

    @Test
    fun datasetOnlyReleaseListDoesNotOfferAnAppUpdate() = runTest {
        val store = FakeUpdateStateStore()
        val api = FakeReleaseApi().apply {
            responses = listOf(GitHubReleaseDto(tagName = "hltb-dataset-v20"))
        }

        val result = repository(api, store, FakeTime(10_000L)).check(force = true)

        assertTrue(result is UpdateCheckResult.NoUpdate)
        assertEquals(NoUpdateReason.INVALID_RELEASE, (result as UpdateCheckResult.NoUpdate).reason)
        assertEquals(null, store.state.first().available)
        assertEquals(null, store.state.first().lastSeenTag)
        assertEquals(1, api.calls)
    }

    private fun TestScope.repository(
        api: FakeReleaseApi,
        store: FakeUpdateStateStore,
        time: FakeTime,
        notifier: RecordingNotifier = RecordingNotifier(),
        installed: FakeInstalledPackageInfoProvider = FakeInstalledPackageInfoProvider(1L),
    ) = DataStoreAppUpdateRepository(
        api = api,
        dataStore = store,
        installedPackage = installed,
        notifier = notifier,
        artifactStore = FakeArtifactStore(),
        time = time,
        scope = backgroundScope,
    )

    private fun release(tag: String, includeStructuredNotes: Boolean = false) = GitHubReleaseDto(
        tagName = tag,
        name = "Backlogium $tag",
        body = "Release notes",
        assets = buildList {
            add(GitHubReleaseAssetDto("app-release.apk", "https://example.test/app.apk", 10L))
            add(GitHubReleaseAssetDto("app-release.apk.sha256", "https://example.test/app.sha256", 64L))
            if (includeStructuredNotes) {
                add(
                    GitHubReleaseAssetDto(
                        "Backlogium-${tag.removePrefix("v")}-release-notes.json",
                        "https://example.test/notes.json",
                        512L,
                    ),
                )
            }
        },
    )

    private inner class FakeReleaseApi : GitHubReleaseApi {
        var calls = 0
        var response: GitHubReleaseDto = release("v1.0.0")
        var responses: List<GitHubReleaseDto>? = null
        var failure: Throwable? = null
        var failOnPage: Int? = null
        var notesGate: CompletableDeferred<Unit>? = null
        var catalogGate: CompletableDeferred<Unit>? = null
        var notesCalls = 0
        var notesResponse: Response<okhttp3.ResponseBody> = Response.success("".toResponseBody())

        override suspend fun releaseByTag(tag: String): GitHubReleaseDto = error("unused")

        override suspend fun releases(perPage: Int, page: Int): List<GitHubReleaseDto> {
            calls++
            catalogGate?.await()
            failure?.let { throw it }
            if (page == failOnPage) throw IOException("Page unavailable")
            return (responses ?: listOf(response))
                .drop((page - 1) * perPage)
                .take(perPage)
        }

        override suspend fun structuredNotes(url: String): Response<okhttp3.ResponseBody> {
            notesCalls++
            notesGate?.await()
            return notesResponse
        }
    }

    private fun notesJson() = """
        {
          "schema_version": 1,
          "tag": "v1.8.0",
          "sections": [
            {"key":"features","title":"Features","items":["A readable update."]},
            {"key":"fixes","title":"Fixes","items":[]},
            {"key":"performance","title":"Performance","items":[]},
            {"key":"maintenance","title":"Maintenance","items":[]}
          ],
          "technical_details": [],
          "full_changelog_url": null
        }
    """.trimIndent()

    private class FakeUpdateStateStore(initial: AppUpdateState = AppUpdateState()) : UpdateStateStore {
        private val stateFlow = MutableStateFlow(initial)
        override val state: Flow<AppUpdateState> = stateFlow

        override suspend fun recordAttempt(atMillis: Long) {
            stateFlow.value = stateFlow.value.copy(lastAttemptAtMillis = atMillis)
        }

        override suspend fun recordCheck(atMillis: Long, seenTag: String?, available: AvailableUpdate?) {
            stateFlow.value = stateFlow.value.copy(
                lastCheckAtMillis = atMillis,
                lastCheckOutcome = if (available == null) UpdateCheckOutcome.NO_UPDATE else UpdateCheckOutcome.AVAILABLE,
                lastSeenTag = seenTag,
                available = available,
            )
        }

        override suspend fun updateAvailable(tag: String, transform: (AvailableUpdate) -> AvailableUpdate) {
            val current = stateFlow.value.available?.takeIf { it.tag == tag } ?: return
            stateFlow.value = stateFlow.value.copy(available = transform(current))
        }

        override suspend fun setDeclinedTag(tag: String) {
            stateFlow.value = stateFlow.value.copy(declinedTag = tag, declinedTags = stateFlow.value.declinedTags + tag)
        }

        override suspend fun recordAnnouncement(tag: String) {
            stateFlow.value = stateFlow.value.copy(announcedTags = stateFlow.value.announcedTags + tag)
        }

        override suspend fun clearAvailableThrough(versionCode: Long) {
            if (stateFlow.value.available?.versionCode?.let { it <= versionCode } == true) {
                stateFlow.value = stateFlow.value.copy(available = null)
            }
        }

        override suspend fun markInstallStarted(update: AvailableUpdate, sessionId: Int) {
            stateFlow.value = stateFlow.value.copy(
                installStatus = UpdateInstallStatus.Started(update.tag),
                installSessionId = sessionId,
            )
        }

        override suspend fun markInstallPending(tag: String) {
            stateFlow.value = stateFlow.value.copy(
                installStatus = UpdateInstallStatus.AwaitingUserAction(tag),
            )
        }

        override suspend fun markInstallFailed(tag: String, message: String) {
            stateFlow.value = stateFlow.value.copy(
                installStatus = UpdateInstallStatus.Failed(tag, message),
                installSessionId = null,
            )
        }

        override suspend fun clearInstallStatus(tag: String?) {
            stateFlow.value = stateFlow.value.copy(installStatus = UpdateInstallStatus.Idle, installSessionId = null)
        }
    }

    private class FakeInstalledPackageInfoProvider(private val versionCode: Long) :
        InstalledPackageInfoProvider {
        override fun installed() = InstalledPackageInfo("1.0.0", versionCode, setOf("signer"))
        override fun archiveSignerDigests(apk: File): Set<String>? = setOf("signer")
    }

    private class RecordingNotifier : UpdateNotifier {
        val tags = mutableListOf<String>()
        var allowed = true
        override fun notify(update: AvailableUpdate): Boolean {
            if (!allowed) return false
            tags += update.tag
            return true
        }
    }

    private class FakeArtifactStore : UpdateArtifactStore {
        override fun artifactFile(update: AvailableUpdate) = File(update.artifactFileName)
        override fun protect(update: AvailableUpdate) = Unit
        override fun sweep(keep: AvailableUpdate?, installingTag: String?) = Unit
        override fun delete(tag: String) = Unit
    }

    private class FakeTime(var now: Long) : TimeProvider {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.of(2026, 1, 1)
    }
}
