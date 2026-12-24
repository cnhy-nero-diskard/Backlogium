package com.example.backlogium.domain

enum class BackupAttempt {
    Saved,
    RetentionIncomplete,
    Interrupted,
    OutOfSpace,
    InvalidBackup,
    StorageFailure,
}

data class BackupEntry(
    val id: String,
    val fileName: String,
    val writtenAtMillis: Long,
    val isPrivate: Boolean = false,
    /** Jev's saved answers are missing, because the backup would be too large to import with them. */
    val leavesOutJev: Boolean = false,
)

data class BackupStatus(
    val folder: BackupFolder = BackupFolder(),
    val entries: List<BackupEntry> = emptyList(),
    val lastVerifiedAt: Long? = null,
    val attempt: BackupAttempt? = null,
    val migration: BackupMigration = BackupMigration.Idle,
)

enum class BackupMigration { Idle, Pending, Copying, NeedsAttention }
