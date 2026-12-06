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
    target.outputStream().use { raw ->
        val limited = object : OutputStream() {
            private var bytesWritten = 0L

            private fun count(bytes: Int) {
                bytesWritten += bytes
                if (bytesWritten > BackupRepository.MAX_IMPORT_BYTES) {
                    throw StreamLimitExceededException(bytesWritten)
                }
            }

            override fun write(value: Int) {
                count(1)
                raw.write(value)
            }

            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                count(length)
                raw.write(bytes, offset, length)
            }
        }
        json.encodeToStream(BackupFile.serializer(), file, limited)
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
