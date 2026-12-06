package com.example.backlogium.data.backup

import android.content.Intent
import android.provider.DocumentsContract
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        store = PortableBackupStore(context, json)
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
        assertEquals(BackupFolder(BackupFolderAccess.Ready, "backups"), PortableBackupStore(context, json).folder())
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
}
