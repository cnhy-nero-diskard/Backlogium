package com.example.backlogium.data.backup

import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.robolectric.shadows.ShadowContentResolver

internal class BackupTestDocumentsProvider(context: Context) : DocumentsProvider() {
    private val storage = File(context.cacheDir, "backup-test-documents").apply { mkdir() }
    var canCreate = true
    var canRename = true
    var preserveMimeOnRename = false
    var available = true
    var truncatePending = false
    var outOfSpace = false
    var refuseDelete: String? = null
    var failRead: String? = null
    val deleteAttempts = mutableListOf<String>()
    var duplicateDisplayName: Pair<String, String>? = null
    var beforeRename: (() -> Unit)? = null
    var afterRename: (() -> Unit)? = null
    private val declaredMimeTypes = mutableMapOf<String, String>()

    init {
        storage.resolve("backups").mkdir()
        storage.resolve("replacement").mkdir()
        attachInfo(context, ProviderInfo().apply {
            authority = AUTHORITY
            applicationInfo = context.applicationInfo
            exported = true
            grantUriPermissions = true
            readPermission = "android.permission.MANAGE_DOCUMENTS"
            writePermission = readPermission
        })
        ShadowContentResolver.registerProviderInternal(AUTHORITY, this)
    }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = error("Unused by a tree grant")

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        check(available)
        return cursor(projection).apply { if (file(documentId).exists()) addDocument(file(documentId)) }
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        cursor(projection).apply {
            file(parentDocumentId).listFiles().orEmpty().forEach { child ->
                addDocument(child, duplicateDisplayName?.takeIf { it.first == child.name }?.second)
            }
        }

    override fun isChildDocument(parentDocumentId: String, documentId: String) =
        file(documentId).parentFile == file(parentDocumentId)

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        check(canCreate)
        val file = file(parentDocumentId).resolve(displayName)
        check(file.createNewFile())
        return id(file).also { declaredMimeTypes[it] = mimeType }
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        if (!canRename) throw UnsupportedOperationException()
        beforeRename?.invoke()
        val original = file(documentId)
        val target = original.resolveSibling(displayName)
        val mimeType = declaredMimeTypes[documentId]
        check(original.renameTo(target))
        declaredMimeTypes.remove(documentId)
        if (preserveMimeOnRename && mimeType != null) declaredMimeTypes[id(target)] = mimeType
        afterRename?.invoke()
        return id(target)
    }

    override fun deleteDocument(documentId: String) {
        deleteAttempts += documentId
        if (documentId == refuseDelete) throw UnsupportedOperationException()
        if (!file(documentId).delete()) throw FileNotFoundException()
        declaredMimeTypes.remove(documentId)
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = file(documentId)
        if (mode == "r" && documentId == failRead) throw IOException("Temporary read failure")
        if (file.name.startsWith("Backlogium-pending-")) {
            if ('w' in mode && outOfSpace) throw FileNotFoundException("No space left on device")
            if (mode == "r" && truncatePending) file.writeText("{")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    fun file(documentId: String): File = storage.resolve(documentId)

    private fun id(file: File) = file.relativeTo(storage).path

    private fun cursor(projection: Array<out String>?) = MatrixCursor(
        projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
    )

    private fun MatrixCursor.addDocument(file: File, displayName: String? = null) {
        addRow(columnNames.map { column ->
            when (column) {
                Document.COLUMN_DOCUMENT_ID -> id(file)
                Document.COLUMN_DISPLAY_NAME -> displayName ?: file.name
                Document.COLUMN_SIZE -> file.length()
                Document.COLUMN_MIME_TYPE -> declaredMimeTypes[id(file)] ?: when {
                    file.isDirectory -> Document.MIME_TYPE_DIR
                    file.extension == "json" -> "application/json"
                    else -> "application/octet-stream"
                }
                Document.COLUMN_FLAGS -> when {
                    file.isDirectory -> if (canCreate) Document.FLAG_DIR_SUPPORTS_CREATE else 0
                    else -> Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
                }
                else -> null
            }
        })
    }

    companion object {
        private const val AUTHORITY = "com.example.backlogium.test.backup-documents"
        fun tree(name: String = "backups"): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, name)
    }
}
