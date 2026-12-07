package com.example.backlogium.data.updates

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

internal const val UPDATE_CONFIRMATION_UNAVAILABLE_MESSAGE =
    "Update confirmation could not be shown. Enable notifications or choose Update again."

@Singleton
class UpdateInstallRecovery @Inject constructor(
    private val updateStateStore: UpdateStateStore,
    private val installer: UpdateInstaller,
    private val installedPackage: InstalledPackageInfoProvider,
    private val artifactStore: UpdateArtifactStore,
    private val notifier: UpdateNotifier,
) {
    private val sessionMutex = Mutex()

    suspend fun hasActiveSession(): Boolean = sessionMutex.withLock {
        val state = updateStateStore.state.first()
        val tag = state.installStatus.activeTag ?: return@withLock false
        val sessionId = state.installSessionId
        // A sealed session can still be waiting for Android's confirmation UI.
        if (sessionId != null && installer.hasSealedSession(sessionId)) return@withLock true

        sessionId?.let { runCatching { installer.abandonSession(it) } }
        finishInterruptedInstall(tag, "The Android installer session ended. Choose Update to try again.")
        false
    }

    suspend fun cancelPendingInstall(tag: String, sessionId: Int): Boolean = sessionMutex.withLock {
        val state = updateStateStore.state.first()
        if (state.installStatus != UpdateInstallStatus.AwaitingUserAction(tag) || state.installSessionId != sessionId) {
            return@withLock false
        }
        withContext(NonCancellable) {
            try {
                installer.abandonSession(sessionId)
            } catch (failure: Exception) {
                if (installer.hasSealedSession(sessionId)) throw failure
            }
            runCatching { notifier.dismissInstallConfirmation() }
            finishInterruptedInstall(tag, message = null)
        }
        true
    }

    private suspend fun finishInterruptedInstall(tag: String, message: String?) {
        artifactStore.delete(tag)
        val installed = installedPackage.installed().versionCode
        val target = ReleaseVersion.parse(tag)
        when {
            target != null && target.versionCode <= installed -> updateStateStore.clearAvailableThrough(installed)
            message != null -> updateStateStore.markInstallFailed(tag, message)
            else -> updateStateStore.clearInstallStatus(tag)
        }
    }

    suspend fun withActiveSession(tag: String, sessionId: Int, handleStatus: suspend () -> Unit) {
        sessionMutex.withLock {
            val state = updateStateStore.state.first()
            if (state.installStatus.activeTag == tag && state.installSessionId == sessionId) handleStatus()
        }
    }

    suspend fun recoverFromUnavailableNotification(tag: String, sessionId: Int) {
        runCatching { installer.abandonSession(sessionId) }
        updateStateStore.markInstallFailed(tag, UPDATE_CONFIRMATION_UNAVAILABLE_MESSAGE)
    }
}
