package com.example.backlogium.data.backup

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Epoch-millis <-> ISO-8601 string conversion at the backup format's boundary, so every
 * timestamp in a [BackupFile] is human/LLM-legible rather than a bare epoch value (design.md
 * decision 1).
 */
internal fun Long.toIso8601(): String = Instant.ofEpochMilli(this).toString()

internal fun String.iso8601ToEpochMilli(): Long = Instant.parse(this).toEpochMilli()

private val fileTimestamp =
    DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss'_UTC'", Locale.ROOT).withZone(ZoneOffset.UTC)

internal fun backupFileName(writtenAtMillis: Long): String =
    "Backlogium-backup-${fileTimestamp.format(Instant.ofEpochMilli(writtenAtMillis))}.json"
