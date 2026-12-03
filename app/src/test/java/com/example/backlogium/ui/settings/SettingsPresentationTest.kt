package com.example.backlogium.ui.settings

import com.example.backlogium.R
import com.example.backlogium.data.repo.CloudConfigurationResult
import com.example.backlogium.data.repo.CloudReadFailure
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.work.SteamAssetDownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPresentationTest {
    @Test
    fun inventory_mapsEverySectionOperationDialogAndBusyStateExactlyOnce() {
        assertTrue(settingsInventoryIssues().toString(), settingsInventoryIssues().isEmpty())
        assertEquals(SettingsSection.entries.size, SETTINGS_INVENTORY.size)
        assertEquals(SettingsSection.entries.toSet(), SETTINGS_INVENTORY.map { it.section }.toSet())
    }

    @Test
    fun steamHistoryResetIsDisabledOnlyWhileAnAppliedCloudTransferNeedsUndo() {
        assertFalse(historyImportResetEnabled(imported = true, importing = false, cloudTransferApplied = true))
        assertFalse(historyImportResetEnabled(imported = true, importing = true, cloudTransferApplied = false))
        assertFalse(historyImportResetEnabled(imported = false, importing = false, cloudTransferApplied = false))
        assertTrue(historyImportResetEnabled(imported = true, importing = false, cloudTransferApplied = false))
    }

    private val healthy = SettingsUiState(loading = false, configured = true)

    @Test
    fun healthyAndLoadingHaveNoResolvedStatus() {
        for (group in SettingsGroup.entries) {
            assertNull(group.status(healthy, true))
            assertNull(group.status(SettingsUiState(), true))
        }
    }

    @Test
    fun statusesBelongToTheirCanonicalPages() {
        val error = SettingsResultSeverity.ERROR
        val cases = listOf(
            Triple(SettingsGroup.STEAM_ACCOUNT, healthy.copy(configured = false), R.string.settings_summary_account_connect),
            Triple(SettingsGroup.SYNCHRONIZATION, healthy.copy(isSyncing = true), R.string.settings_summary_account_syncing),
            Triple(SettingsGroup.SYNCHRONIZATION, healthy.copy(isSyncing = true, lastSyncError = "private"), R.string.settings_summary_account_sync_failed),
            Triple(SettingsGroup.SYNCHRONIZATION, healthy.copy(cloudHealthy = false), R.string.settings_review_sync),
            Triple(
                SettingsGroup.SYNCHRONIZATION,
                healthy.copy(cloudReaderStatus = CloudReaderStatus(
                    CloudReaderAction.VERIFY,
                    SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_credential_rejected)),
                )),
                R.string.settings_review_sync,
            ),
            Triple(SettingsGroup.SYNCHRONIZATION, healthy.copy(cloudPresenceRefilingMessageSeverity = error), R.string.settings_review_sync),
            Triple(SettingsGroup.STORAGE, healthy.copy(steamAssetStatus = SteamAssetDownloadStatus.FAILED), R.string.settings_review_assets),
            Triple(SettingsGroup.COMPLETION_TIMES, healthy.copy(hltbDatasetCheckSeverity = error), R.string.settings_review_completion),
            Triple(SettingsGroup.COMPLETION_TIMES, healthy.copy(hltbContributionSeverity = error), R.string.settings_review_completion),
            Triple(SettingsGroup.ABOUT, healthy.copy(updateCheckSeverity = error), R.string.settings_summary_account_update_check_failed),
            Triple(SettingsGroup.LIBRARY, healthy.copy(manualSharedGameBusy = true), R.string.settings_summary_gameplay_checking),
            Triple(SettingsGroup.ADVANCED, healthy.copy(draft = healthy.draft.with(RuleField.LEVEL_BASE, "0")), R.string.settings_summary_advanced_invalid),
            Triple(SettingsGroup.ADVANCED, healthy.copy(draft = healthy.draft.with(RuleField.LEVEL_BASE, "234")), R.string.settings_summary_advanced_review),
        )
        for ((page, state, status) in cases) {
            assertEquals(SettingsText(status), page.status(state, true))
            assertTrue(SettingsGroup.entries.filterNot { it == page }.all { it.status(state, true) == null })
        }
        assertNull(SettingsGroup.STORAGE.status(healthy.copy(steamAssetStatus = SteamAssetDownloadStatus.CANCELLED), true))
        assertNull(SettingsGroup.SYNCHRONIZATION.status(healthy.copy(cloudHealthy = true, cloudLastFailureAt = 1), true))
        assertEquals(3, SettingsGroup.LIBRARY.status(healthy.copy(nonGameCandidateCount = 3), true)?.quantity)
    }

    @Test
    fun updateChecksAndResultsRespectBuildEligibility() {
        val state = healthy.copy(appUpdateState = AppUpdateState(available = AvailableUpdate(
            tag = "v2", versionName = "2", versionCode = 2, releaseName = "release", releaseNotes = "notes",
            apkName = "app.apk", apkUrl = "https://example.test/app", checksumUrl = "https://example.test/sum",
        )))
        assertEquals(R.string.settings_summary_account_update_ready, SettingsGroup.ABOUT.status(state, true)?.resId)
        assertEquals(R.string.settings_update_checking, SettingsGroup.ABOUT.status(state.copy(updateCheckInProgress = true), true)?.resId)
        assertNull(SettingsGroup.ABOUT.status(state, false))
    }
}
