package com.example.backlogium.data.backup

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

internal class SafBackupDocuments(private val resolver: ContentResolver) {
    fun isSharedTree(tree: Uri): Boolean {
        if (tree.scheme != ContentResolver.SCHEME_CONTENT || tree.pathSegments.size != 2 ||
            !DocumentsContract.isTreeUri(tree)
        ) return false
        if (tree.authority != "com.android.externalstorage.documents") return true
        val path = DocumentsContract.getTreeDocumentId(tree).substringAfter(':').lowercase()
        val parts = path.split('/')
        return path.isNotEmpty() && (parts.first() != "android" ||
            parts.getOrNull(1)?.let { it !in setOf("data", "obb", "media") } == true)
    }

    fun persistedFlags(tree: Uri): Int {
        val grant = resolver.persistedUriPermissions.firstOrNull { it.uri == tree } ?: return 0
        return (if (grant.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
            (if (grant.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
    }

    fun persist(tree: Uri) = resolver.takePersistableUriPermission(tree, READ_WRITE)

    fun release(tree: Uri, flags: Int) {
        if (flags != 0) runCatching { resolver.releasePersistableUriPermission(tree, flags) }
    }

    fun inspect(tree: Uri, savedName: String? = null): BackupFolder {
        val access = try {
            if (persistedFlags(tree) != READ_WRITE) {
                BackupFolderAccess.PermissionLost
            } else {
                val document = metadata(root(tree))
                when {
                    document == null -> BackupFolderAccess.Missing
                    document.mimeType != Document.MIME_TYPE_DIR ||
                        !document.supports(Document.FLAG_DIR_SUPPORTS_CREATE) -> BackupFolderAccess.Unsupported
                    else -> return BackupFolder(BackupFolderAccess.Ready, document.name)
                }
            }
        } catch (_: SecurityException) {
            BackupFolderAccess.PermissionLost
        } catch (_: FileNotFoundException) {
            BackupFolderAccess.Missing
        } catch (_: IllegalArgumentException) {
            BackupFolderAccess.Missing
        } catch (_: UnsupportedOperationException) {
            BackupFolderAccess.Unsupported
        } catch (_: Exception) {
            BackupFolderAccess.Unavailable
        }
        return BackupFolder(access, savedName)
    }

    /** Test child operations before replacing a working selection. */
    fun probe(tree: Uri): Boolean {
        val name = "Backlogium-access-${UUID.randomUUID()}"
        val pendingName = "$name.pending"
        val finalName = "$name.json"
        var document = create(tree, pendingName)
        var deleted = false
        try {
            val flags = Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_RENAME or
                Document.FLAG_SUPPORTS_DELETE
            if (metadata(document)?.supports(flags) != true) return false
            write(document).use { it.write(1) }
            if (!read(document).use { it.read() == 1 && it.read() == -1 }) return false
            document = rename(tree, document, finalName)
            val published = metadata(document)
            if (published?.let { it.name == finalName && it.mimeType == JSON_MIME } != true) return false
            if (!read(document).use { it.read() == 1 && it.read() == -1 }) return false
            deleted = delete(document)
            return deleted
        } finally {
            if (!deleted) {
                val renamed = runCatching {
                    list(tree).filter { it.name == pendingName || it.name == finalName }.map { it.uri }
                }.getOrDefault(emptyList())
                (renamed + document).distinct().forEach { runCatching { delete(it) } }
            }
        }
    }

    fun create(tree: Uri, name: String): Uri = childUri(
        tree,
        DocumentsContract.createDocument(resolver, root(tree), BINARY_MIME, name)
            ?: throw IOException("The provider could not create a backup document"),
    )

    fun rename(tree: Uri, document: Uri, name: String): Uri = childUri(
        tree,
        DocumentsContract.renameDocument(resolver, document, name)
            ?: throw IOException("The provider could not rename the backup document"),
    )

    fun write(document: Uri) = resolver.openOutputStream(document, "wt")
        ?: throw IOException("The provider could not open the backup for writing")

    fun read(document: Uri) = resolver.openInputStream(document) ?: throw FileNotFoundException()

    fun delete(document: Uri): Boolean = DocumentsContract.deleteDocument(resolver, document)

    fun metadata(document: Uri): SafDocument? = query(document, document).firstOrNull()

    fun list(tree: Uri): List<SafDocument> = query(
        DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
        tree,
    )

    private fun root(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun childUri(tree: Uri, document: Uri): Uri {
        if (document.authority != tree.authority) throw IOException("Unexpected backup document authority")
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getDocumentId(document))
    }

    private fun query(uri: Uri, tree: Uri): List<SafDocument> = resolver.query(
        uri,
        arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS),
        null, null,
    )?.use { cursor ->
        if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) {
            throw IOException("The backup provider has not finished loading")
        }
        buildList {
            while (cursor.moveToNext()) {
                add(
                    SafDocument(
                        DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getInt(3),
                    ),
                )
            }
        }
    } ?: throw IOException("The backup provider is unavailable")

    data class SafDocument(val uri: Uri, val name: String, val mimeType: String, val flags: Int) {
        fun supports(required: Int): Boolean = flags and required == required
    }

    companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val JSON_MIME = "application/json"
        private const val BINARY_MIME = "application/octet-stream"
    }
}
