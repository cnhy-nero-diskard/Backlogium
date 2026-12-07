package com.example.backlogium.work

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.hltb.HltbDatasetUpdateStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HltbDatasetAvailabilitySchedulerTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun savedOptInKeepsOneDailyNetworkConstrainedJobAndTurningItOffCancels() = runTest {
        val context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context, Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        try {
            val preferences = PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("dataset.preferences_pb") }
            val store = HltbDatasetUpdateStore(preferences)
            val scheduler = HltbDatasetAvailabilityScheduler(context, store)
            val manager = WorkManager.getInstance(context)
            fun jobs() = manager.getWorkInfosForUniqueWork(HltbDatasetAvailabilityScheduler.UNIQUE_WORK_NAME).get()

            scheduler.reconcile()
            assertFalse(store.dailyEnabled.first())
            assertTrue(jobs().isEmpty())

            scheduler.setEnabled(true)
            val scheduled = jobs().single()
            assertEquals(NetworkType.CONNECTED, scheduled.constraints.requiredNetworkType)
            assertEquals(86_400_000L, scheduled.periodicityInfo?.repeatIntervalMillis)

            val restarted = HltbDatasetUpdateStore(preferences)
            HltbDatasetAvailabilityScheduler(context, restarted).reconcile()
            assertTrue(restarted.dailyEnabled.first())
            assertEquals(scheduled.id, jobs().single().id)

            scheduler.setEnabled(false)
            assertFalse(restarted.dailyEnabled.first())
            assertEquals(WorkInfo.State.CANCELLED, jobs().single().state)
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }
}
