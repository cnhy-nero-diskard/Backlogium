package com.example.backlogium.data.updates

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
) {
    private val sessionMutex = Mutex()

    suspend fun hasActiveSession(): Boolean = sessionMutex.withLock {
        val state = updateStateStore.state.first()
        val tag = state.installStatus.activeTag ?: return@withLock false
        val sessionId = state.installSessionId
        // A sealed session can still be waiting for Android's confirmation UI.
        if (sessionId != null && installer.hasSealedSession(sessionId)) return@withLock true

        sessionId?.let { runCatching { installer.abandonSession(it) } }
        artifactStore.delete(tag)
        val installed = installedPackage.installed().versionCode
        val target = ReleaseVersion.parse(tag)
        if (target != null && target.versionCode <= installed) {
            updateStateStore.clearAvailableThrough(installed)
        } else {
            updateStateStore.markInstallFailed(tag, "The Android installer session ended. Choose Update to try again.")
        }
        false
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
