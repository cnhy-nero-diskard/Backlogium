package com.example.backlogium.data.updates

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
                }, installer, state,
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
        val manager = UpdateManager(artifact, downloader, object : UpdateVerifier {
            override suspend fun hasMatchingDigest(apk: File, checksumAsset: String) = true
            override fun hasMatchingSigner(apk: File) = true
        }, installer, state)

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

    private fun TestScope.store() = UpdateDataStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("updates.preferences_pb") },
    )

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
        override fun canRequestPackageInstalls() = true
        override fun openInstallPermissionSettings() = Unit
        override fun install(update: AvailableUpdate, artifact: File): UpdateInstallResult {
            installedTags += update.tag
            return UpdateInstallResult.Started
        }
        override fun abandonSession(sessionId: Int) = Unit
    }
}
