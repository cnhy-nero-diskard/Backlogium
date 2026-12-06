package com.example.backlogium.data.backup

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Singleton
class PortableBackupStore @Inject constructor(@ApplicationContext context: Context, private val json: Json) {
    private val documents = SafBackupDocuments(context.contentResolver)
    private val index = AtomicFile(File(context.noBackupFilesDir, "portable-backups.json"))
    private val mutex = Mutex()

    suspend fun folder(): BackupFolder = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readIndex().selection ?: return@withLock BackupFolder()
            documents.inspect(Uri.parse(current.uri), current.name)
        }
    }

    suspend fun selectFolder(uri: Uri?, flags: Int): BackupFolderAccess? = withContext(Dispatchers.IO) {
        if (uri == null) return@withContext null
        mutex.withLock {
            if (!documents.isSharedTree(uri)) return@withLock BackupFolderAccess.Unsupported
            if (flags and SafBackupDocuments.READ_WRITE != SafBackupDocuments.READ_WRITE) {
                return@withLock BackupFolderAccess.PermissionLost
            }
            val index = readIndex()
            val previous = index.selection?.let { Uri.parse(it.uri) }
            val previousFlags = documents.persistedFlags(uri)
            var saved = false
            try {
                documents.persist(uri)
                val candidate = documents.inspect(uri)
                if (candidate.access != BackupFolderAccess.Ready) return@withLock candidate.access
                if (!documents.probe(uri)) return@withLock BackupFolderAccess.Unsupported
                writeIndex(index.copy(selection = FolderSelection(uri.toString(), requireNotNull(candidate.name))))
                saved = true
                if (previous != null && previous != uri) {
                    documents.release(previous, documents.persistedFlags(previous))
                }
                BackupFolderAccess.Ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                BackupFolderAccess.PermissionLost
            } catch (_: UnsupportedOperationException) {
                BackupFolderAccess.Unsupported
            } catch (_: Exception) {
                BackupFolderAccess.Unavailable
            } finally {
                if (!saved) {
                    documents.release(uri, documents.persistedFlags(uri) and previousFlags.inv())
                }
            }
        }
    }

    private fun readIndex(): BackupIndex = try {
        json.decodeFromString(index.readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        BackupIndex()
    }

    private fun writeIndex(value: BackupIndex) {
        val output = index.startWrite()
        try {
            output.write(json.encodeToString(value).encodeToByteArray())
            output.fd.sync()
            index.finishWrite(output)
        } catch (failure: Exception) {
            index.failWrite(output)
            throw failure
        }
        // AtomicFile reports a failed replacement to logcat, so check the committed record.
        check(readIndex() == value) { "Could not persist the backup index" }
    }
}

@Serializable
private data class BackupIndex(val selection: FolderSelection? = null)

@Serializable
private data class FolderSelection(val uri: String, val name: String)
