package com.example.backlogium.work

import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.updates.UpdateCheckPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UpdateSchedulerTest {
    @Test
    fun onlyReleaseBuildsKeepOneDailyNetworkConstrainedCheck() {
        val context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        try {
            val work = WorkManager.getInstance(context)
            val scheduler = UpdateScheduler(context)
            fun infos() = work.getWorkInfosForUniqueWork(UpdateCheckWorker.UNIQUE_NAME).get()

            scheduler.ensurePeriodicUpdateCheck()
            assertTrue(infos().isEmpty())

            scheduler.ensurePeriodicUpdateCheck(eligible = true)
            val request = infos().single()
            UpdateScheduler(context).ensurePeriodicUpdateCheck(eligible = true)
            assertEquals(request.id, infos().single().id)
            assertEquals(NetworkType.CONNECTED, request.constraints.requiredNetworkType)
            assertEquals(UpdateCheckPolicy.AUTOMATIC_INTERVAL_MILLIS, request.periodicityInfo?.repeatIntervalMillis)
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }
}
