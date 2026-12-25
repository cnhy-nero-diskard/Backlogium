package com.example.backlogium.data.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream

internal suspend fun copyBoundedBackup(source: InputStream, target: File) {
    val input = BoundedInputStream(source, BackupRepository.MAX_IMPORT_BYTES)
    target.outputStream().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count == -1) break
            output.write(buffer, 0, count)
        }
    }
}

@OptIn(ExperimentalSerializationApi::class)
internal fun writeBoundedBackup(json: Json, file: BackupFile, target: File) {
    target.outputStream().use { json.encodeToStream(BackupFile.serializer(), file, ImportLimitedStream(it)) }
}

/**
 * The same backup without Jev's answers if they alone make it too large to import, otherwise null.
 * The answers are an extra and must not cost the player their play history, which nothing else can
 * bring back.
 */
internal fun BackupFile.withoutJevIfTooLarge(json: Json): BackupFile? {
    if (jevAnswers.isEmpty() || isWithinImportLimit(json)) return null
    return copy(jevAnswers = emptyList()).takeIf { it.isWithinImportLimit(json) }
}

@OptIn(ExperimentalSerializationApi::class)
private fun BackupFile.isWithinImportLimit(json: Json): Boolean = try {
    json.encodeToStream(BackupFile.serializer(), this, ImportLimitedStream(OutputStream.nullOutputStream()))
    true
} catch (_: StreamLimitExceededException) {
    false
}

/** Fails as soon as more is written than an import accepts. */
private class ImportLimitedStream(private val target: OutputStream) : OutputStream() {
    private var bytesWritten = 0L

    override fun write(value: Int) {
        count(1)
        target.write(value)
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        count(length)
        target.write(bytes, offset, length)
    }

    private fun count(bytes: Int) {
        bytesWritten += bytes
        if (bytesWritten > BackupRepository.MAX_IMPORT_BYTES) throw StreamLimitExceededException(bytesWritten)
    }
}

@OptIn(ExperimentalStdlibApi::class)
internal fun backupFingerprint(source: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bounded = BoundedInputStream(source, BackupRepository.MAX_IMPORT_BYTES)
    DigestInputStream(bounded, digest).use { input ->
        input.copyTo(OutputStream.nullOutputStream())
    }
    return digest.digest().toHexString()
}

internal fun parseStagedBackup(json: Json, source: File): ParsedBackup {
    if (source.length() > BackupRepository.MAX_IMPORT_BYTES) {
        return ParsedBackup.TooLarge(BackupRepository.MAX_IMPORT_BYTES, source.length())
    }
    val file = BackupVersionedDecoder.decode(json, source) ?: return ParsedBackup.InvalidFormat
    return when (val result = BackupValidator.validate(file)) {
        is BackupValidationResult.Valid -> ParsedBackup.Valid(result.file)
        is BackupValidationResult.Invalid -> ParsedBackup.Invalid(result.problems)
    }
}
