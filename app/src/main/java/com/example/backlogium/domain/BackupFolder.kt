package com.example.backlogium.domain

enum class BackupFolderAccess {
    NotConfigured,
    Ready,
    PermissionLost,
    Missing,
    Unavailable,
    Unsupported,
}

data class BackupFolder(
    val access: BackupFolderAccess = BackupFolderAccess.NotConfigured,
    val name: String? = null,
)
