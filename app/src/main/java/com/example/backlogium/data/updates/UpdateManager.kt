package com.example.backlogium.data.updates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface AppUpdateManager {
    suspend fun reconcileInstall()

    suspend fun cancelPendingInstall(tag: String, sessionId: Int): Boolean

    suspend fun downloadAndInstall(
        update: AvailableUpdate,
        onProgress: (UpdateProgress) -> Unit,
    ): UpdateInstallResult
}

@Singleton
class UpdateManager @Inject constructor(
    private val artifactStore: UpdateArtifactStore,
    private val downloader: UpdateDownloader,
    private val verifier: UpdateVerifier,
    private val installer: UpdateInstaller,
    private val updateStateStore: UpdateStateStore,
    private val installRecovery: UpdateInstallRecovery,
) : AppUpdateManager {
    private val transferMutex = Mutex()

    override suspend fun reconcileInstall() {
        transferMutex.withLock { installRecovery.hasActiveSession() }
    }

    override suspend fun cancelPendingInstall(tag: String, sessionId: Int): Boolean =
        transferMutex.withLock { installRecovery.cancelPendingInstall(tag, sessionId) }

    override suspend fun downloadAndInstall(
        update: AvailableUpdate,
        onProgress: (UpdateProgress) -> Unit,
    ): UpdateInstallResult {
        if (!transferMutex.tryLock()) return UpdateInstallResult.Failed("An update is already in progress.")
        try {
            if (installRecovery.hasActiveSession()) {
                return UpdateInstallResult.Failed("Finish the current update in the Android installer first.")
            }
            updateStateStore.clearInstallStatus(update.tag)
            if (!installer.canRequestPackageInstalls()) {
                runCatching { installer.openInstallPermissionSettings() }
                return UpdateInstallResult.PermissionRequired
            }
            return transfer(update, onProgress)
        } finally {
            transferMutex.unlock()
        }
    }

    private suspend fun transfer(
        update: AvailableUpdate,
        onProgress: (UpdateProgress) -> Unit,
    ): UpdateInstallResult {
        artifactStore.protect(update)
        val artifact = artifactStore.artifactFile(update)
        var handedOff = false
        try {
            downloader.download(update.apkUrl, artifact) { bytesRead, totalBytes ->
                onProgress(UpdateProgress.Downloading(bytesRead, totalBytes))
            }
            onProgress(UpdateProgress.VerifyingDigest)
            val checksum = downloader.fetchText(update.checksumUrl)
            if (!verifier.hasMatchingDigest(artifact, checksum)) {
                return UpdateInstallResult.Failed("The downloaded update failed its checksum check.")
            }

            onProgress(UpdateProgress.VerifyingSigner)
            if (!verifier.hasMatchingSigner(artifact)) {
                return UpdateInstallResult.Failed("The downloaded update was signed by another key.")
            }

            onProgress(UpdateProgress.Installing)
            return withContext(Dispatchers.IO) {
                val result = installer.install(update, artifact) { sessionId ->
                    updateStateStore.markInstallStarted(update, sessionId)
                }
                handedOff = result == UpdateInstallResult.Started
                result
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return UpdateInstallResult.Failed(failure.message ?: "The update download failed.")
        } finally {
            if (!handedOff) {
                artifactStore.delete(update.tag)
                withContext(NonCancellable) { updateStateStore.clearInstallStatus(update.tag) }
            }
        }
    }
}
