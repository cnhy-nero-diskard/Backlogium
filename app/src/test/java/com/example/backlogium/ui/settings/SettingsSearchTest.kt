package com.example.backlogium.ui.settings

import android.content.res.Configuration
import com.example.backlogium.R
import com.example.backlogium.data.local.entity.CloudHistoricalOperation
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.domain.BackupStatus
import com.example.backlogium.domain.CloudPresenceHistoricalRangeResolution
import com.example.backlogium.domain.CloudPresenceHistoricalSelection
import com.example.backlogium.domain.CloudPresenceHistoricalStartChoice
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class SettingsSearchTest {
    private val resources = RuntimeEnvironment.getApplication().resources
    private val configured = SettingsUiState(loading = false, configured = true, wishlistStoreCountry = "DE",
        steamId = "private-account", apiKeyMasked = "private-key", cloudEndpoint = "private-reader",
        cloudTokenMasked = "private-token")

    private val savedBackups = BackupStatus(
        folder = BackupFolder(BackupFolderAccess.Ready, "/Documents/private-destination"),
        entries = listOf(BackupEntry("id", "private-backup-filename.json", 1L)),
        migration = BackupMigration.NeedsAttention,
    )

    @Test fun backupControlsFollowAvailabilityAndOnlyIndexPublicText() {
        assertEquals(
            SettingsControl.BACKUP_FOLDER,
            searchSettings(resources, "backup destination", configured, false).single().control,
        )
        assertTrue(searchSettings(resources, "quick share", configured, true).isEmpty())
        val authorized = configured.copy(backups = savedBackups, autoSnapshotEnabled = false)
        assertEquals(
            SettingsControl.SHARE_BACKUP,
            searchSettings(resources, "quick share", authorized, false).single().control,
        )
        assertEquals(
            SettingsControl.BACKUP_MIGRATION,
            searchSettings(resources, "migrate private", authorized, false).single().control,
        )
        val pendingMigration = configured.copy(
            backups = BackupStatus(
                folder = BackupFolder(BackupFolderAccess.Ready, "backups"),
                migration = BackupMigration.Pending,
            ),
            autoSnapshotEnabled = false,
        )
        assertEquals(
            SettingsControl.BACKUP_MIGRATION,
            searchSettings(resources, "migrate private", pendingMigration, false).single().control,
        )
        assertTrue(
            searchSettings(
                resources,
                "migrate private",
                pendingMigration.copy(backups = pendingMigration.backups.copy(folder = BackupFolder(BackupFolderAccess.Unavailable))),
                false,
            ).isEmpty(),
        )
        for (query in listOf("private-destination", "private-backup-filename.json")) {
            assertTrue(searchSettings(resources, query, authorized, true).isEmpty())
        }
    }

    @Test fun storefrontAndBuildGatedResultsUseOnlyAvailableRoutes() {
        val result = searchSettings(resources, "country", configured, false).single()
        assertEquals(SettingsSection.STOREFRONT, result.section)
        assertEquals("settings/library?setting=STOREFRONT", result.group.target(result.section))
        assertTrue(searchSettings(resources, "country", configured.copy(configured = false), false).isEmpty())
        assertTrue(searchSettings(resources, "release notes", configured, false).isEmpty())
        assertTrue(searchSettings(resources, "release notes", configured, true).isEmpty())
        assertEquals(SettingsSection.PROJECT, searchSettings(resources, "github repository", configured, false).single().section)
        assertEquals(SettingsControl.CHECK_UPDATE, searchSettings(resources, "check for updates", configured, true).single().control)
        assertEquals(SettingsControl.RETENTION, searchSettings(resources, "retention", configured, false).single().control)
        assertTrue(searchSettings(resources, "delete saved snapshots", configured, true).isEmpty())
        assertTrue(searchSettings(resources, "cutoff", configured.copy(cloudEndpoint = ""), true).isEmpty())
        assertTrue(searchSettings(resources, "xyznotasetting", configured, true).isEmpty())
    }

    @Test fun tagSearchesLeadToTheGameTagsPage() {
        for (query in listOf("tags", "game tags", "Steam player tags", "turn-based", "Jev", "TypeSafe key", "tokens")) {
            val result = searchSettings(resources, query, configured, false).single()
            assertEquals(query, "settings/game-tags?setting=GAME_TAGS", result.route)
        }
    }

    @Test fun manualAdditionKeepsTheFamilySharingSearchEntry() {
        val result = searchSettings(resources, "manual addition", configured, false).single()
        assertEquals(SettingsSection.FAMILY_SHARING, result.section)
        assertEquals(result, searchSettings(resources, "family sharing", configured, false).single())
    }

    @Test fun exactVisibleControlLabelsResolveToTheirCanonicalControls() {
        val cloudRange = cloudRangeState()
        val resumableRange = cloudRange.copy(
            cloudHistoricalRangeControls = cloudRange.cloudHistoricalRangeControls.copy(
                operation = historicalOperation(acquisitionComplete = false, state = "ACQUIRING"),
                acquisitionStatus = CloudHistoricalAcquisitionStatus.PARTIAL,
            ),
        )
        val updateAvailable = configured.copy(
            appUpdateState = AppUpdateState(
                available = AvailableUpdate("v2", "2", 2L, "Release 2", "Notes", "app.apk", "https://example.invalid/app.apk", "https://example.invalid/checksum"),
            ),
        )
        fun case(
            control: SettingsControl,
            state: SettingsUiState = configured,
            desktopPaired: Boolean = false,
        ) = control to (state to desktopPaired)
        val cases = listOf(
            case(SettingsControl.SYNC_NOW),
            case(SettingsControl.RECONCILE),
            case(SettingsControl.UNLOCK_ALERTS),
            case(SettingsControl.ALERT_NEW_GAMES),
            case(SettingsControl.ALERT_SHARED_GAMES),
            case(SettingsControl.ALERT_BROKEN_STREAKS),
            case(SettingsControl.ALERT_DAILY_QUOTA),
            case(SettingsControl.ALERT_COMPLETED_GAMES),
            case(SettingsControl.ALERT_YESTERDAY_RECAP),
            case(SettingsControl.DESKTOP_FIND),
            case(SettingsControl.DESKTOP_ENTER_ADDRESS),
            case(SettingsControl.DESKTOP_REFRESH, desktopPaired = true),
            case(SettingsControl.DESKTOP_UNPAIR, desktopPaired = true),
            case(SettingsControl.DESKTOP_SORT),
            case(SettingsControl.CLOUD_VERIFY_SAVE, configured.copy(cloudEndpoint = "")),
            case(SettingsControl.CLOUD_VERIFY_REPLACEMENT),
            case(SettingsControl.CLOUD_REMOVE_READER),
            case(SettingsControl.CLOUD_READ),
            case(SettingsControl.CLOUD_SCHEDULE),
            case(SettingsControl.UNDO_REFILING, cloudRange.copy(cloudPresenceRefilingApplied = true)),
            case(SettingsControl.CLOUD_RANGE_REFRESH, cloudRange),
            case(SettingsControl.CLOUD_RANGE_RECENT_START, cloudRange),
            case(SettingsControl.CLOUD_RANGE_CUSTOM_START, cloudRange),
            case(SettingsControl.CLOUD_RANGE_START_DATE, cloudRange),
            case(SettingsControl.CLOUD_RANGE_TRANSFER, cloudRange),
            case(SettingsControl.CLOUD_RANGE_CUTOFF, cloudRange),
            case(SettingsControl.CLOUD_RANGE_REVIEW, cloudRange),
            case(SettingsControl.CLOUD_RANGE_CONTINUE, resumableRange),
            case(SettingsControl.CLOUD_RANGE_CHANGE_DATES, resumableRange),
            case(SettingsControl.DATASET),
            case(SettingsControl.APPLY_DATASET, configured.copy(hltbDatasetAvailableVersion = 12)),
            case(SettingsControl.DAILY_DATASET),
            case(SettingsControl.CONTRIBUTE),
            case(SettingsControl.AUTO_SNAPSHOT),
            case(SettingsControl.BACKUP_FOLDER),
            case(SettingsControl.BACKUP_MIGRATION, configured.copy(backups = savedBackups)),
            case(SettingsControl.RETENTION),
            case(SettingsControl.INTERVAL),
            case(SettingsControl.SNAPSHOTS, configured.copy(backups = savedBackups)),
            case(SettingsControl.SHARE_BACKUP, configured.copy(backups = savedBackups)),
            case(SettingsControl.EXPORT_BACKUP),
            case(SettingsControl.IMPORT_BACKUP),
            case(SettingsControl.CHECK_UPDATE),
            case(SettingsControl.REVIEW_UPDATE, updateAvailable),
        )
        assertEquals(SettingsControl.entries.toSet(), cases.map { it.first }.toSet())
        for ((control, fixture) in cases) {
            val (state, desktopPaired) = fixture
            val label = resources.getString(control.label)
            val result = searchSettings(resources, label, state, true, desktopPaired).firstOrNull { it.control == control }
            assertNotNull("$label should find $control in its visible state", result)
            assertEquals(label, control, result?.control)
            assertEquals("${control.section.group.route}?setting=${control.name}", result?.route)
        }
        assertEquals(
            SettingsControl.DESKTOP_SORT,
            searchSettings(resources, "sort by size", configured, false).single().control,
        )
        assertTrue(searchSettings(resources, "Download and apply", configured, false).isEmpty())
        assertEquals(
            SettingsControl.ALERT_YESTERDAY_RECAP,
            searchSettings(resources, "Yesterday's recap", configured, false).single().control,
        )
    }

    @Test fun desktopAndCloudPrimaryActionsFollowVisibleState() {
        for ((query, control) in listOf(
            "Find desktops" to SettingsControl.DESKTOP_FIND,
            "Enter address" to SettingsControl.DESKTOP_ENTER_ADDRESS,
        )) {
            assertEquals(control, searchSettings(resources, query, configured, false, desktopPaired = false).single().control)
            assertTrue(searchSettings(resources, query, configured, false, desktopPaired = true).none { it.control == control })
        }
        for ((query, control) in listOf(
            "Check installed games" to SettingsControl.DESKTOP_REFRESH,
            "Unpair" to SettingsControl.DESKTOP_UNPAIR,
        )) {
            assertEquals(control, searchSettings(resources, query, configured, false, desktopPaired = true).single().control)
            assertTrue(searchSettings(resources, query, configured, false, desktopPaired = false).none { it.control == control })
        }

        val newReader = configured.copy(cloudEndpoint = "")
        assertEquals(SettingsControl.CLOUD_VERIFY_SAVE, searchSettings(resources, "Verify and save", newReader, false).single().control)
        assertTrue(searchSettings(resources, "Verify replacement", newReader, false).isEmpty())
        assertEquals(SettingsControl.CLOUD_VERIFY_REPLACEMENT, searchSettings(resources, "Verify replacement", configured, false).single().control)
        assertTrue(searchSettings(resources, "Verify and save", configured, false).isEmpty())
        assertTrue(searchSettings(resources, "Remove reader", newReader, false)
            .none { it.control == SettingsControl.CLOUD_REMOVE_READER })
        assertEquals(SettingsControl.CLOUD_REMOVE_READER, searchSettings(resources, "Remove reader", configured, false).single().control)
        assertEquals(SettingsControl.DESKTOP_FIND, searchSettings(resources, "search local network", configured, false).single().control)
        assertEquals(SettingsControl.DESKTOP_ENTER_ADDRESS, searchSettings(resources, "manual IP", configured, false).single().control)
        assertEquals(SettingsControl.CLOUD_VERIFY_SAVE, searchSettings(resources, "connect cloud reader", newReader, false).single().control)
        assertEquals(SettingsControl.CLOUD_VERIFY_REPLACEMENT, searchSettings(resources, "replace cloud reader", configured, false).single().control)
    }

    @Test fun cloudHistoryLabelsMatchOnlyVisibleActionsAndPrerequisites() {
        val available = configured.copy(
            historyImported = true,
            cloudHistoricalRangeControls = CloudHistoricalRangeControls(
                lookupStatus = CloudHistoricalRangeLookupStatus.AVAILABLE,
                startChoice = CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE,
                transferPreDataPlay = true,
                rangeResolution = CloudPresenceHistoricalRangeResolution.Ready(
                    CloudPresenceHistoricalSelection(
                        CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE,
                        10L,
                        10L,
                        20L,
                        "UTC",
                    ),
                ),
            ),
        )
        val labels = listOf(
            R.string.settings_cloud_range_refresh to SettingsControl.CLOUD_RANGE_REFRESH,
            R.string.settings_cloud_range_recent_choice to SettingsControl.CLOUD_RANGE_RECENT_START,
            R.string.settings_cloud_range_custom_choice to SettingsControl.CLOUD_RANGE_CUSTOM_START,
            R.string.settings_cloud_range_choose_date to SettingsControl.CLOUD_RANGE_START_DATE,
            R.string.settings_cloud_range_transfer_imported to SettingsControl.CLOUD_RANGE_TRANSFER,
            R.string.settings_cloud_range_choose_cutoff to SettingsControl.CLOUD_RANGE_CUTOFF,
            R.string.settings_cloud_range_review to SettingsControl.CLOUD_RANGE_REVIEW,
        )
        for ((labelRes, control) in labels) {
            val label = resources.getString(labelRes)
            val result = searchSettings(resources, label, available, false).firstOrNull { it.control == control }
            assertNotNull("$label should find $control", result)
            assertEquals(label, control, result?.control)
            assertEquals(label, "${SettingsGroup.CLOUD_HISTORY.route}?setting=${control.name}", result?.route)
        }
        assertEquals(
            SettingsControl.CLOUD_RANGE_REFRESH,
            searchSettings(resources, "Checking available range", available, false).single().control,
        )
        assertEquals(
            SettingsControl.CLOUD_RANGE_REVIEW,
            searchSettings(resources, "Re-filing", available, false).single().control,
        )
        assertEquals(
            SettingsControl.CLOUD_RANGE_CUTOFF,
            searchSettings(resources, "Choose date and time", available, false).single().control,
        )

        val activeAcquisition = available.copy(
            cloudHistoricalRangeControls = available.cloudHistoricalRangeControls.copy(
                operation = historicalOperation(acquisitionComplete = false, state = "ACQUIRING"),
                acquisitionStatus = CloudHistoricalAcquisitionStatus.RUNNING,
            ),
        )
        assertTrue(searchSettings(resources, "Refresh available range", activeAcquisition, false).isEmpty())
        assertTrue(searchSettings(resources, "Review selected range", activeAcquisition, false).isEmpty())
        assertTrue(searchSettings(resources, "Continue historical read", activeAcquisition, false).isEmpty())
        assertEquals(
            SettingsControl.CLOUD_RANGE_CHANGE_DATES,
            searchSettings(resources, "Change dates", activeAcquisition, false).single().control,
        )

        val resumableAcquisition = activeAcquisition.copy(
            cloudHistoricalRangeControls = activeAcquisition.cloudHistoricalRangeControls.copy(
                acquisitionStatus = CloudHistoricalAcquisitionStatus.PARTIAL,
            ),
        )
        assertEquals(
            SettingsControl.CLOUD_RANGE_CONTINUE,
            searchSettings(resources, "Continue historical read", resumableAcquisition, false).single().control,
        )

        val completeAcquisition = resumableAcquisition.copy(
            cloudHistoricalRangeControls = resumableAcquisition.cloudHistoricalRangeControls.copy(
                operation = historicalOperation(acquisitionComplete = true, state = "COMPLETE"),
                acquisitionStatus = CloudHistoricalAcquisitionStatus.READY,
            ),
        )
        assertEquals(
            SettingsControl.CLOUD_RANGE_CONTINUE,
            searchSettings(resources, "Apply complete range", completeAcquisition, false).single().control,
        )
        assertTrue(searchSettings(resources, "Refresh available range", completeAcquisition, false).isEmpty())

        val appliedRefiling = available.copy(
            cloudPresenceRefilingApplied = true,
            cloudHistoricalRangeControls = CloudHistoricalRangeControls(),
        )
        assertTrue(searchSettings(resources, "Refresh available range", appliedRefiling, false).isEmpty())
        assertTrue(searchSettings(resources, "Review selected range", appliedRefiling, false).isEmpty())
        assertEquals(
            SettingsControl.UNDO_REFILING,
            searchSettings(resources, "Undo re-filing", appliedRefiling, false).single().control,
        )
        assertEquals(
            SettingsControl.UNDO_REFILING,
            searchSettings(resources, "Restoring", appliedRefiling, false).single().control,
        )

        val noReader = available.copy(cloudEndpoint = "")
        assertTrue(searchSettings(resources, "Refresh available range", noReader, false).isEmpty())
        assertTrue(searchSettings(resources, "Review selected range", noReader, false).isEmpty())
    }

    @Test fun steamProfileSearchOpensLibrarySettingsForAConnectedAccount() {
        val state = configured.copy(steamId = "76561198000000000")
        val result = searchSettings(resources, "steam profile", state, false).single()
        assertEquals("settings/library?setting=STEAM_PROFILE", result.route)
        assertTrue(searchSettings(resources, "steam profile", state.copy(configured = false), false).isEmpty())
        assertTrue(searchSettings(resources, "steam profile", configured, false).isEmpty())
    }

    @Test fun fallbackLocaleUsesPublicLabelsAndSynonyms() {
        val context = RuntimeEnvironment.getApplication()
        val config = Configuration(resources.configuration).apply { setLocale(Locale.GERMANY) }
        val localized = context.createConfigurationContext(config).resources
        assertEquals(searchSettings(resources, "REGION", configured, false),
            searchSettings(localized, "region", configured, false))
        for (value in listOf(configured.steamId, configured.apiKeyMasked, configured.cloudEndpoint, configured.cloudTokenMasked)) {
            assertTrue(searchSettings(localized, value, configured, false).isEmpty())
        }
    }

    private fun historicalOperation(acquisitionComplete: Boolean, state: String) = CloudHistoricalOperation(
        operationId = "operation",
        account = "76561198000000000",
        readerGeneration = 1L,
        endpointIdentity = "https://reader.example",
        selectedStartAt = 10L,
        fromAt = 10L,
        throughAt = 20L,
        acquisitionComplete = acquisitionComplete,
        state = state,
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun cloudRangeState() = configured.copy(
        historyImported = true,
        cloudHistoricalRangeControls = CloudHistoricalRangeControls(
            lookupStatus = CloudHistoricalRangeLookupStatus.AVAILABLE,
            startChoice = CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE,
            transferPreDataPlay = true,
            rangeResolution = CloudPresenceHistoricalRangeResolution.Ready(
                CloudPresenceHistoricalSelection(
                    CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE,
                    10L,
                    10L,
                    20L,
                    "UTC",
                ),
            ),
        ),
    )
}
