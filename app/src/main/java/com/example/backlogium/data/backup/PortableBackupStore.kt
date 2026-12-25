package com.example.backlogium.data.backup

import android.content.Context
import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
import android.util.AtomicFile
import androidx.core.net.toUri
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.domain.BackupStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Singleton
class PortableBackupStore @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
    private val snapshots: SnapshotStore,
) {
    private val documents = SafBackupDocuments(context.contentResolver)
    private val index = AtomicFile(File(context.noBackupFilesDir, "portable-backups.json"))
    private val cache = context.cacheDir
    private val mutex = Mutex()
    private val mutableStatus = MutableStateFlow(BackupStatus())
    val status = mutableStatus.asStateFlow()

    suspend fun folder(): BackupFolder = locked {
        val current = readIndex().selection ?: return@locked BackupFolder()
        documents.inspect(current.uri.toUri(), current.name)
    }

    suspend fun selectFolder(uri: Uri?, flags: Int): BackupFolderAccess? = locked {
        if (uri == null) return@locked null
        if (!documents.isSharedTree(uri)) return@locked BackupFolderAccess.Unsupported
        if (flags and SafBackupDocuments.READ_WRITE != SafBackupDocuments.READ_WRITE) {
            return@locked BackupFolderAccess.PermissionLost
        }
        val index = readIndex()
        val previous = index.selection?.uri?.toUri()
        val previousFlags = documents.persistedFlags(uri)
        var saved = false
        try {
            documents.persist(uri)
            val candidate = documents.inspect(uri)
            if (candidate.access != BackupFolderAccess.Ready) return@locked candidate.access
            if (!documents.probe(uri)) return@locked BackupFolderAccess.Unsupported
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

    internal suspend fun refresh(): BackupStatus = locked { refreshLocked() }

    internal suspend fun <T> readEntry(
        entry: BackupEntry,
        read: suspend (InputStream, fingerprint: String?) -> T,
    ): T? = locked {
        if (entry.isPrivate) {
            val snapshot = snapshots.snapshots().firstOrNull { it.entry == entry } ?: return@locked null
            return@locked snapshot.source.inputStream().use { read(it, null) }
        }
        val tree = readIndex().selection?.uri?.toUri() ?: return@locked null
        if (documents.inspect(tree).access != BackupFolderAccess.Ready) return@locked null
        val file = available(tree).firstOrNull { it.entry() == entry } ?: return@locked null
        documents.read(file.uri.toUri()).use { read(it, file.fingerprint) }
    }

    internal suspend fun deleteEntry(entry: BackupEntry): Boolean = locked {
        val removed = if (entry.isPrivate) {
            snapshots.snapshots().firstOrNull { it.entry == entry }?.source?.delete() == true
        } else {
            val tree = readIndex().selection?.uri?.toUri() ?: return@locked false
            if (documents.inspect(tree).access != BackupFolderAccess.Ready) return@locked false
            val file = available(tree).firstOrNull { it.entry() == entry } ?: return@locked false
            val deleted = matches(file) && documents.delete(file.uri.toUri())
            if (deleted) updateDestination(tree) { it.copy(verified = it.verified - file) }
            deleted
        }
        refreshLocked()
        removed
    }

    private suspend fun refreshLocked(): BackupStatus {
        val selection = readIndex().selection
        val tree = selection?.uri?.toUri()
        var folder = if (tree == null) BackupFolder() else documents.inspect(tree, selection.name)
        var entries = emptyList<BackupEntry>()
        if (tree != null && folder.access == BackupFolderAccess.Ready) {
            try {
                recoverPending(tree)?.let { prune(tree, it) { true } }
                entries = available(tree).map { it.entry() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                folder = folder.copy(access = BackupFolderAccess.PermissionLost)
            } catch (_: Exception) {
                folder = folder.copy(access = BackupFolderAccess.Unavailable)
            }
        }
        val state = tree?.let(::destination)
        val privateSnapshots = snapshots.snapshots()
        val legacyEntries = privateSnapshots.mapNotNull { snapshot ->
            snapshot.entry.takeIf { parseStagedBackup(json, snapshot.source) is ParsedBackup.Valid }
        }
        val migration = when {
            privateSnapshots.isEmpty() -> BackupMigration.Idle
            state?.migrationNeedsAttention == true -> BackupMigration.NeedsAttention
            else -> BackupMigration.Pending
        }
        return BackupStatus(
            folder, (entries + legacyEntries).sortedByDescending { it.writtenAtMillis },
            state?.lastVerifiedAt, state?.attempt, migration,
        ).also { mutableStatus.value = it }
    }

    internal suspend fun migrateLegacy() = locked {
        val current = refreshLocked()
        val sources = snapshots.snapshots()
        if (current.folder.access != BackupFolderAccess.Ready || sources.isEmpty()) return@locked
        val tree = checkNotNull(readIndex().selection).uri.toUri()
        updateDestination(tree) { it.copy(migrationNeedsAttention = true) }
        mutableStatus.value = current.copy(migration = BackupMigration.Copying)
        try {
            for (source in sources) {
                coroutineContext.ensureActive()
                if (documents.inspect(tree).access != BackupFolderAccess.Ready) break
                try {
                    recoverPending(tree)
                    migrateOne(tree, source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // An unreadable source or unverified copy stays in private storage for retry.
                }
            }
            updateDestination(tree) { it.copy(migrationNeedsAttention = snapshots.snapshots().isNotEmpty()) }
        } finally {
            mutableStatus.value = mutableStatus.value.copy(migration = BackupMigration.NeedsAttention)
        }
        refreshLocked()
        Unit
    }

    private suspend fun migrateOne(tree: Uri, source: PrivateSnapshot) {
        val stage = File.createTempFile("backup-write-", ".json", cache)
        try {
            source.source.inputStream().use { copyBoundedBackup(it, stage) }
            if (parseStagedBackup(json, stage) !is ParsedBackup.Valid) return
            val fingerprint = backupFingerprint(stage.inputStream())
            val writtenAt = source.entry.writtenAtMillis
            val copy = available(tree).firstOrNull {
                it.writtenAtMillis == writtenAt && it.fingerprint == fingerprint && matches(it)
            } ?: publish(tree, stage, writtenAt, retention = null) {
                documents.inspect(tree).access == BackupFolderAccess.Ready
            }
            coroutineContext.ensureActive()
            if (copy != null && documents.inspect(tree).access == BackupFolderAccess.Ready &&
                matches(copy) && backupFingerprint(source.source.inputStream()) == fingerprint
            ) {
                source.source.delete()
            }
        } finally {
            stage.delete()
        }
    }

    internal suspend fun writeScheduled(
        enabled: Boolean,
        now: Long,
        intervalMillis: Long,
        retention: Int,
        isAccountActive: suspend () -> Boolean,
        build: suspend () -> BackupFile,
    ) = locked {
        if (!enabled || !isAccountActive()) return@locked
        val selection = readIndex().selection ?: return@locked
        val tree = selection.uri.toUri()
        if (documents.inspect(tree, selection.name).access != BackupFolderAccess.Ready) {
            refreshLocked()
            return@locked
        }
        try {
            recoverPending(tree)?.let { prune(tree, it, isAccountActive) }
            val recentBackup = available(tree).any {
                now - it.writtenAtMillis < intervalMillis && matches(it)
            }
            if (recentBackup || !isAccountActive()) {
                refreshLocked()
                return@locked
            }
            val complete = build()
            if (!isAccountActive()) return@locked
            val withoutJev = complete.withoutJevIfTooLarge(json)
            val stage = File.createTempFile("backup-write-", ".json", cache)
            try {
                writeBoundedBackup(json, withoutJev ?: complete, stage)
                val count = retention.coerceAtLeast(1)
                if (publish(tree, stage, now, count, leavesOutJev = withoutJev != null, isAccountActive) != null) {
                    prune(tree, count, isAccountActive)
                }
            } finally {
                stage.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            recordFailure(tree, failure)
        }
        refreshLocked()
        Unit
    }

    private suspend fun publish(
        tree: Uri,
        stage: File,
        writtenAt: Long,
        retention: Int?,
        leavesOutJev: Boolean = false,
        stillAdmitted: suspend () -> Boolean,
    ): PublishedBackup? {
        if (parseStagedBackup(json, stage) !is ParsedBackup.Valid) throw InvalidBackupException()
        if (!stillAdmitted()) return null
        val id = UUID.randomUUID().toString()
        val newAttempt = PendingBackup(
            id, writtenAt, backupFingerprint(stage.inputStream()), retention, leavesOutJev = leavesOutJev,
        )
        updateDestination(tree) {
            it.copy(pending = newAttempt, attempt = if (retention != null) BackupAttempt.Interrupted else it.attempt)
        }
        val document = documents.create(tree, newAttempt.pendingName)
        val pending = newAttempt.copy(uri = document.toString())
        updateDestination(tree) { it.copy(pending = pending) }
        documents.write(document).use { output ->
            stage.inputStream().use { it.copyTo(output) }
        }
        require(backupFingerprint(documents.read(document)) == pending.fingerprint) {
            "The provider returned different backup bytes after writing"
        }
        coroutineContext.ensureActive()
        if (!stillAdmitted()) {
            recoverPending(tree)
            return null
        }
        check(documents.list(tree).none { it.name == pending.finalName }) { "The backup name already exists" }
        updateDestination(tree) { it.copy(pending = pending.copy(publishing = true)) }
        val published = documents.rename(tree, document, pending.finalName)
        val metadata = documents.metadata(published)
        val verified = verifyPublication(pending, metadata)
            ?: throw IOException("The published backup could not be verified")
        recordPublication(tree, pending, verified)
        return verified
    }

    /** Reconcile an interrupted rename by its unique name and the journaled fingerprint. */
    private fun recoverPending(tree: Uri): Int? {
        val pending = destination(tree).pending ?: return null
        val children = documents.list(tree)
        if (pending.publishing) {
            val finals = children.filter { it.name == pending.finalName }
            if (finals.size > 1) {
                // A duplicate name makes ownership impossible to establish safely.
                retireFailedPublication(tree, pending)
                return null
            }
            val final = finals.singleOrNull()
            val verified = verifyPublication(pending, final)
            if (verified != null) {
                recordPublication(tree, pending, verified)
                return pending.retention
            }
            if (final != null && final.mimeType != SafBackupDocuments.JSON_MIME) {
                val owned = PublishedBackup(
                    pending.id, final.uri.toString(), final.name, pending.writtenAtMillis, pending.fingerprint,
                )
                if (matches(owned)) {
                    try {
                        documents.delete(final.uri)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Retiring below bounds cleanup to one attempt.
                    }
                }
            }
            if (final != null) {
                retireFailedPublication(tree, pending)
                return null
            }
        }
        val partial = children.singleOrNull { child ->
            child.name == pending.pendingName && (pending.uri == null || child.uri.toString() == pending.uri)
        }
        if (partial != null) {
            // A provider may refuse cleanup. The pending name stays outside the available backups.
            runCatching { documents.delete(partial.uri) }
        }
        updateDestination(tree) { it.copy(pending = null) }
        return null
    }

    private fun retireFailedPublication(tree: Uri, pending: PendingBackup) {
        updateDestination(tree) {
            it.copy(
                pending = null,
                attempt = if (pending.retention != null) BackupAttempt.StorageFailure else it.attempt,
            )
        }
    }

    private fun verifyPublication(
        pending: PendingBackup,
        document: SafBackupDocuments.SafDocument?,
    ): PublishedBackup? {
        if (document == null || document.name != pending.finalName || document.mimeType != SafBackupDocuments.JSON_MIME) {
            return null
        }
        val verified = PublishedBackup(
            pending.id, document.uri.toString(), document.name, pending.writtenAtMillis, pending.fingerprint,
            pending.leavesOutJev,
        )
        return verified.takeIf(::matches)
    }

    private fun recordPublication(tree: Uri, pending: PendingBackup, file: PublishedBackup) {
        updateDestination(tree) {
            it.copy(
                pending = null,
                verified = it.verified + file,
                lastVerifiedAt = maxOf(it.lastVerifiedAt ?: file.writtenAtMillis, file.writtenAtMillis),
                attempt = if (pending.retention != null) BackupAttempt.RetentionIncomplete else it.attempt,
            )
        }
    }

    private suspend fun prune(tree: Uri, limit: Int, stillAdmitted: suspend () -> Boolean) {
        if (!stillAdmitted()) return
        val candidates = try {
            available(tree)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return // The publication record already shows that cleanup is incomplete.
        }
        var complete = true
        val newerFirst = candidates.filter { file ->
            try {
                matches(file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                complete = false
                false
            }
        }
        for (file in newerFirst.drop(limit).asReversed()) {
            coroutineContext.ensureActive()
            if (!stillAdmitted()) return
            val deleted = try {
                val uri = file.uri.toUri()
                matches(file) && documents.delete(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (deleted) updateDestination(tree) { it.copy(verified = it.verified - file) }
            else complete = false
        }
        updateDestination(tree) {
            it.copy(attempt = if (complete) BackupAttempt.Saved else BackupAttempt.RetentionIncomplete)
        }
    }

    private fun available(tree: Uri): List<PublishedBackup> {
        val verified = destination(tree).verified
        if (verified.isEmpty()) return emptyList()
        val children = documents.list(tree).associateBy { it.uri.toString() }
        return verified.asReversed().filter { file ->
            val document = children[file.uri]
            document?.name == file.fileName && document.mimeType == SafBackupDocuments.JSON_MIME
        }.sortedByDescending { it.writtenAtMillis }
    }

    private fun matches(file: PublishedBackup): Boolean = try {
        backupFingerprint(documents.read(file.uri.toUri())) == file.fingerprint
    } catch (_: StreamLimitExceededException) {
        false
    } catch (_: FileNotFoundException) {
        false
    }

    private fun recordFailure(tree: Uri, failure: Exception) {
        val attempt = when {
            failure is InvalidBackupException || failure is StreamLimitExceededException -> BackupAttempt.InvalidBackup
            generateSequence<Throwable>(failure) { it.cause }.any {
                (it is ErrnoException && it.errno in setOf(OsConstants.ENOSPC, OsConstants.EDQUOT)) ||
                    it.message?.contains("no space left", ignoreCase = true) == true
            } -> BackupAttempt.OutOfSpace
            else -> BackupAttempt.StorageFailure
        }
        updateDestination(tree) { it.copy(attempt = attempt) }
    }

    private suspend fun <T> locked(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    private fun destination(tree: Uri): DestinationBackups =
        readIndex().destinations[tree.toString()] ?: DestinationBackups()

    private fun updateDestination(tree: Uri, transform: (DestinationBackups) -> DestinationBackups) {
        val index = readIndex()
        val key = tree.toString()
        val updated = transform(index.destinations[key] ?: DestinationBackups())
        writeIndex(index.copy(destinations = index.destinations + (key to updated)))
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
private data class BackupIndex(
    val selection: FolderSelection? = null,
    val destinations: Map<String, DestinationBackups> = emptyMap(),
)

@Serializable
private data class FolderSelection(val uri: String, val name: String)

@Serializable
private data class DestinationBackups(
    val verified: List<PublishedBackup> = emptyList(),
    val pending: PendingBackup? = null,
    val lastVerifiedAt: Long? = null,
    val attempt: BackupAttempt? = null,
    val migrationNeedsAttention: Boolean = false,
)

@Serializable
private data class PublishedBackup(
    val id: String,
    val uri: String,
    val fileName: String,
    val writtenAtMillis: Long,
    val fingerprint: String,
    val leavesOutJev: Boolean = false,
) {
    fun entry() = BackupEntry(id, fileName, writtenAtMillis, leavesOutJev = leavesOutJev)
}

@Serializable
private data class PendingBackup(
    val id: String,
    val writtenAtMillis: Long,
    val fingerprint: String,
    val retention: Int?,
    val uri: String? = null,
    val publishing: Boolean = false,
    val leavesOutJev: Boolean = false,
) {
    val pendingName get() = "Backlogium-pending-$id.pending"
    val finalName get() = "Backlogium-backup-${BACKUP_TIMESTAMP.format(Instant.ofEpochMilli(writtenAtMillis))}-$id.json"
}

private class InvalidBackupException : IOException()

private val BACKUP_TIMESTAMP =
    DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss.SSS'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)
