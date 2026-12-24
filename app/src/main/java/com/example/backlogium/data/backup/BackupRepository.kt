package com.example.backlogium.data.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.di.ApplicationScope
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.TagSource
import com.example.backlogium.work.SteamSyncCoordinator
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.work.SyncScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/**
 * What an import resolved in the recovery domain, for the shared import-result summary channel
 * (tasks 8.6). Aggregates are still recomputed from raw data; this only surfaces the reports and
 * the count of what was written so a caller can distinguish a clean merge from an ambiguous one.
 */
data class BackupImportSummary(
    val recoveryConflicts: List<RecoveryMergeConflict>,
    val recoveryWarnings: List<RecoveryMergeWarning>,
    val importedObservations: Int,
    val importedContributions: Int,
) {
    val isClean: Boolean get() = recoveryConflicts.isEmpty()
}

/** The outcome of reading a candidate backup file/snapshot, before any merge happens. */
sealed interface ParsedBackup {
    data class Valid(val file: BackupFile) : ParsedBackup

    /** Not valid JSON, or an unsupported/unrecognized [BackupFile.formatVersion]. */
    data object InvalidFormat : ParsedBackup

    /** Decoded but semantically invalid — see [BackupValidator] for what was checked. */
    data class Invalid(val problems: List<BackupValidationProblem>) : ParsedBackup

    /** Refused before the payload was materialized (tasks.md 4). */
    data class TooLarge(val limitBytes: Long, val actualBytes: Long) : ParsedBackup
}

/**
 * Single entry point for every backup/restore trigger (design.md decision 4): manual
 * export/import via SAF, the automatic rolling snapshot, and restoring a listed snapshot all go
 * through this repository, and every import/restore shares the one [BackupMergeEngine].
 */
@Singleton
class BackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
    private val exportMapper: BackupExportMapper,
    private val mergeEngine: BackupMergeEngine,
    private val settings: SettingsDataStore,
    private val credentials: CredentialsProvider,
    private val time: TimeProvider,
    private val syncScheduler: SyncScheduler,
    private val derivedStateWrites: DerivedStateWriteCoordinator,
    private val liveStatusRepository: LiveStatusRepository,
    private val syncCoordinator: SteamSyncCoordinator,
    private val portable: PortableBackupStore,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : BackupExportGateway, ScheduledBackupGateway {
    private val shareCache = BackupShareCache(context)
    val backupStatus = portable.status

    suspend fun selectBackupFolder(uri: Uri?, grantFlags: Int): BackupFolderAccess? {
        val result = portable.selectFolder(uri, grantFlags)
        if (result == BackupFolderAccess.Ready) {
            portable.refresh()
            resumeLegacyBackupMigration()
        }
        return result
    }

    suspend fun refreshBackups() = portable.refresh()

    fun resumeLegacyBackupMigration() {
        applicationScope.launch {
            try {
                withContext(Dispatchers.IO) { shareCache.cleanExpired(time.nowMillis()) }
                portable.migrateLegacy()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Timber.w("Backup migration could not be resumed")
            }
        }
    }

    /** Export to a user-chosen SAF destination. Independent of the auto-snapshot toggle. */
    @OptIn(ExperimentalSerializationApi::class)
    override suspend fun exportTo(uri: Uri): BackupExport = withContext(Dispatchers.IO) {
        val complete = exportMapper.buildExport()
        val withoutJev = complete.withoutJevIfTooLarge(json)
        context.contentResolver.openOutputStream(uri)?.use { output ->
            json.encodeToStream(BackupFile.serializer(), withoutJev ?: complete, output)
        }
            ?: error("Unable to open $uri for writing")
        if (withoutJev == null) BackupExport.COMPLETE else BackupExport.WITHOUT_JEV_ANSWERS
    }

    /**
     * Read and validate a SAF-picked file without modifying any data. The reported size is
     * checked first, but a resolver-reported size is metadata, not a guarantee — the read itself
     * is bounded so an absent or understated size cannot defeat the limit (tasks.md 4.2).
     *
     * Stage a bounded copy in private cache for two streaming passes: version/provenance preflight
     * and typed decode. Neither pass materializes the entire JSON as a string or object tree, and
     * the temporary copy is removed even when either pass fails.
     */
    suspend fun parseFrom(uri: Uri): ParsedBackup = withContext(Dispatchers.IO) {
        val reportedSize = context.contentResolver.querySize(uri)
        if (reportedSize != null && reportedSize > MAX_IMPORT_BYTES) {
            return@withContext ParsedBackup.TooLarge(MAX_IMPORT_BYTES, reportedSize)
        }
        val stream = context.contentResolver.openInputStream(uri) ?: return@withContext ParsedBackup.InvalidFormat
        stream.use { parseStream(it) }
    }

    private suspend fun parseStream(stream: InputStream): ParsedBackup {
        val temporary = File.createTempFile("backup-import-", ".json", context.cacheDir)
        try {
            copyBoundedBackup(stream, temporary)
            return parseStagedBackup(json, temporary)
        } catch (failure: StreamLimitExceededException) {
            return ParsedBackup.TooLarge(MAX_IMPORT_BYTES, failure.bytesReadAtLeast)
        } catch (_: IOException) {
            return ParsedBackup.InvalidFormat
        } finally {
            temporary.delete()
        }
    }

    /** Restore shares the manual import preflight and never merges during inspection. */
    suspend fun parseStoredBackup(entry: BackupEntry): ParsedBackup = try {
        portable.readEntry(entry) { input, _ -> parseStream(input) } ?: ParsedBackup.InvalidFormat
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        ParsedBackup.InvalidFormat
    }

    /** Prepare an independent copy so later retention or lost folder access cannot break delivery. */
    suspend fun prepareShare(entry: BackupEntry): Uri? = withContext(Dispatchers.IO) {
        try {
            shareCache.prepare(backupFileName(entry.writtenAtMillis), time.nowMillis()) { target ->
                portable.readEntry(entry) { input, fingerprint ->
                    copyBoundedBackup(input, target)
                    (fingerprint == null || backupFingerprint(target.inputStream()) == fingerprint) &&
                        parseStagedBackup(json, target) is ParsedBackup.Valid
                } == true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /** The signed-in account's SteamID64, or null while unconfigured. */
    suspend fun currentSteamId(): String? = credentials.currentCredentials()?.steamId

    /** Whether [file]'s recorded identity differs from the signed-in account. Warn, don't block. */
    suspend fun isMismatched(file: BackupFile): Boolean {
        val current = currentSteamId() ?: return false
        return isCrossAccountBackup(current, file.identity.steamId64)
    }

    /** Merge a validated file into the local database — the one import/restore code path. */
    suspend fun importBackup(file: BackupFile): BackupImportSummary {
        require(BackupValidator.validate(file) is BackupValidationResult.Valid) { "Invalid backup" }
        val summary = syncCoordinator.withLock {
            derivedStateWrites.withLock {
                val rules = settings.ruleConfigWithVersionFlow.first()
                // The merge's authoritative hidden-set replacement must share the visibility ordering
                // with normal hide/unhide writes: it commits while holding the live-state mutex (via
                // mutateHiddenSetAndReconcile), so an older live projection holding that mutex cannot
                // be interleaved with — it either commits fully before the hidden row lands, or blocks
                // until after the restore has committed and reconciled. Committing the hidden row
                // outside the mutex and reconciling afterward leaves a window where the older
                // projection resumes with a stale hidden read and emits the now-hidden game. The mutex
                // is held only across the raw-data transaction, never across the gamification
                // recompute that follows. The outer sync barrier keeps a Steam/account-reset commit
                // from making the recovery merge plan stale before its Room transaction begins.
                val holdJev = settings.tagSourceFlow.first() == TagSource.JEV
                val rawSummary = liveStatusRepository.mutateHiddenSetAndReconcile {
                    mergeEngine.mergeRawWithLockHeld(file, holdJev)
                }
                mergeEngine.recomputeAfterMerge(file, rules.config, rules.version)
                rawSummary
            }
        }
        // Restore supplies only unlocked achievements and no per-game metadata, so a restored
        // library reads as entirely unfetched. Kick off a deferred reconciliation pass to
        // converge the cold tier as soon as conditions allow rather than waiting a week.
        syncScheduler.reconcileNow(force = false)
        return BackupImportSummary(
            recoveryConflicts = summary.conflicts,
            recoveryWarnings = summary.warnings,
            importedObservations = summary.importedObservations,
            importedContributions = summary.importedContributions,
        )
    }

    suspend fun deleteStoredBackup(entry: BackupEntry): Boolean = portable.deleteEntry(entry)

    /**
     * Write an automatic snapshot if enabled and due (design.md decision 4). Hooked into
     * [com.example.backlogium.work.SteamSyncWorker]'s success path, not a separate scheduler —
     * the throttle/retention checks are cheap guards at the point of writing.
     */
    override suspend fun afterSuccessfulSync(steamId: String, isAccountActive: suspend () -> Boolean) {
        val config = settings.autoSnapshotSettingsFlow.first()
        portable.writeScheduled(
            enabled = config.enabled,
            now = time.nowMillis(),
            intervalMillis = config.intervalHours * 3_600_000L,
            retention = config.retentionCount,
            isAccountActive = isAccountActive,
        ) {
            exportMapper.buildExport().also { backup ->
                check(backup.identity.steamId64 == steamId || !isAccountActive()) {
                    "The exported backup did not match the sync account"
                }
            }
        }
    }

    companion object {
        /**
         * Justified worst case (tasks.md 4.1), for a deliberately extreme account:
         *
         * - 5,000 owned games × ~80 B  ≈ 0.4 MB
         * - 20,000 unlocked achievements × ~200 B ≈ 4.0 MB
         * - 10 years of sessions at 5/day (18,250) × ~130 B ≈ 2.4 MB
         * - 3,650 daily-progress rows × ~90 B ≈ 0.3 MB
         * - 5,000 HLTB rows × ~150 B ≈ 0.8 MB
         * - computed rollups (xpPerGame + xpTimeline) ≈ 0.6 MB
         * - 5,000 Jev answers × ~840 B ≈ 4.2 MB
         *
         * ≈ 12.7 MB total. 32 MiB is more than 2.5 times that, for whitespace, longer names and
         * growth, most of all in playtime recovery. If only Jev's answers would exceed it, a backup
         * leaves them out ([withoutJevIfTooLarge]).
         *
         * This is deliberately far below the previous 256 MB. Even streaming the parse, the
         * decoded object graph is a multiple of the wire size, and Android heaps are small — a
         * limit that only bounds the file while permitting an OOM during decode is not a limit.
         */
        const val MAX_IMPORT_BYTES: Long = 32L * 1024 * 1024
    }
}

/** Pure cross-account warning predicate; importing still remains an explicit, permitted merge. */
internal fun isCrossAccountBackup(currentSteamId: String?, backupSteamId: String): Boolean =
    !currentSteamId.isNullOrBlank() && backupSteamId.isNotBlank() && currentSteamId != backupSteamId

/** Raised by [BoundedInputStream] when a read would carry it past its limit. */
internal class StreamLimitExceededException(val bytesReadAtLeast: Long) :
    java.io.IOException("backup exceeds the maximum supported size")

/**
 * Fails the read as soon as the stream passes [maxBytes], so the limit holds no matter what the
 * content resolver reported — an absent or understated size cannot smuggle a larger payload past
 * it, and nothing beyond the bound is ever buffered (tasks.md 4.2).
 */
internal class BoundedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Long,
) : InputStream() {
    private var readSoFar = 0L

    private fun countOrThrow(bytes: Int): Int {
        if (bytes > 0) {
            readSoFar += bytes
            if (readSoFar > maxBytes) throw StreamLimitExceededException(readSoFar)
        }
        return bytes
    }

    override fun read(): Int = delegate.read().also { if (it >= 0) countOrThrow(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = countOrThrow(delegate.read(b, off, len))

    override fun available(): Int = delegate.available()

    override fun close() = delegate.close()
}

internal fun android.content.ContentResolver.querySize(uri: Uri): Long? =
    query(uri, arrayOf(OpenableColumns.SIZE), null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIndex >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIndex)) {
            cursor.getLong(sizeIndex)
        } else {
            null
        }
    }

