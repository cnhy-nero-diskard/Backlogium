package com.example.backlogium.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.example.backlogium.domain.TagLookupWork
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queues the tag lookup as one unique job. It is separate from the Store genre chain because the
 * player can turn it off, and one run covers every game that is due.
 */
@Singleton
class TagEnrichmentScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    private val jobs: Flow<List<WorkInfo>>
        get() = workManager.getWorkInfosForUniqueWorkFlow(TagEnrichmentWorker.UNIQUE_WORK_NAME)

    val work: Flow<TagLookupWork> get() = jobs.map(::tagLookupWork).distinctUntilChanged()

    /** Starts over, which also ends a lookup for the previously chosen source. */
    fun restart() = enqueue(ExistingWorkPolicy.REPLACE)

    /**
     * Starts now, or right after a running lookup, which may already be past the new work. A break
     * that the source asked for is ended early only with [skipBreak].
     */
    suspend fun startNext(skipBreak: Boolean) {
        val current = jobs.first()
        // The job after the break looks for due games when it starts, so it covers the new work too.
        if (!skipBreak && current.any { it.waitsForBreak }) return
        val isRunning = current.any { it.state == WorkInfo.State.RUNNING }
        enqueue(if (isRunning) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE)
    }

    /** For the running lookup, when its source asked for a break. */
    fun continueAfter(waitMillis: Long) = enqueue(ExistingWorkPolicy.APPEND_OR_REPLACE, waitMillis)

    /** Leaves a running lookup alone, because it also picks up games added in the meantime. */
    fun ensureEnqueued() = enqueue(ExistingWorkPolicy.KEEP)

    fun cancel() {
        workManager.cancelUniqueWork(TagEnrichmentWorker.UNIQUE_WORK_NAME)
    }

    private fun enqueue(policy: ExistingWorkPolicy, waitMillis: Long = 0) {
        val request = OneTimeWorkRequestBuilder<TagEnrichmentWorker>()
            .setInitialDelay(waitMillis, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS,
            )
            .build()
        workManager.enqueueUniqueWork(TagEnrichmentWorker.UNIQUE_WORK_NAME, policy, request)
    }
}

/** Only [TagEnrichmentScheduler.continueAfter] sets a delay. Once the job has run, the break is over. */
private val WorkInfo.waitsForBreak: Boolean
    get() = !state.isFinished && initialDelayMillis > 0 && runAttemptCount == 0

private fun tagLookupWork(infos: List<WorkInfo>): TagLookupWork {
    val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
    return when {
        running != null -> TagLookupWork.Running(
            done = running.progress.getInt(TagEnrichmentWorker.KEY_DONE, 0),
            total = running.progress.getInt(TagEnrichmentWorker.KEY_TOTAL, 0),
        )
        infos.any { !it.state.isFinished } -> TagLookupWork.Waiting
        else -> TagLookupWork.Idle
    }
}
