package com.example.backlogium.data.updates

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateArtifactStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun competingOfferKeepsActivePartialAndFinalFilesUntilInstallerCleanup() {
        val directory = folder.root
        val store = FileUpdateArtifactStore(directory)
        val selected = update("v1.8.0")
        val newer = update("v1.9.0")
        val active = store.artifactFile(selected).apply { writeText("active") }
        val partial = File(active.path + UPDATE_ARTIFACT_PARTIAL_SUFFIX).apply { writeText("partial") }
        val current = store.artifactFile(newer).apply { writeText("current") }
        val stale = store.artifactFile(update("v1.7.0")).apply { writeText("stale") }
        val unrelated = File(directory, "keep.txt").apply { writeText("keep") }

        store.protect(selected)
        store.sweep(newer)
        assertTrue(active.exists())
        assertTrue(partial.exists())
        assertTrue(current.exists())
        assertFalse(stale.exists())
        assertTrue(unrelated.exists())

        val restarted = FileUpdateArtifactStore(directory)
        restarted.sweep(newer, installingTag = selected.tag)
        assertTrue(active.exists())
        assertTrue(partial.exists())
        restarted.delete(selected.tag)
        assertFalse(active.exists())
        assertFalse(partial.exists())
        assertTrue(current.exists())
    }

    private fun update(tag: String): AvailableUpdate {
        val version = requireNotNull(ReleaseVersion.parse(tag))
        return AvailableUpdate(tag, version.versionName, version.versionCode, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
    }
}
