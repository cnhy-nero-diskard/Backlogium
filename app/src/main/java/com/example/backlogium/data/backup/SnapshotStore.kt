package com.example.backlogium.data.backup

import android.content.Context
import com.example.backlogium.domain.BackupEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class SnapshotMeta(val fileName: String, val writtenAtMillis: Long)

/** Pre-upgrade snapshots in both of the app's private storage locations. */
@Singleton
class SnapshotStore @Inject constructor(@ApplicationContext context: Context) {
    private val directories = mapOf(
        "no-backup" to File(context.noBackupFilesDir, "backup_snapshots"),
        "files" to File(context.filesDir, "backup_snapshots"),
    )

    internal fun snapshots(): List<PrivateSnapshot> = directories.flatMap { (location, directory) ->
        directory.listFiles { file -> file.isFile && file.extension == "json" }.orEmpty().map { file ->
            PrivateSnapshot(
                BackupEntry(
                    id = "private/$location/${file.name}",
                    fileName = file.name,
                    writtenAtMillis = file.nameWithoutExtension.toLongOrNull() ?: file.lastModified(),
                    isPrivate = true,
                ),
                file,
            )
        }
    }.sortedByDescending { it.entry.writtenAtMillis }
}

internal data class PrivateSnapshot(val entry: BackupEntry, val source: File)
