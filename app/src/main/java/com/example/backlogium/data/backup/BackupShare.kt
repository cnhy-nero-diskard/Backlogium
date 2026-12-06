package com.example.backlogium.data.backup

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class BackupShareProvider : FileProvider()

internal fun backupShareChooser(uri: Uri): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).apply {
        type = SafBackupDocuments.JSON_MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("Backup", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
    null,
)

internal class BackupShareCache(private val context: Context) {
    private val directory get() = File(context.cacheDir, "backup-share")

    suspend fun prepare(fileName: String, now: Long, copyAndVerify: suspend (File) -> Boolean): Uri? {
        require(fileName == File(fileName).name && fileName.endsWith(".json"))
        cleanExpired(now)
        val staging = File(directory, UUID.randomUUID().toString())
        check(staging.mkdirs()) { "Could not create backup share cache" }
        val target = File(staging, fileName)
        var ready = false
        try {
            if (!copyAndVerify(target)) return null
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.backup-share", target)
            ready = true
            return uri
        } finally {
            if (!ready) staging.deleteRecursively()
        }
    }

    fun cleanExpired(now: Long) {
        directory.listFiles().orEmpty().forEach { entry ->
            // Targets may open the granted URI after the original Activity has gone away.
            if (now - entry.lastModified() >= TimeUnit.DAYS.toMillis(1)) entry.deleteRecursively()
        }
    }
}
