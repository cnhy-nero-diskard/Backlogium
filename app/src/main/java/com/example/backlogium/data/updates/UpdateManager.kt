package com.example.backlogium.data.updates

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface AppUpdateManager {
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
) : AppUpdateManager {
    private val transferMutex = Mutex()

    override suspend fun downloadAndInstall(
        update: AvailableUpdate,
        onProgress: (UpdateProgress) -> Unit,
    ): UpdateInstallResult {
        if (!transferMutex.tryLock()) return UpdateInstallResult.Failed("An update is already in progress.")
        try {
            if (updateStateStore.state.first().installStatus.activeTag != null) {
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
            updateStateStore.markInstallStarted(update)
            return withContext(Dispatchers.IO) {
                installer.install(update, artifact).also { handedOff = it == UpdateInstallResult.Started }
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
