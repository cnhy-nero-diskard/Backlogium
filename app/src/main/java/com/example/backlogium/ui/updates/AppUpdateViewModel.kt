package com.example.backlogium.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.BuildConfig
import com.example.backlogium.data.updates.AppUpdateManager
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.data.updates.UpdateInstallResult
import com.example.backlogium.data.updates.UpdateInstallStatus
import com.example.backlogium.data.updates.UpdateProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUpdateUiState(
    val available: AvailableUpdate? = null,
    val operation: UpdateOperation = UpdateOperation.Idle,
    val loaded: Boolean = false,
    val loadingHistory: Boolean = false,
)

data class UpdatePreviewRequest(
    val tag: String?,
    val openAbout: Boolean = false,
    val automatic: Boolean = false,
)

sealed interface UpdateOperation {
    data object Idle : UpdateOperation
    data class Downloading(val bytesRead: Long, val totalBytes: Long?) : UpdateOperation
    data object VerifyingDigest : UpdateOperation
    data object VerifyingSigner : UpdateOperation
    data object Installing : UpdateOperation
    data object PermissionRequired : UpdateOperation
    data class Failed(val message: String) : UpdateOperation
}

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val repository: AppUpdateRepository,
    private val manager: AppUpdateManager,
) : ViewModel() {
    private val operation = MutableStateFlow<UpdateOperation>(UpdateOperation.Idle)
    private var updateJob: Job? = null
    private var startupCheckStarted = false
    private var wantsStartupPreview = true
    private var historyJob: Job? = null
    private val pending = MutableStateFlow<UpdatePreviewRequest?>(null)
    val pendingPreview = pending.asStateFlow()
    private val shown = MutableStateFlow<String?>(null)
    val previewTag = shown.asStateFlow()

    val uiState: StateFlow<AppUpdateUiState> = combine(repository.state, operation) { state, current ->
        AppUpdateUiState(
            available = state.available,
            operation = persistedOperation(state.installStatus, state.available, current),
            loaded = true,
            loadingHistory = state.available != null && state.loadingHistoryTag == state.available.tag,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUpdateUiState(),
    )

    fun onColdLaunch(eligible: Boolean = !BuildConfig.DEBUG) {
        if (!eligible || startupCheckStarted) return
        startupCheckStarted = true
        viewModelScope.launch {
            if (!wantsStartupPreview) {
                repository.check(force = true)
                return@launch
            }
            val tag = repository.checkForStartup() ?: return@launch
            if (!wantsStartupPreview || !pending.compareAndSet(null, UpdatePreviewRequest(tag, automatic = true))) {
                repository.releaseForegroundClaim(tag)
            }
        }
    }

    fun requestPreview(request: UpdatePreviewRequest, eligible: Boolean = !BuildConfig.DEBUG) {
        if (!eligible) return
        wantsStartupPreview = false
        pending.value?.takeIf { it.automatic && it.tag != request.tag }
            ?.tag?.let(repository::releaseForegroundClaim)
        pending.value = request
    }

    fun presentPendingPreview(request: UpdatePreviewRequest) {
        val state = uiState.value
        if (!state.loaded || !pending.compareAndSet(request, null)) return
        val offer = state.available?.takeIf { request.tag == null || request.tag == it.tag }
        if (offer == null) {
            request.tag?.let(repository::releaseForegroundClaim)
            return
        }
        shown.value = offer.tag
        loadHistory(offer.tag)
    }

    fun previewPresented(tag: String) {
        viewModelScope.launch { repository.previewPresented(tag) }
    }

    fun retryHistory() {
        shown.value?.let { loadHistory(it, retry = true) }
    }

    private fun loadHistory(tag: String, retry: Boolean = false) {
        historyJob?.cancel()
        historyJob = viewModelScope.launch { repository.loadHistory(tag, retry) }
    }

    fun dismissPreview() {
        val tag = shown.value ?: return
        when (uiState.value.operation) {
            UpdateOperation.Idle, UpdateOperation.PermissionRequired, is UpdateOperation.Failed -> decline()
            is UpdateOperation.Downloading, UpdateOperation.VerifyingDigest, UpdateOperation.VerifyingSigner -> cancelDownload()
            UpdateOperation.Installing -> Unit
        }
        shown.value = null
        repository.releaseForegroundClaim(tag)
        historyJob?.cancel()
    }

    fun clearObsoletePreview(tag: String) {
        if (shown.compareAndSet(tag, null)) {
            repository.releaseForegroundClaim(tag)
            historyJob?.cancel()
        }
    }

    override fun onCleared() {
        pending.value?.tag?.let(repository::releaseForegroundClaim)
        shown.value?.let(repository::releaseForegroundClaim)
    }

    fun startUpdate() {
        val update = uiState.value.available ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            operation.value = UpdateOperation.Downloading(0L, null)
            try {
                when (val result = manager.downloadAndInstall(update, ::onProgress)) {
                    UpdateInstallResult.Started -> operation.value = UpdateOperation.Installing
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
        val tag = shown.value ?: uiState.value.available?.tag ?: return
        viewModelScope.launch {
            repository.decline(tag)
            operation.value = UpdateOperation.Idle
        }
    }

    fun cancelDownload() {
        updateJob?.cancel()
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
    ): UpdateOperation {
        val statusTag = when (installStatus) {
            UpdateInstallStatus.Idle -> null
            is UpdateInstallStatus.Started -> installStatus.tag
            is UpdateInstallStatus.AwaitingUserAction -> installStatus.tag
            is UpdateInstallStatus.Failed -> installStatus.tag
        }
        if (statusTag == null || available?.tag != statusTag) return current

        return when (installStatus) {
            UpdateInstallStatus.Idle -> current
            is UpdateInstallStatus.Started,
            is UpdateInstallStatus.AwaitingUserAction,
            -> if (current == UpdateOperation.Idle) UpdateOperation.Installing else current
            is UpdateInstallStatus.Failed -> UpdateOperation.Failed(installStatus.message)
        }
    }
}
