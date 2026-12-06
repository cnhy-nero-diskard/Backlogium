package com.example.backlogium.data.backup

import android.content.Intent
import android.provider.DocumentsContract
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PortableBackupStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true }
    private val tree = BackupTestDocumentsProvider.tree()
    private lateinit var provider: BackupTestDocumentsProvider
    private lateinit var store: PortableBackupStore

    @Before
    fun setUp() {
        File(context.noBackupFilesDir, "portable-backups.json").delete()
        provider = BackupTestDocumentsProvider(context)
        store = reopenedStore()
    }

    @Test
    fun selectionPersistsAndFailedOrCanceledReplacementPreservesIt() = runTest {
        assertEquals(BackupFolderAccess.Ready, store.selectFolder(tree, SafBackupDocuments.READ_WRITE))
        assertNull(store.selectFolder(null, 0))
        assertEquals(0, provider.file("backups").list().orEmpty().size)
        val replacement = BackupTestDocumentsProvider.tree("replacement")
        assertEquals(
            BackupFolderAccess.PermissionLost,
            store.selectFolder(replacement, Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        provider.canRename = false
        assertEquals(BackupFolderAccess.Unsupported, store.selectFolder(replacement, SafBackupDocuments.READ_WRITE))
        assertEquals(0, provider.file("replacement").list().orEmpty().size)
        assertEquals(BackupFolder(BackupFolderAccess.Ready, "backups"), reopenedStore().folder())
        assertEquals(listOf(tree), context.contentResolver.persistedUriPermissions.map { it.uri })
    }

    @Test
    fun selectionRejectsMimePreservedAcrossRenameWithoutReplacingTheWorkingFolder() = runTest {
        authorize()
        save(1_000)
        val previousFiles = files()
        val replacement = BackupTestDocumentsProvider.tree("replacement")
        provider.preserveMimeOnRename = true

        assertEquals(BackupFolderAccess.Unsupported, store.selectFolder(replacement, SafBackupDocuments.READ_WRITE))

        assertEquals(BackupFolder(BackupFolderAccess.Ready, "backups"), store.folder())
        assertEquals(previousFiles, files())
        assertTrue(files("replacement").isEmpty())
        assertEquals(listOf(tree), context.contentResolver.persistedUriPermissions.map { it.uri })
    }

    @Test
    fun existingFolderReportsRevokedMissingUnavailableAndUnsupportedAccess() = runTest {
        assertEquals(BackupFolder(), store.folder())
        assertEquals(BackupFolderAccess.Ready, store.selectFolder(tree, SafBackupDocuments.READ_WRITE))
        provider.canCreate = false
        assertEquals(BackupFolder(BackupFolderAccess.Unsupported, "backups"), store.folder())
        provider.canCreate = true
        provider.available = false
        assertEquals(BackupFolderAccess.Unavailable, store.folder().access)
        provider.available = true
        check(provider.file("backups").delete())
        assertEquals(BackupFolderAccess.Missing, store.folder().access)
        context.contentResolver.releasePersistableUriPermission(tree, SafBackupDocuments.READ_WRITE)
        assertEquals(BackupFolderAccess.PermissionLost, store.folder().access)
    }

    @Test
    fun appSpecificDirectoriesAreIneligible() = runTest {
        val appSpecific = DocumentsContract.buildTreeDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Android/data/${context.packageName}/files",
        )
        assertEquals(BackupFolderAccess.Unsupported, store.selectFolder(appSpecific, SafBackupDocuments.READ_WRITE))
        assertEquals(BackupFolder(), store.folder())
    }

    @Test
    fun publishedBackupUsesTheRenamedUriAndContainsExactlyTheStagedJson() = runTest {
        authorize()
        save(1_000)

        val status = store.refresh()
        val entry = status.entries.single()
        assertEquals(BackupAttempt.Saved, status.attempt)
        assertEquals(1_000L, status.lastVerifiedAt)
        assertEquals(1_000L, entry.writtenAtMillis)
        assertTrue(entry.fileName.startsWith("Backlogium-backup-19700101T000001.000Z-"))
        assertEquals(setOf(entry.fileName), files())
        assertArrayEquals(json.encodeToString(backup()).encodeToByteArray(), provider.file("backups/${entry.fileName}").readBytes())
    }

    @Test
    fun failedWritesNeverPublishOrPruneAndThePriorVerifiedTimeSurvivesRestart() = runTest {
        authorize()
        save(1_000)
        val first = files().single()
        provider.truncatePending = true
        save(2_000)
        store = reopenedStore()
        store.refresh()
        assertEquals(BackupAttempt.StorageFailure, store.status.value.attempt)
        assertEquals(1_000L, store.refresh().lastVerifiedAt)
        assertEquals(setOf(first), files())

        provider.truncatePending = false
        provider.outOfSpace = true
        save(3_000)
        assertEquals(BackupAttempt.OutOfSpace, store.refresh().attempt)
        assertEquals(setOf(first), files())

        provider.outOfSpace = false
        provider.canRename = false
        save(4_000)
        assertEquals(BackupAttempt.StorageFailure, store.refresh().attempt)
        assertEquals(setOf(first), files())

        provider.canRename = true
        save(5_000)
        assertEquals(BackupAttempt.Saved, store.refresh().attempt)
        assertEquals(5_000L, store.refresh().lastVerifiedAt)
        assertTrue(first !in files())
    }

    @Test
    fun failedFinalPublicationIsRemovedOnlyWhenItsJournaledBytesStillMatch() = runTest {
        authorize()
        save(1_000)
        val previous = files().single()
        provider.preserveMimeOnRename = true

        save(2_000)
        save(3_000)

        assertEquals(setOf(previous), files())
        assertEquals(1_000L, store.refresh().lastVerifiedAt)

        provider.preserveMimeOnRename = false
        save(4_000)
        assertEquals(4_000L, store.refresh().lastVerifiedAt)
        assertEquals(1, files().size)
    }

    @Test
    fun undeletableFailedFinalIsRetiredAfterOneCleanupAttempt() = runTest {
        authorize()
        save(1_000)
        val previous = files().single()
        provider.preserveMimeOnRename = true
        provider.afterRename = { throw ProcessStopped() }
        expectProcessStopped { save(2_000) }
        provider.afterRename = null
        val failed = files().single { it != previous }
        val failedBytes = provider.file("backups/$failed").readBytes()
        provider.refuseDelete = "backups/$failed"
        provider.preserveMimeOnRename = false

        save(3_000)
        assertEquals(BackupFolderAccess.Ready, store.status.value.folder.access)
        assertEquals(3_000L, store.status.value.lastVerifiedAt)
        assertEquals(1, store.status.value.entries.size)
        assertTrue(failed in files())
        assertArrayEquals(failedBytes, provider.file("backups/$failed").readBytes())
        assertEquals(1, provider.deleteAttempts.count { it == "backups/$failed" })

        save(4_000)
        assertEquals(1, provider.deleteAttempts.count { it == "backups/$failed" })
    }

    @Test
    fun recoveryRetiresModifiedFinalAndAllowsANewVerifiedBackup() = runTest {
        authorize()
        save(1_000)
        val previous = files().single()
        val modifiedBytes = "modified final".encodeToByteArray()
        provider.afterRename = {
            provider.file("backups").listFiles().orEmpty().single { it.name != previous }.writeBytes(modifiedBytes)
            throw ProcessStopped()
        }
        expectProcessStopped { save(2_000) }
        provider.afterRename = null
        val modified = files().single { it != previous }

        store = reopenedStore()
        val recovered = store.refresh()
        assertEquals(BackupFolderAccess.Ready, recovered.folder.access)
        assertEquals(1_000L, recovered.lastVerifiedAt)
        assertEquals(listOf(previous), recovered.entries.map { it.fileName })

        save(3_000)
        val saved = store.refresh()

        assertEquals(BackupFolderAccess.Ready, saved.folder.access)
        assertEquals(3_000L, saved.lastVerifiedAt)
        assertEquals(BackupAttempt.Saved, saved.attempt)
        assertEquals(1, saved.entries.size)
        assertTrue(saved.entries.single().fileName != modified)
        assertTrue(previous !in files())
        assertTrue(modified in files())
        assertArrayEquals(modifiedBytes, provider.file("backups/$modified").readBytes())
    }

    @Test
    fun recoveryRetiresAmbiguousFinalWithoutChangingEitherCandidate() = runTest {
        authorize()
        save(1_000)
        val previous = files().single()
        provider.afterRename = { throw ProcessStopped() }
        expectProcessStopped { save(2_000) }
        provider.afterRename = null
        val final = files().single { it != previous }
        val finalBytes = provider.file("backups/$final").readBytes()
        val unrelated = provider.file("backups/notes.txt")
        val unrelatedBytes = "keep this file".encodeToByteArray()
        unrelated.writeBytes(unrelatedBytes)
        provider.duplicateDisplayName = "notes.txt" to final
        store = reopenedStore()

        val recovered = store.refresh()
        assertEquals(BackupFolderAccess.Ready, recovered.folder.access)
        assertEquals(listOf(previous), recovered.entries.map { it.fileName })
        assertArrayEquals(finalBytes, provider.file("backups/$final").readBytes())
        assertArrayEquals(unrelatedBytes, unrelated.readBytes())

        provider.duplicateDisplayName = null
        save(3_000)
        assertEquals(3_000L, store.refresh().lastVerifiedAt)
        assertTrue(final in files())
        assertTrue(unrelated.exists())
        assertTrue(previous !in files())
    }

    @Test
    fun interruptedRenameReconcilesTheVerifiedFinalAndDiscardsAnUnpublishedPendingFile() = runTest {
        authorize()
        provider.beforeRename = { throw ProcessStopped() }
        expectProcessStopped { save(1_000) }
        assertTrue(files().single().endsWith(".pending"))
        store = reopenedStore()
        assertEquals(BackupAttempt.Interrupted, store.refresh().attempt)
        assertEquals(emptySet<String>(), files())

        provider.beforeRename = null
        provider.afterRename = { throw ProcessStopped() }
        expectProcessStopped { save(2_000) }
        val final = files().single()
        assertTrue(final.endsWith(".json"))
        store = reopenedStore()
        assertEquals(final, store.refresh().entries.single().fileName)
        assertEquals(2_000L, store.refresh().lastVerifiedAt)
        assertEquals(BackupAttempt.Saved, store.refresh().attempt)
        provider.afterRename = null
        save(2_000)
        assertEquals(setOf(final), files())
    }

    @Test
    fun transientFinalReadFailureKeepsTheJournalForReconciliationRetry() = runTest {
        authorize()
        save(1_000)
        val previous = files().single()
        provider.afterRename = { throw ProcessStopped() }
        expectProcessStopped { save(2_000) }
        provider.afterRename = null
        val final = files().single { it != previous }
        provider.failRead = "backups/$final"
        store = reopenedStore()

        assertEquals(BackupFolderAccess.Unavailable, store.refresh().folder.access)
        provider.failRead = null

        val recovered = store.refresh()
        assertEquals(BackupFolderAccess.Ready, recovered.folder.access)
        assertEquals(2_000L, recovered.lastVerifiedAt)
        assertEquals(listOf(final), recovered.entries.map { it.fileName })
    }

    @Test
    fun retentionOnlyPrunesVerifiedFilesOwnedByThisInstallInThisFolder() = runTest {
        authorize()
        save(1_000, retention = 10)
        val altered = files().single()
        provider.file("backups/$altered").writeText("Replaced externally")
        val previousInstall = "Backlogium-backup-19700101T000000.000Z-previous.json"
        provider.file("backups/$previousInstall").writeText(json.encodeToString(backup()))
        provider.file("backups/notes.txt").writeText("Keep me")
        save(2_000, retention = 10)
        val own = store.refresh().entries.first().fileName
        authorize("replacement")
        save(3_000)
        val other = files("replacement")
        authorize()
        save(4_000)

        assertEquals(setOf(altered, previousInstall, "notes.txt", store.refresh().entries.first().fileName), files())
        assertTrue(own !in files())
        assertEquals(other, files("replacement"))
    }

    @Test
    fun aProviderRefusingDeletionReportsIncompleteRetentionAlongsideTheNewBackup() = runTest {
        authorize()
        save(1_000)
        provider.refuseDelete = "backups/${files().single()}"
        save(2_000)
        val status = store.refresh()
        assertEquals(2_000L, status.lastVerifiedAt)
        assertEquals(BackupAttempt.RetentionIncomplete, status.attempt)
        assertEquals(2, status.entries.size)
    }

    @Test
    fun invalidPayloadIsRejectedBeforeAnySharedDocumentIsCreated() = runTest {
        authorize()
        store.writeScheduled(true, 1_000, 1_000, 1, { true }) { backup().copy(formatVersion = 99) }
        assertEquals(BackupAttempt.InvalidBackup, store.refresh().attempt)
        assertEquals(emptySet<String>(), files())
    }

    @Test
    fun migrationPreservesSupportedLegacyBytesAndTimestampsFromBothDirectories() = runTest {
        val implicitV1 = json.encodeToString(backup()).replace("\"formatVersion\":1,", "").encodeToByteArray()
        val explicitV2 = json.encodeToString(backup().copy(formatVersion = 2)).encodeToByteArray()
        val first = legacyFile(context.filesDir, 1_000, implicitV1)
        val second = legacyFile(context.noBackupFilesDir, 1_000, explicitV2)
        val invalid = legacyFile(context.noBackupFilesDir, 2_000, "invalid JSON".encodeToByteArray())
        assertEquals(BackupMigration.Pending, store.refresh().migration)
        assertTrue(store.status.value.entries.all { it.isPrivate })

        authorize()
        store.migrateLegacy()
        store.migrateLegacy()

        assertTrue(!first.exists() && !second.exists())
        assertEquals("invalid JSON", invalid.readText())
        val status = store.status.value
        assertEquals(BackupMigration.NeedsAttention, status.migration)
        assertEquals(listOf(1_000L, 1_000L), status.entries.map { it.writtenAtMillis })
        assertTrue(status.entries.none { it.isPrivate })
        val copies = files().map { provider.file("backups/$it").readText() }.toSet()
        assertEquals(setOf(implicitV1.decodeToString(), explicitV2.decodeToString()), copies)
    }

    @Test
    fun migrationInterruptionOrLostGrantKeepsSourcesAndRetryReusesPublishedBytes() = runTest {
        val first = legacyFile(context.filesDir, 1_000, json.encodeToString(backup()).encodeToByteArray())
        authorize()
        provider.afterRename = { throw ProcessStopped() }
        expectProcessStopped { store.migrateLegacy() }
        assertTrue(first.isFile)
        val published = files().single()

        provider.afterRename = null
        store = reopenedStore()
        store.migrateLegacy()
        assertTrue(!first.exists())
        assertEquals(setOf(published), files())

        val next = legacyFile(context.noBackupFilesDir, 2_000, json.encodeToString(backup()).encodeToByteArray())
        provider.afterRename = {
            context.contentResolver.releasePersistableUriPermission(tree, SafBackupDocuments.READ_WRITE)
        }
        store.migrateLegacy()
        assertTrue(next.isFile)
        assertEquals(BackupFolderAccess.PermissionLost, store.status.value.folder.access)
        provider.afterRename = null
        authorize()
        store.migrateLegacy()
        assertTrue(!next.exists())
        assertEquals(2, files().size)
    }

    @Test
    fun migrationCanBeRetriedAfterProviderReturnsWithoutRestartingAndDoesNotPrune() = runTest {
        authorize()
        save(500)
        val legacyBytes = json.encodeToString(backup()).encodeToByteArray()
        val source = legacyFile(context.noBackupFilesDir, 1_000, legacyBytes)

        provider.available = false
        store = reopenedStore()
        store.migrateLegacy()
        assertTrue(source.isFile)
        assertEquals(BackupMigration.Pending, store.status.value.migration)

        provider.available = true
        val refreshed = store.refresh()
        assertEquals(BackupFolderAccess.Ready, refreshed.folder.access)
        assertEquals(BackupMigration.Pending, refreshed.migration)
        assertTrue(source.isFile)

        store.migrateLegacy()

        assertTrue(!source.exists())
        assertEquals(BackupMigration.Idle, store.status.value.migration)
        assertEquals(listOf(1_000L, 500L), store.status.value.entries.map { it.writtenAtMillis })
        assertTrue(store.status.value.entries.none { it.isPrivate })
        assertEquals(2, files().size)
        val migrated = store.status.value.entries.single { it.writtenAtMillis == 1_000L }
        assertArrayEquals(legacyBytes, provider.file("backups/${migrated.fileName}").readBytes())
    }

    @Test
    fun scheduledWritesRespectToggleExactIntervalAndNewDestination() = runTest {
        authorize()
        store.writeScheduled(false, 1_000, 1_000, 5, { true }) { error("Disabled backup must not build an export") }
        assertTrue(files().isEmpty())
        save(1_000, retention = 5)
        store.writeScheduled(true, 1_999, 1_000, 5, { true }) { error("Backup is not due yet") }
        assertEquals(1, files().size)
        save(2_000, retention = 5)
        assertEquals(2_000L, store.status.value.lastVerifiedAt)
        assertEquals(2, files().size)
        authorize("replacement")
        save(2_001)
        assertEquals(2_001L, store.status.value.lastVerifiedAt)
        assertEquals(1, files("replacement").size)
        assertEquals(2, files().size)
    }

    @Test
    fun inFlightAttemptDoesNotSwitchFoldersOrPublishAfterLosingAccountAdmission() = runTest {
        authorize()
        val exporting = CompletableDeferred<Unit>()
        val finishExport = CompletableDeferred<Unit>()
        var accountActive = true
        val write = async {
            store.writeScheduled(true, 1_000, 1_000, 5, { accountActive }) {
                exporting.complete(Unit)
                finishExport.await()
                backup()
            }
        }
        exporting.await()
        val replace = async { authorize("replacement") }
        accountActive = false
        finishExport.complete(Unit)
        write.await()
        replace.await()
        assertTrue(files().isEmpty())
        assertTrue(files("replacement").isEmpty())
        assertEquals("replacement", store.refresh().folder.name)
    }

    private fun reopenedStore() = PortableBackupStore(context, json, SnapshotStore(context))

    private fun legacyFile(root: File, writtenAt: Long, bytes: ByteArray): File =
        root.resolve("backup_snapshots/$writtenAt.json").apply {
            check(parentFile!!.isDirectory || parentFile!!.mkdir())
            writeBytes(bytes)
        }

    private suspend fun authorize(folder: String = "backups") {
        assertEquals(BackupFolderAccess.Ready, store.selectFolder(BackupTestDocumentsProvider.tree(folder), SafBackupDocuments.READ_WRITE))
    }

    private suspend fun save(at: Long, retention: Int = 1) {
        store.writeScheduled(true, at, 1_000, retention, { true }) { backup() }
    }

    private fun files(folder: String = "backups") = provider.file(folder).list().orEmpty().toSet()

    private suspend fun expectProcessStopped(block: suspend () -> Unit) {
        try {
            block()
            error("Expected provider to interrupt the write")
        } catch (_: ProcessStopped) {
            // A new store instance below reloads the journal.
        }
    }

    private class ProcessStopped : Error()
}

internal fun backup() = BackupFile(
    exportedAt = "2026-12-06T00:00:00Z",
    identity = BackupIdentity("76561198000000000"),
    ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 2, 5, 10, 20, 40, 80),
    games = emptyList(),
    achievements = emptyList(),
    sessions = emptyList(),
    dailyProgress = emptyList(),
    hltbData = emptyList(),
    librarySortPrefs = BackupLibrarySortPrefs("NAME", "PLAYTIME"),
    playerProfile = BackupPlayerProfile(0, 1, 0, 0, false),
    computed = BackupComputed(emptyList(), emptyList()),
)
