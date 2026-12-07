package com.example.backlogium.ui.updates

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.BuildConfig
import com.example.backlogium.data.updates.AppUpdateManager
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.data.updates.InstalledReleaseHighlights
import com.example.backlogium.data.updates.ReleaseHistoryEntry
import com.example.backlogium.data.updates.UpdateInstallResult
import com.example.backlogium.data.updates.UpdateInstallStatus
import com.example.backlogium.data.updates.UpdateProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.Serializable
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber

data class AppUpdateUiState(
    val available: AvailableUpdate? = null,
    val operation: UpdateOperation = UpdateOperation.Idle,
    val loaded: Boolean = false,
    val loadingHistory: Boolean = false,
    val selectedUpdate: AvailableUpdate? = null,
) {
    val previewUpdate: AvailableUpdate? get() = selectedUpdate ?: available
}

data class UpdatePreviewRequest(
    val tag: String?,
    val openAbout: Boolean = false,
    val automatic: Boolean = false,
) : Serializable

data class UpdateOnboardingState(val configured: Boolean, val firstRunActive: Boolean) {
    val complete: Boolean get() = configured && !firstRunActive
}

data class InstalledReleaseUiState(
    val checked: Boolean = false,
    val tag: String? = null,
    val notes: ReleaseHistoryEntry? = null,
)

sealed interface UpdateOperation {
    data object Idle : UpdateOperation
    data class Downloading(val bytesRead: Long, val totalBytes: Long?) : UpdateOperation
    data object VerifyingDigest : UpdateOperation
    data object VerifyingSigner : UpdateOperation
    data object Installing : UpdateOperation
    data class AwaitingConfirmation(
        val tag: String,
        val sessionId: Int?,
        val cancellationError: String? = null,
    ) : UpdateOperation
    data object PermissionRequired : UpdateOperation
    data class Failed(val message: String) : UpdateOperation
}

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val repository: AppUpdateRepository,
    private val manager: AppUpdateManager,
    private val installedHighlights: InstalledReleaseHighlights,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val operation = MutableStateFlow<UpdateOperation>(UpdateOperation.Idle)
    private var updateJob: Job? = null
    private var startupCheckStarted = false
    private var wantsStartupPreview: Boolean
        get() = savedState[WANTS_STARTUP_PREVIEW] ?: true
        set(value) { savedState[WANTS_STARTUP_PREVIEW] = value }
    private var historyJob: Job? = null
    val pendingPreview = savedState.getStateFlow<UpdatePreviewRequest?>(PENDING_PREVIEW, null)
    val pendingDatasetSettings = savedState.getStateFlow<Long?>(PENDING_DATASET, null)
    val previewTag = savedState.getStateFlow<String?>(SHOWN_PREVIEW, null)
    private val selectedUpdate = MutableStateFlow<AvailableUpdate?>(null)
    private val setupComplete = MutableStateFlow(false)
    val onboardingComplete = setupComplete.asStateFlow()
    private val installedRelease = MutableStateFlow(InstalledReleaseUiState())
    val whatsNew = installedRelease.asStateFlow()
    private var onboardingObserver: Job? = null
    private var acknowledgement: Job? = null

    val uiState: StateFlow<AppUpdateUiState> = combine(repository.state, operation, previewTag, selectedUpdate) {
            state, current, shownTag, selected ->
        val active = selected?.takeIf { shownTag == null || shownTag == it.tag }
            ?: state.installTarget?.takeIf { it.tag == shownTag }
        val preview = active ?: state.available
        val install = state.installStatus
        AppUpdateUiState(
            available = state.available,
            operation = if (install is UpdateInstallStatus.AwaitingUserAction) {
                UpdateOperation.AwaitingConfirmation(
                    install.tag, state.installSessionId, (current as? UpdateOperation.Failed)?.message,
                )
            } else {
                persistedOperation(
                    install, preview,
                    if (selected == null || selected.tag == preview?.tag) current else UpdateOperation.Idle,
                )
            },
            loaded = true,
            loadingHistory = preview != null && state.loadingHistoryTag == preview.tag,
            selectedUpdate = active,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUpdateUiState(),
    )

    init {
        previewTag.value?.let { loadHistory(it) }
    }

    fun observeOnboarding(status: Flow<UpdateOnboardingState>, eligible: Boolean = !BuildConfig.DEBUG) {
        if (onboardingObserver != null) return
        onboardingObserver = viewModelScope.launch {
            status.distinctUntilChanged().collectLatest { setup ->
                if (!setup.complete) setupComplete.value = false
                val tag = if (eligible) installedHighlights.pendingTag(setup.configured, setup.complete) else null
                if (installedRelease.value.tag != tag || !installedRelease.value.checked) {
                    installedRelease.value = InstalledReleaseUiState(checked = true, tag = tag)
                }
                setupComplete.value = setup.complete
                if (tag != null && installedRelease.value.notes == null) {
                    val notes = installedHighlights.notes(tag)
                    if (installedRelease.value.tag == tag) installedRelease.value = installedRelease.value.copy(notes = notes)
                }
            }
        }
    }

    fun acknowledgeWhatsNew() {
        val tag = installedRelease.value.tag ?: return
        if (acknowledgement?.isActive == true) return
        acknowledgement = viewModelScope.launch {
            installedHighlights.acknowledge(tag)
            if (installedRelease.value.tag == tag) installedRelease.value = InstalledReleaseUiState(checked = true)
        }
    }

    fun onColdLaunch(eligible: Boolean = !BuildConfig.DEBUG) {
        if (!eligible || startupCheckStarted) return
        startupCheckStarted = true
        viewModelScope.launch {
            try {
                manager.reconcileInstall()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                Timber.w(failure, "Could not reconcile the Android installer session")
            }
            if (!wantsStartupPreview) {
                repository.check(force = true)
                return@launch
            }
            val tag = repository.checkForStartup() ?: return@launch
            if (!wantsStartupPreview || pendingPreview.value != null || previewTag.value != null) {
                repository.releaseForegroundClaim(tag)
            } else {
                savedState[PENDING_PREVIEW] = UpdatePreviewRequest(tag, automatic = true)
            }
        }
    }

    fun requestPreview(request: UpdatePreviewRequest, eligible: Boolean = !BuildConfig.DEBUG) {
        if (!eligible) return
        wantsStartupPreview = false
        pendingPreview.value?.takeIf { it.automatic && it.tag != request.tag }
            ?.tag?.let(repository::releaseForegroundClaim)
        savedState[PENDING_PREVIEW] = request
    }

    fun requestDatasetSettings(version: Long) {
        wantsStartupPreview = false
        pendingPreview.value?.takeIf { it.automatic }?.let { automatic ->
            savedState[PENDING_PREVIEW] = null
            automatic.tag?.let(repository::releaseForegroundClaim)
        }
        savedState[PENDING_DATASET] = version
    }

    fun finishDatasetNavigation(version: Long) {
        if (pendingDatasetSettings.value == version) savedState[PENDING_DATASET] = null
    }

    fun presentPendingPreview(request: UpdatePreviewRequest) {
        val state = uiState.value
        if (!state.loaded || installedRelease.value.tag != null || pendingPreview.value != request) return
        savedState[PENDING_PREVIEW] = null
        val offer = state.available?.takeIf { request.tag == null || request.tag == it.tag }
        if (offer == null) {
            request.tag?.let(repository::releaseForegroundClaim)
            return
        }
        savedState[SHOWN_PREVIEW] = offer.tag
        loadHistory(offer.tag)
    }

    fun previewPresented(tag: String) {
        viewModelScope.launch { repository.previewPresented(tag) }
    }

    fun retryHistory() {
        previewTag.value?.let { loadHistory(it, retry = true) }
    }

    private fun loadHistory(tag: String, retry: Boolean = false) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch { repository.loadHistory(tag, retry) }
    }

    fun dismissPreview() {
        val tag = previewTag.value ?: return
        when (uiState.value.operation) {
            UpdateOperation.Idle, UpdateOperation.PermissionRequired, is UpdateOperation.Failed -> decline()
            is UpdateOperation.Downloading, UpdateOperation.VerifyingDigest, UpdateOperation.VerifyingSigner -> {
                cancelDownload()
                selectedUpdate.value = null
            }
            UpdateOperation.Installing, is UpdateOperation.AwaitingConfirmation -> Unit
        }
        savedState[SHOWN_PREVIEW] = null
        repository.releaseForegroundClaim(tag)
        historyJob?.cancel()
    }

    fun clearObsoletePreview(tag: String) {
        if (previewTag.value == tag) {
            savedState[SHOWN_PREVIEW] = null
            repository.releaseForegroundClaim(tag)
            historyJob?.cancel()
        }
    }

    override fun onCleared() {
        pendingPreview.value?.tag?.let(repository::releaseForegroundClaim)
        previewTag.value?.let(repository::releaseForegroundClaim)
    }

    fun startUpdate() {
        val update = uiState.value.previewUpdate ?: return
        if (updateJob?.isActive == true) return
        selectedUpdate.value = update
        updateJob = viewModelScope.launch {
            operation.value = UpdateOperation.Downloading(0L, null)
            try {
                when (val result = manager.downloadAndInstall(update, ::onProgress)) {
                    UpdateInstallResult.Started -> operation.value = UpdateOperation.Idle
                    UpdateInstallResult.PermissionRequired -> {
                        operation.value = UpdateOperation.PermissionRequired
                    }
                    is UpdateInstallResult.Failed -> {
                        operation.value = UpdateOperation.Failed(result.message)
                    }
                }
            } catch (cancellation: CancellationException) {
                operation.value = UpdateOperation.Idle
            } catch (failure: Exception) {
                operation.value = UpdateOperation.Failed(
                    failure.message ?: "The update could not be downloaded.",
                )
            } finally {
                updateJob = null
            }
        }
    }

    fun decline() {
        val tag = previewTag.value ?: uiState.value.available?.tag ?: return
        viewModelScope.launch {
            repository.decline(tag)
            operation.value = UpdateOperation.Idle
            selectedUpdate.value = null
        }
    }

    fun cancelDownload() {
        updateJob?.cancel()
    }

    fun cancelPendingInstall(tag: String, sessionId: Int) {
        viewModelScope.launch {
            try {
                if (manager.cancelPendingInstall(tag, sessionId)) operation.value = UpdateOperation.Idle
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                Timber.w(failure, "Could not cancel the Android installer session")
                operation.value = UpdateOperation.Failed("The installation could not be canceled. Try again.")
            }
        }
    }

    private fun onProgress(progress: UpdateProgress) {
        operation.value = when (progress) {
            is UpdateProgress.Downloading ->
                UpdateOperation.Downloading(progress.bytesRead, progress.totalBytes)
            UpdateProgress.VerifyingDigest -> UpdateOperation.VerifyingDigest
            UpdateProgress.VerifyingSigner -> UpdateOperation.VerifyingSigner
            UpdateProgress.Installing -> UpdateOperation.Installing
        }
    }

    private fun persistedOperation(
        installStatus: UpdateInstallStatus,
        available: AvailableUpdate?,
        current: UpdateOperation,
    ): UpdateOperation = when (installStatus) {
        is UpdateInstallStatus.Started ->
            if (available?.tag == installStatus.tag && current == UpdateOperation.Idle) UpdateOperation.Installing else current
        is UpdateInstallStatus.Failed ->
            if (available?.tag == installStatus.tag) UpdateOperation.Failed(installStatus.message) else current
        else -> current
    }

    private companion object {
        const val PENDING_PREVIEW = "pendingUpdatePreview"
        const val PENDING_DATASET = "pendingDatasetSettings"
        const val SHOWN_PREVIEW = "shownUpdatePreviewTag"
        const val WANTS_STARTUP_PREVIEW = "wantsStartupUpdatePreview"
    }
}
