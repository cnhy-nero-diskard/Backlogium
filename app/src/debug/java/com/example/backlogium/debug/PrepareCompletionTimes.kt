package com.example.backlogium.debug

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.util.Log
import androidx.core.os.bundleOf
import com.example.backlogium.data.repo.HltbDatasetCheckResult
import com.example.backlogium.data.repo.HltbDatasetRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Prepares the debug installation's estimates before run-on-device launches the activity. */
class PrepareCompletionTimes : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        waitForIdleSync()
        val result = try {
            val repository = EntryPointAccessors.fromApplication<CompletionTimesEntryPoint>(targetContext)
                .hltbDatasetRepository()
            runBlocking {
                withTimeout(90_000L) {
                    val installed = repository.appliedState.first()
                    if (installed != null) HltbDatasetCheckResult.UpToDate(installed)
                    else repository.checkAndApply()
                }
            }
        } catch (_: TimeoutCancellationException) {
            return reportFailure("Timed out preparing completion times.")
        } catch (failure: Exception) {
            Log.e("PrepareCompletionTimes", "Debug dataset preparation failed", failure)
            return reportFailure("Could not prepare completion times. See PrepareCompletionTimes in Logcat.")
        }

        when (result) {
            is HltbDatasetCheckResult.Applied -> reportSuccess("applied", result.dataset.datasetVersion)
            is HltbDatasetCheckResult.UpToDate -> {
                val installed = result.dataset ?: return reportFailure("No published dataset is available.")
                reportSuccess("already_installed", installed.datasetVersion)
            }
            is HltbDatasetCheckResult.Failed -> reportFailure(result.message)
        }
    }

    private fun reportSuccess(status: String, version: Long) {
        finish(Activity.RESULT_OK, bundleOf("completion_times" to status, "dataset_version" to version))
    }

    private fun reportFailure(message: String) {
        finish(Activity.RESULT_CANCELED, bundleOf("completion_times" to "failed", "message" to message))
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CompletionTimesEntryPoint {
    fun hltbDatasetRepository(): HltbDatasetRepository
}
