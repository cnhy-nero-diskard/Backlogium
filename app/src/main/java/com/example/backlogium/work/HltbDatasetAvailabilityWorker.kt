package com.example.backlogium.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.backlogium.data.hltb.HltbDatasetAvailabilityNotifier
import com.example.backlogium.data.repo.HltbDatasetRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class HltbDatasetAvailabilityWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: HltbDatasetRepository,
    private val notifier: HltbDatasetAvailabilityNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        repository.checkDailyAvailability(notifier::post)
        return Result.success()
    }
}
