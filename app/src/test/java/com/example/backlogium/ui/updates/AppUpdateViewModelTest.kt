package com.example.backlogium.ui.updates

import com.example.backlogium.data.updates.AppUpdateManager
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.data.updates.UpdateCheckResult
import com.example.backlogium.data.updates.UpdateInstallResult
import com.example.backlogium.data.updates.UpdateInstallStatus
import com.example.backlogium.data.updates.UpdateProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    fun staleNotificationKeepsTheCurrentOfferAndExplicitReviewStillReopensAfterLater() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val update = update()
            val state = MutableStateFlow(AppUpdateState(available = update))
            val repository = FakeRepository(state)
            val viewModel = AppUpdateViewModel(repository, RecordingManager(state))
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
            val viewModel = AppUpdateViewModel(repository, RecordingManager(state))
            viewModel.onColdLaunch()
            advanceUntilIdle()
            assertEquals(emptyList<Boolean>(), repository.checks)

            viewModel.onColdLaunch(eligible = true)
            viewModel.onColdLaunch(eligible = true)
            advanceUntilIdle()
            assertEquals(listOf(true), repository.checks)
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
            val viewModel = AppUpdateViewModel(repository, manager)
            val collector = backgroundScope.launch { viewModel.uiState.collect() }
            advanceUntilIdle()

            viewModel.startUpdate()
            advanceUntilIdle()
            assertEquals(UpdateOperation.Installing, viewModel.uiState.value.operation)

            val newer = update.copy(tag = "v1.9.0", versionName = "1.9.0", versionCode = 1_009_000L)
            state.value = state.value.copy(
                available = newer,
                installStatus = UpdateInstallStatus.AwaitingUserAction(update.tag),
            )
            advanceUntilIdle()
            assertEquals(UpdateOperation.AwaitingConfirmation, viewModel.uiState.value.operation)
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
        override suspend fun previewPresented(tag: String) = Unit
        override fun releaseForegroundClaim(tag: String) = Unit

        override suspend fun decline(tag: String) {
            stateFlow.value = stateFlow.value.copy(installStatus = UpdateInstallStatus.Idle, declinedTag = tag)
        }
    }

    private class RecordingManager(
        private val stateFlow: MutableStateFlow<AppUpdateState>,
    ) : AppUpdateManager {
        var calls = 0
        val tags = mutableListOf<String>()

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
