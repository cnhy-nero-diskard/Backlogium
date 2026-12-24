package com.example.backlogium.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.JevTagLookup
import com.example.backlogium.data.repo.SteamTagLookup
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagSource
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Looks up missing and outdated tags from the chosen source. Does nothing while tags are off. */
@HiltWorker
class TagEnrichmentWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val tags: GameTagRepository,
    private val steam: SteamTagLookup,
    private val jev: JevTagLookup,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val source = tags.source.first()
        var waitMillis: Long? = null
        val result = try {
            when (source) {
                TagSource.STEAM -> steam.run(::report)
                TagSource.JEV -> jev.run(::report).also { waitMillis = it.waitMillis }.result
                TagSource.OFF -> TagLookupResult.STOPPED
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return Result.retry()
        }
        tags.recordLookup(source, result)
        if (!result.isTemporary) return Result.success()
        // Retrying would come back after WorkManager's own delay, which can be shorter than requested.
        val wait = waitMillis ?: return Result.retry()
        tags.continueLookupAfter(wait)
        return Result.success()
    }

    private suspend fun report(done: Int, total: Int) =
        setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))

    companion object {
        const val UNIQUE_WORK_NAME = "game_tag_enrichment"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
    }
}
