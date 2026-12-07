package com.example.backlogium.data.updates

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateInstallRecoveryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun unavailableNotificationAbandonsSessionAndMakesInstallRetryable() = runTest {
        val update = AvailableUpdate("v1.8.0", "1.8.0", 1_008_000L, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
        val state = UpdateDataStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("updates.preferences_pb") },
        )
        state.markInstallStarted(update, sessionId = 42)
        state.markInstallPending(update.tag)
        val installer = RecordingInstaller()
        val recovery = UpdateInstallRecovery(
            state, installer, object : InstalledPackageInfoProvider {
                override fun installed() = error("No reconciliation needed")
                override fun archiveSignerDigests(apk: File): Set<String>? = null
            }, FileUpdateArtifactStore(folder.root), object : UpdateNotifier {
                override fun notify(update: AvailableUpdate) = false
            },
        )

        recovery.withActiveSession(update.tag, 41) { error("Callback from an old session") }
        recovery.withActiveSession(update.tag, 42) {
            recovery.recoverFromUnavailableNotification(update.tag, 42)
        }

        assertEquals(42, installer.abandonedSessionId)
        assertEquals(
            UpdateInstallStatus.Failed(update.tag, UPDATE_CONFIRMATION_UNAVAILABLE_MESSAGE),
            state.state.first().installStatus,
        )
    }

    private class RecordingInstaller : UpdateInstaller {
        var abandonedSessionId: Int? = null

        override fun canRequestPackageInstalls(): Boolean = true
        override fun openInstallPermissionSettings() = Unit
        override suspend fun install(
            update: AvailableUpdate,
            artifact: File,
            onSessionCreated: suspend (Int) -> Unit,
        ): UpdateInstallResult = error("No install requested")

        override fun hasSealedSession(sessionId: Int) = error("No reconciliation needed")

        override fun abandonSession(sessionId: Int) {
            abandonedSessionId = sessionId
        }
    }
}
