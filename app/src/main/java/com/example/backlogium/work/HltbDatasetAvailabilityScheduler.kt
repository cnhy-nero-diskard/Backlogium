package com.example.backlogium.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.backlogium.data.hltb.HltbDatasetUpdateStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HltbDatasetAvailabilityScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: HltbDatasetUpdateStore,
) {
    private val scheduling = Mutex()

    suspend fun setEnabled(enabled: Boolean) = scheduling.withLock {
        store.setDailyEnabled(enabled)
        reconcileWork(enabled)
    }

    suspend fun reconcile() = scheduling.withLock { reconcileWork(store.dailyEnabled.first()) }

    private fun reconcileWork(enabled: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<HltbDatasetAvailabilityWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            manager.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "hltb_dataset_availability"
    }
}
