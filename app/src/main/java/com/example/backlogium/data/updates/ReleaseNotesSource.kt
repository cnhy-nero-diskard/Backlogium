package com.example.backlogium.data.updates

import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun GitHubReleaseApi.loadStructuredNotes(entry: ReleaseHistoryEntry): ReleaseHistoryEntry {
    val url = entry.structuredNotesUrl ?: return entry
    val notes = try {
        val response = structuredNotes(url)
        if (response.isSuccessful) {
            val raw = response.body()?.use { body ->
                withContext(Dispatchers.IO) {
                    if (body.contentLength() > ReleaseNotesContract.MAX_DOWNLOAD_BYTES) null
                    else body.byteStream().readBoundedReleaseNotes()
                }
            }
            raw?.let { parseStructuredReleaseNotes(it, entry.tag) }
        } else {
            response.errorBody()?.close()
            null
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }
    return entry.copy(structuredNotes = notes ?: entry.structuredNotes, notesRetryable = notes == null)
}

internal fun InputStream.readBoundedReleaseNotes(): String? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray().toString(Charsets.UTF_8)
        if (output.size() + count > ReleaseNotesContract.MAX_DOWNLOAD_BYTES) return null
        output.write(buffer, 0, count)
    }
}
