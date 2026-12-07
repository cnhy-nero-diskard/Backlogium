package com.example.backlogium.data.updates

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateManagerTest {
    @get:Rule val folder = TemporaryFolder()
    private val selected = AvailableUpdate("v1.8.0", "1.8.0", 1_008_000L, "Release", "Notes", "app.apk",
        "https://example.test/app.apk", "https://example.test/app.apk.sha256")

    @Test
    fun digestAndSignerRejectionsDeleteTheArtifactBeforeHandoff() = runTest {
        val installer = RecordingInstaller()
        val artifact = FileUpdateArtifactStore(folder.root)
        val state = store()
        for ((digest, signer) in listOf(false to false, true to false)) {
            val manager = UpdateManager(
                artifact, FixtureDownloader(), object : UpdateVerifier {
                    override suspend fun hasMatchingDigest(apk: File, checksumAsset: String) = digest
                    override fun hasMatchingSigner(apk: File): Boolean {
                        check(digest) { "Signer verification must follow digest verification" }
                        return signer
                    }
                }, installer, state, recovery(state, installer, artifact),
            )

            val result = manager.downloadAndInstall(selected) {}
            assertTrue(result is UpdateInstallResult.Failed)
            assertFalse(artifact.artifactFile(selected).exists())
            assertEquals(emptyList<String>(), installer.installedTags)
        }
    }

    @Test
    fun cancellingPartialTransferLeavesTheSameReleaseAvailableForRetry() = runTest {
        val artifact = FileUpdateArtifactStore(folder.root)
        val state = store()
        state.recordCheck(1L, selected.tag, selected)
        val installer = RecordingInstaller()
        val downloader = FixtureDownloader(pauseFirstTransfer = true)
        val manager = UpdateManager(
            artifact, downloader, AcceptingVerifier, installer, state, recovery(state, installer, artifact),
        )

        val first = launch { manager.downloadAndInstall(selected) {} }
        downloader.firstPart.await()
        val apk = artifact.artifactFile(selected)
        val partial = File(apk.path + UPDATE_ARTIFACT_PARTIAL_SUFFIX)
        assertTrue(partial.exists())

        val newer = selected.copy(tag = "v1.9.0", versionCode = 1_009_000L)
        state.recordCheck(2L, newer.tag, newer)
        artifact.sweep(newer)
        assertTrue(partial.exists())

        first.cancelAndJoin()
        assertFalse(partial.exists())
        assertEquals(newer, state.state.first().available)
        assertEquals(UpdateInstallResult.Started, manager.downloadAndInstall(selected) {})
        assertEquals(listOf(selected.apkUrl, selected.apkUrl), downloader.downloads)
        assertEquals(listOf(selected.checksumUrl), downloader.checksums)
        assertEquals(listOf(selected.tag), installer.installedTags)
        assertEquals(selected, state.state.first().installTarget)
    }

    @Test
    fun startupMakesLegacyStartedStateWithoutASessionRetryable() = runTest {
        val preferences = preferences()
        preferences.edit { prefs ->
            prefs[stringPreferencesKey("install_status")] = "started"
            prefs[stringPreferencesKey("install_tag")] = selected.tag
        }
        val state = UpdateDataStore(preferences)
        val artifact = FileUpdateArtifactStore(folder.root)
        artifact.artifactFile(selected).writeText("orphaned APK")
        state.recordCheck(1L, selected.tag, selected)
        val installer = RecordingInstaller()
        val manager = UpdateManager(
            artifact, FixtureDownloader(), AcceptingVerifier, installer, state, recovery(state, installer, artifact),
        )

        manager.reconcileInstall()

        assertTrue(state.state.first().installStatus is UpdateInstallStatus.Failed)
        assertEquals(selected, state.state.first().available)
        assertFalse(artifact.artifactFile(selected).exists())
        assertEquals(UpdateInstallResult.Started, manager.downloadAndInstall(selected) {})
        assertEquals(42, state.state.first().installSessionId)
    }

    @Test
    fun aSealedSessionBlocksNewTransfersUntilItExpires() = runTest {
        val state = store()
        state.markInstallStarted(selected, sessionId = 11)
        val installer = RecordingInstaller().apply { sealedSessionId = 11 }
        val artifact = FileUpdateArtifactStore(folder.root)
        val recovery = recovery(state, installer, artifact)
        val manager = UpdateManager(artifact, FixtureDownloader(), AcceptingVerifier, installer, state, recovery)
        val newer = selected.copy(tag = "v1.9.0", versionName = "1.9.0", versionCode = 1_009_000L)

        assertTrue(manager.downloadAndInstall(newer) {} is UpdateInstallResult.Failed)
        assertEquals(emptyList<String>(), installer.installedTags)
        assertEquals(UpdateInstallStatus.Started(selected.tag), state.state.first().installStatus)

        installer.sealedSessionId = null
        assertEquals(UpdateInstallResult.Started, manager.downloadAndInstall(newer) {})
        assertEquals(listOf(newer.tag), installer.installedTags)
        assertEquals(42, state.state.first().installSessionId)
    }

    @Test
    fun appCanCancelTheExactSealedSessionAfterItsConfirmationNotificationIsDismissed() = runTest {
        val state = store()
        val newer = selected.copy(tag = "v1.9.0", versionName = "1.9.0", versionCode = 1_009_000L)
        state.recordCheck(1L, newer.tag, newer)
        // The notification is gone, but Android still owns the staged APK and awaits consent.
        state.markInstallStarted(selected, sessionId = 11)
        state.markInstallPending(selected.tag)
        val installer = RecordingInstaller().apply { sealedSessionId = 11 }
        val artifact = FileUpdateArtifactStore(folder.root)
        artifact.artifactFile(selected).writeText("verified APK")
        var confirmationDismissals = 0
        val notifier = object : UpdateNotifier {
            override fun notify(update: AvailableUpdate) = false
            override fun dismissInstallConfirmation() { confirmationDismissals++ }
        }
        val manager = UpdateManager(
            artifact, FixtureDownloader(), AcceptingVerifier, installer, state,
            recovery(state, installer, artifact, notifier),
        )

        manager.reconcileInstall()
        assertFalse(manager.cancelPendingInstall(selected.tag, sessionId = 10))
        assertFalse(manager.cancelPendingInstall(newer.tag, sessionId = 11))
        assertEquals(11, installer.sealedSessionId)
        assertTrue(artifact.artifactFile(selected).exists())

        assertTrue(manager.cancelPendingInstall(selected.tag, sessionId = 11))
        assertEquals(null, installer.sealedSessionId)
        assertEquals(1, confirmationDismissals)
        assertFalse(artifact.artifactFile(selected).exists())
        val afterCancel = state.state.first()
        assertEquals(UpdateInstallStatus.Idle, afterCancel.installStatus)
        assertEquals(null, afterCancel.installSessionId)
        assertEquals(null, afterCancel.installTarget)
        assertEquals(newer, afterCancel.available)
        assertEquals(UpdateInstallResult.Started, manager.downloadAndInstall(newer) {})
    }

    private fun TestScope.preferences() = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        folder.root.resolve("updates.preferences_pb")
    }

    private fun TestScope.store() = UpdateDataStore(preferences())

    private fun recovery(
        state: UpdateStateStore,
        installer: UpdateInstaller,
        artifact: UpdateArtifactStore,
        notifier: UpdateNotifier = object : UpdateNotifier {
            override fun notify(update: AvailableUpdate) = false
        },
    ) = UpdateInstallRecovery(state, installer, object : InstalledPackageInfoProvider {
        override fun installed() = InstalledPackageInfo("1.7.0", 1_007_000L, emptySet())
        override fun archiveSignerDigests(apk: File): Set<String>? = null
    }, artifact, notifier)

    private object AcceptingVerifier : UpdateVerifier {
        override suspend fun hasMatchingDigest(apk: File, checksumAsset: String) = true
        override fun hasMatchingSigner(apk: File) = true
    }

    private class FixtureDownloader(private val pauseFirstTransfer: Boolean = false) : UpdateDownloader {
        val firstPart = CompletableDeferred<Unit>()
        val downloads = mutableListOf<String>()
        val checksums = mutableListOf<String>()

        override suspend fun download(
            url: String,
            destination: File,
            onProgress: suspend (Long, Long?) -> Unit,
        ) {
            downloads += url
            if (pauseFirstTransfer && downloads.size == 1) {
                File(destination.path + UPDATE_ARTIFACT_PARTIAL_SUFFIX).writeText("partial")
                firstPart.complete(Unit)
                awaitCancellation()
            }
            destination.writeText("fixture")
        }

        override suspend fun fetchText(url: String): String {
            checksums += url
            return "0".repeat(64)
        }
    }

    private class RecordingInstaller : UpdateInstaller {
        val installedTags = mutableListOf<String>()
        var sealedSessionId: Int? = null
        override fun canRequestPackageInstalls() = true
        override fun openInstallPermissionSettings() = Unit
        override suspend fun install(
            update: AvailableUpdate,
            artifact: File,
            onSessionCreated: suspend (Int) -> Unit,
        ): UpdateInstallResult {
            onSessionCreated(42)
            sealedSessionId = 42
            installedTags += update.tag
            return UpdateInstallResult.Started
        }
        override fun hasSealedSession(sessionId: Int) = sealedSessionId == sessionId
        override fun abandonSession(sessionId: Int) {
            if (sealedSessionId == sessionId) sealedSessionId = null
        }
    }
}
