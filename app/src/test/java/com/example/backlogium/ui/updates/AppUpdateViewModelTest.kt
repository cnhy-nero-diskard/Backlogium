package com.example.backlogium.ui.updates

import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import com.example.backlogium.data.updates.AppUpdateManager
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.data.updates.InstalledReleaseHighlights
import com.example.backlogium.data.updates.ReleaseHistoryEntry
import com.example.backlogium.data.updates.UpdateCheckResult
import com.example.backlogium.data.updates.UpdateInstallResult
import com.example.backlogium.data.updates.UpdateInstallStatus
import com.example.backlogium.data.updates.UpdateProgress
import java.io.Serializable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUpdateViewModelTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun whatsNewWaitsForOnboardingAndBlocksReviewUntilAcknowledgementPersists() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val offer = update()
            val state = MutableStateFlow(AppUpdateState(available = offer))
            val setup = MutableStateFlow(UpdateOnboardingState(configured = true, firstRunActive = true))
            val highlights = FakeHighlights("v1.7.0").apply { allowAcknowledgement = CompletableDeferred() }
            val viewModel = AppUpdateViewModel(FakeRepository(state), RecordingManager(state), highlights, SavedStateHandle())
            backgroundScope.launch { viewModel.uiState.collect() }
            viewModel.observeOnboarding(setup, eligible = true)
            advanceUntilIdle()
            assertEquals(false, viewModel.onboardingComplete.value)
            assertEquals(null, viewModel.whatsNew.value.tag)

            val review = UpdatePreviewRequest(offer.tag, openAbout = true)
            viewModel.requestPreview(review, eligible = true)
            setup.value = setup.value.copy(firstRunActive = false)
            advanceUntilIdle()
            assertEquals("v1.7.0", viewModel.whatsNew.value.tag)
            viewModel.presentPendingPreview(review)
            assertEquals(null, viewModel.previewTag.value)

            viewModel.acknowledgeWhatsNew()
            advanceUntilIdle()
            viewModel.presentPendingPreview(review)
            assertEquals(review, viewModel.pendingPreview.value)
            highlights.allowAcknowledgement!!.complete(Unit)
            advanceUntilIdle()
            assertEquals(null, viewModel.whatsNew.value.tag)
            viewModel.presentPendingPreview(review)
            assertEquals(offer.tag, viewModel.previewTag.value)
            assertEquals(null, viewModel.pendingPreview.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun staleNotificationKeepsTheCurrentOfferAndExplicitReviewStillReopensAfterLater() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val update = update()
            val state = MutableStateFlow(AppUpdateState(available = update))
            val repository = FakeRepository(state)
            val viewModel = AppUpdateViewModel(repository, RecordingManager(state), FakeHighlights(), SavedStateHandle())
            backgroundScope.launch { viewModel.uiState.collect() }
            advanceUntilIdle()

            val stale = UpdatePreviewRequest("v1.7.0", openAbout = true)
            viewModel.requestPreview(stale, eligible = true)
            assertEquals(stale, viewModel.pendingPreview.value)
            viewModel.presentPendingPreview(stale)
            assertEquals(null, viewModel.previewTag.value)
            assertEquals(update, viewModel.uiState.value.available)

            val legacyTap = UpdatePreviewRequest(null, openAbout = true)
            viewModel.requestPreview(legacyTap, eligible = true)
            viewModel.presentPendingPreview(legacyTap)
            assertEquals(update.tag, viewModel.previewTag.value)
            viewModel.dismissPreview()
            advanceUntilIdle()
            assertEquals(null, viewModel.previewTag.value)
            assertEquals(update.tag, state.value.declinedTag)

            val banner = UpdatePreviewRequest(update.tag, openAbout = true)
            viewModel.requestPreview(banner, eligible = true)
            viewModel.presentPendingPreview(banner)
            assertEquals(update.tag, viewModel.previewTag.value)
            viewModel.presentPendingPreview(banner)
            assertEquals(null, viewModel.pendingPreview.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun coldLaunchChecksImmediatelyOnlyOnceAndSkipsDevelopmentBuilds() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val state = MutableStateFlow(AppUpdateState())
            val repository = FakeRepository(state)
            val manager = RecordingManager(state)
            val viewModel = AppUpdateViewModel(repository, manager, FakeHighlights(), SavedStateHandle())
            viewModel.onColdLaunch()
            advanceUntilIdle()
            assertEquals(emptyList<Boolean>(), repository.checks)

            viewModel.onColdLaunch(eligible = true)
            viewModel.onColdLaunch(eligible = true)
            advanceUntilIdle()
            assertEquals(listOf(true), repository.checks)
            assertEquals(1, manager.reconciliations)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun persistedPackageInstallerFailureLeavesUpdateAvailableForRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val update = update()
            val state = MutableStateFlow(AppUpdateState(available = update))
            val repository = FakeRepository(state)
            val manager = RecordingManager(state)
            val viewModel = AppUpdateViewModel(repository, manager, FakeHighlights(), SavedStateHandle())
            val collector = backgroundScope.launch { viewModel.uiState.collect() }
            advanceUntilIdle()

            viewModel.startUpdate()
            advanceUntilIdle()
            assertEquals(UpdateOperation.Installing, viewModel.uiState.value.operation)

            val newer = update.copy(tag = "v1.9.0", versionName = "1.9.0", versionCode = 1_009_000L)
            state.value = state.value.copy(
                available = newer,
                installStatus = UpdateInstallStatus.AwaitingUserAction(update.tag),
                installSessionId = 42,
            )
            advanceUntilIdle()
            assertEquals(UpdateOperation.AwaitingConfirmation(update.tag, 42), viewModel.uiState.value.operation)
            assertEquals(update, viewModel.uiState.value.previewUpdate)
            assertEquals(newer, viewModel.uiState.value.available)

            state.value = state.value.copy(
                installStatus = UpdateInstallStatus.Failed(update.tag, "Installation canceled."),
            )
            advanceUntilIdle()
            assertEquals(
                UpdateOperation.Failed("Installation canceled."),
                viewModel.uiState.value.operation,
            )
            assertEquals(update, viewModel.uiState.value.previewUpdate)

            viewModel.startUpdate()
            advanceUntilIdle()
            assertEquals(2, manager.calls)
            assertEquals(listOf(update.tag, update.tag), manager.tags)
            assertEquals(UpdateOperation.Installing, viewModel.uiState.value.operation)

            collector.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun notificationPreviewSurvivesRecreationBeforeAndAfterAnnouncementUntilDismissed() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val offer = update()
            val state = MutableStateFlow(AppUpdateState(available = offer))
            val repository = FakeRepository(state)
            val manager = RecordingManager(state)
            val saved = SavedStateHandle()
            val request = UpdatePreviewRequest(offer.tag, openAbout = true)
            AppUpdateViewModel(repository, manager, FakeHighlights(), saved).requestPreview(request, eligible = true)

            val pendingState = saved.roundTrip()
            val pending = AppUpdateViewModel(repository, manager, FakeHighlights(), pendingState)
            backgroundScope.launch { pending.uiState.collect() }
            advanceUntilIdle()
            assertEquals(request, pending.pendingPreview.value)
            pending.presentPendingPreview(request)
            pending.previewPresented(offer.tag)
            advanceUntilIdle()
            assertEquals(setOf(offer.tag), state.value.announcedTags)

            val shownState = pendingState.roundTrip()
            val shown = AppUpdateViewModel(repository, manager, FakeHighlights(), shownState)
            backgroundScope.launch { shown.uiState.collect() }
            advanceUntilIdle()
            assertEquals(null, shown.pendingPreview.value)
            assertEquals(offer.tag, shown.previewTag.value)
            assertEquals(offer, shown.uiState.value.previewUpdate)
            shown.dismissPreview()
            advanceUntilIdle()

            val dismissed = AppUpdateViewModel(repository, manager, FakeHighlights(), shownState.roundTrip())
            dismissed.onColdLaunch(eligible = true)
            advanceUntilIdle()
            assertEquals(null, dismissed.pendingPreview.value)
            assertEquals(null, dismissed.previewTag.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun datasetNavigationSurvivesRecreationUntilItsDestinationIsReached() {
        val state = MutableStateFlow(AppUpdateState())
        val repository = FakeRepository(state)
        val manager = RecordingManager(state)
        val saved = SavedStateHandle()
        AppUpdateViewModel(repository, manager, FakeHighlights(), saved).requestDatasetSettings(12)

        val restored = saved.roundTrip()
        val viewModel = AppUpdateViewModel(repository, manager, FakeHighlights(), restored)
        assertEquals(12L, viewModel.pendingDatasetSettings.value)
        viewModel.finishDatasetNavigation(12)
        val consumed = AppUpdateViewModel(repository, manager, FakeHighlights(), restored.roundTrip())
        assertEquals(null, consumed.pendingDatasetSettings.value)
    }

    @Suppress("DEPRECATION")
    private fun SavedStateHandle.roundTrip(): SavedStateHandle {
        val bundle = Bundle()
        keys().forEach { key -> bundle.putSerializable(key, get<Serializable>(key)) }
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(bundle)
            parcel.setDataPosition(0)
            val restored = requireNotNull(parcel.readBundle(javaClass.classLoader))
            SavedStateHandle(restored.keySet().associateWith { restored.get(it) })
        } finally {
            parcel.recycle()
        }
    }

    private fun update() = AvailableUpdate(
        tag = "v1.8.0",
        versionName = "1.8.0",
        versionCode = 1_008_000L,
        releaseName = "Release",
        releaseNotes = "Notes",
        apkName = "app-release.apk",
        apkUrl = "https://example.test/app.apk",
        checksumUrl = "https://example.test/app.sha256",
    )

    private class FakeRepository(
        private val stateFlow: MutableStateFlow<AppUpdateState>,
    ) : AppUpdateRepository {
        override val state: Flow<AppUpdateState> = stateFlow
        val checks = mutableListOf<Boolean>()

        override suspend fun check(force: Boolean): UpdateCheckResult {
            checks += force
            return UpdateCheckResult.SkippedRecent(stateFlow.value.available)
        }

        override suspend fun checkForStartup(): String? = check(force = true).update?.tag
        override suspend fun loadHistory(tag: String, retry: Boolean) = Unit
        override suspend fun notifyAvailable(tag: String) = Unit
        override suspend fun previewPresented(tag: String) {
            stateFlow.value = stateFlow.value.copy(announcedTags = stateFlow.value.announcedTags + tag)
        }
        override fun releaseForegroundClaim(tag: String) = Unit

        override suspend fun decline(tag: String) {
            stateFlow.value = stateFlow.value.copy(installStatus = UpdateInstallStatus.Idle, declinedTag = tag)
        }
    }

    private class FakeHighlights(private var tag: String? = null) : InstalledReleaseHighlights {
        var allowAcknowledgement: CompletableDeferred<Unit>? = null
        override suspend fun pendingTag(hasPriorSetup: Boolean, onboardingComplete: Boolean) =
            tag.takeIf { onboardingComplete }
        override suspend fun notes(tag: String) = ReleaseHistoryEntry(tag, legacyNotes = "Offline notes")
        override suspend fun acknowledge(tag: String) {
            allowAcknowledgement?.await()
            if (this.tag == tag) this.tag = null
        }
    }

    private class RecordingManager(
        private val stateFlow: MutableStateFlow<AppUpdateState>,
    ) : AppUpdateManager {
        var calls = 0
        var reconciliations = 0
        val tags = mutableListOf<String>()

        override suspend fun reconcileInstall() {
            reconciliations++
        }

        override suspend fun cancelPendingInstall(tag: String, sessionId: Int): Boolean =
            error("No cancellation requested")

        override suspend fun downloadAndInstall(
            update: AvailableUpdate,
            onProgress: (UpdateProgress) -> Unit,
        ): UpdateInstallResult {
            calls++
            tags += update.tag
            stateFlow.value = stateFlow.value.copy(
                installStatus = UpdateInstallStatus.Started(update.tag),
            )
            return UpdateInstallResult.Started
        }
    }
}
