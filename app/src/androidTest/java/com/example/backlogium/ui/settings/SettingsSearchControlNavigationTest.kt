package com.example.backlogium.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.testing.TestNavHostController
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.data.agent.AgentAddress
import com.example.backlogium.data.agent.AgentConnection
import com.example.backlogium.data.agent.DesktopAgentState
import com.example.backlogium.data.agent.DesktopInstallation
import com.example.backlogium.data.agent.DesktopInstallationList
import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.agent.PairedDesktop
import com.example.backlogium.data.local.entity.CloudHistoricalOperation
import com.example.backlogium.data.local.entity.CloudHistoricalStates
import com.example.backlogium.data.repo.CloudPresenceRangeMetadata
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupStatus
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsSearchControlNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dailyQuotaSearchOpensAndHighlightsItsToggle() {
        showSearchHost(paired = false)

        compose.onNode(hasSetTextAction()).performTextInput("Daily quota")
        compose.onAllNodesWithText("Daily quota").onLast().performClick()

        assertEquals(SettingsControl.ALERT_DAILY_QUOTA.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasContentDescription("Daily quota") and hasStateDescription("Search match"))
            .assertIsDisplayed()
    }

    @Test
    fun backupFolderAndShareSearchHighlightTheirControlsAndReturnToTheSearchQuery() {
        val backups = BackupStatus(
            folder = BackupFolder(BackupFolderAccess.Ready, "Private destination"),
            entries = listOf(BackupEntry("local-backup", "private-filename.json", 1L)),
        )
        showSearchHost(paired = false, backups = backups)
        val search = compose.onNode(hasSetTextAction())
        search.performTextInput("backup destination")
        compose.onNodeWithText("Backup folder").performClick()
        compose.onNode(hasText("Change backup folder") and hasStateDescription("Search match")).assertIsDisplayed()
        compose.onNodeWithTag("settings-back").performClick()
        search.assertTextContains("backup destination").performTextReplacement("quick share")
        compose.onNodeWithText("Share backup").performClick()
        compose.onNode(hasContentDescription("Share latest backup") and hasStateDescription("Search match"))
            .assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("settings-back").performClick()
        search.assertTextContains("quick share").performTextReplacement("private-filename.json")
        compose.onNodeWithText("No matching settings").assertIsDisplayed()
    }

    @Test
    fun desktopSortSearchOpensAndHighlightsTheAvailableSortControl() {
        showSearchHost(paired = true)

        compose.onNode(hasSetTextAction()).performTextInput("Sort installed games")
        compose.onAllNodesWithText("Sort installed games").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_SORT.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        val sort = compose.onNode(hasContentDescription("Sort installed games") and hasStateDescription("Search match"))
        sort.assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Size (largest first)").performClick()

        val alpha = compose.onNodeWithText("Alpha").fetchSemanticsNode().boundsInRoot.top
        val zulu = compose.onNodeWithText("Zulu").fetchSemanticsNode().boundsInRoot.top
        assertTrue(zulu < alpha)
    }

    @Test
    fun desktopSortSearchExplainsItsPrerequisiteWhenNoSortControlIsAvailable() {
        showSearchHost(paired = false)

        compose.onNode(hasSetTextAction()).performTextInput("Sort installed games")
        compose.onAllNodesWithText("Sort installed games").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_SORT.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        val prerequisite = "Pair a desktop and check its installed games; sorting is available once at least two are listed."
        compose.onNode(hasText(prerequisite) and hasStateDescription("Search match")).assertIsDisplayed()
    }

    @Test
    fun desktopSortSearchFindsTheControlPastAnOversizedConnectionCard() {
        showSearchHost(paired = true, constrainedViewport = true)

        compose.onNode(hasSetTextAction()).performTextInput("Sort installed games")
        compose.onAllNodesWithText("Sort installed games").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_SORT.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasContentDescription("Sort installed games") and hasStateDescription("Search match"))
            .assertIsDisplayed()
    }

    @Test
    fun desktopSortSearchFindsThePrerequisiteForAPairedSingleGameReport() {
        showSearchHost(paired = true, constrainedViewport = true, installationCount = 1)

        compose.onNode(hasSetTextAction()).performTextInput("Sort installed games")
        compose.onAllNodesWithText("Sort installed games").onLast().performClick()

        val prerequisite = "Pair a desktop and check its installed games; sorting is available once at least two are listed."
        compose.onNode(hasText(prerequisite) and hasStateDescription("Search match")).assertIsDisplayed()
    }

    @Test
    fun desktopFindSearchHighlightsDiscoveryWithoutStartingIt() {
        var discoveryCalls = 0
        showSearchHost(paired = false, onDiscover = { discoveryCalls++ })

        compose.onNode(hasSetTextAction()).performTextInput("Find desktops")
        compose.onAllNodesWithText("Find desktops").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_FIND.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Find desktops") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, discoveryCalls)
    }

    @Test
    fun desktopEnterAddressSearchHighlightsTheButtonWithoutVerifying() {
        var verifyCalls = 0
        showSearchHost(paired = false, onVerifyAddress = { verifyCalls++ })

        compose.onNode(hasSetTextAction()).performTextInput("Enter address")
        compose.onAllNodesWithText("Enter address").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_ENTER_ADDRESS.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Enter address") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, verifyCalls)
    }

    @Test
    fun pairedDesktopSearchHighlightsOnlyPairedActions() {
        var refreshCalls = 0
        showSearchHost(paired = true, onRefresh = { refreshCalls++ })

        compose.onNode(hasSetTextAction()).performTextInput("Check installed games")
        compose.onAllNodesWithText("Check installed games").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_REFRESH.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Check installed games") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, refreshCalls)
    }

    @Test
    fun pairedDesktopUnpairSearchNavigatesWithoutUnpairing() {
        var unpairCalls = 0
        showSearchHost(paired = true, onUnpair = { unpairCalls++ })

        compose.onNode(hasSetTextAction()).performTextInput("Unpair")
        compose.onAllNodesWithText("Unpair").onLast().performClick()

        assertEquals(SettingsControl.DESKTOP_UNPAIR.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Unpair") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, unpairCalls)
    }

    @Test
    fun newCloudReaderVerifySearchNavigatesWithoutVerifying() {
        var verifyCalls = 0
        showSearchHost(
            paired = false,
            cloudConnectionState = SettingsUiState(loading = false, configured = true),
            actions = noopActions().copy(onVerifyCloudPresence = { _, _ -> verifyCalls++ }),
        )

        compose.onNode(hasSetTextAction()).performTextInput("Verify and save")
        compose.onAllNodesWithText("Verify and save").onLast().performClick()

        assertEquals(SettingsControl.CLOUD_VERIFY_SAVE.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Verify and save") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, verifyCalls)
    }

    @Test
    fun configuredCloudReaderReplacementSearchNavigatesWithoutVerifying() {
        var verifyCalls = 0
        showSearchHost(
            paired = false,
            cloudConnectionState = SettingsUiState(
                loading = false,
                configured = true,
                cloudEndpoint = "https://reader.example",
                cloudTokenMasked = "private-token",
            ),
            actions = noopActions().copy(onVerifyCloudPresence = { _, _ -> verifyCalls++ }),
        )

        compose.onNode(hasSetTextAction()).performTextInput("Verify replacement")
        compose.onAllNodesWithText("Verify replacement").onLast().performClick()

        assertEquals(SettingsControl.CLOUD_VERIFY_REPLACEMENT.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Verify replacement") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, verifyCalls)
    }

    @Test
    fun cloudRangeRefreshSearchOpensItsButtonWithoutStartingALookup() {
        var refreshCalls = 0
        showSearchHost(
            paired = false,
            cloudHistoryState = cloudHistoryState(),
            actions = noopActions().copy(onRefreshCloudHistoricalRange = { refreshCalls++ }),
        )

        compose.onNode(hasSetTextAction()).performTextInput("Refresh available range")
        compose.onAllNodesWithText("Refresh available range").onLast().performClick()

        assertEquals(SettingsControl.CLOUD_RANGE_REFRESH.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Refresh available range") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, refreshCalls)
    }

    @Test
    fun cloudRangeReviewSearchOpensItsButtonWithoutOpeningConfirmation() {
        var reviewCalls = 0
        showSearchHost(
            paired = false,
            cloudHistoryState = cloudHistoryState(),
            actions = noopActions().copy(onRefileCloudPresence = { reviewCalls++ }),
        )

        compose.onNode(hasSetTextAction()).performTextInput("Review selected range")
        compose.onAllNodesWithText("Review selected range").onLast().performClick()

        assertEquals(SettingsControl.CLOUD_RANGE_REVIEW.name, navController.currentBackStackEntry?.arguments?.getString("setting"))
        compose.onNode(hasText("Review selected range") and hasStateDescription("Search match")).assertIsDisplayed()
        assertEquals(0, reviewCalls)
    }

    @Test
    fun unavailableCloudHistoryActionsAreNotSearchResults() {
        val pending = cloudHistoryState().copy(
            cloudHistoricalRangeControls = CloudHistoricalRangeControls(
                operation = historicalOperation(),
                acquisitionStatus = CloudHistoricalAcquisitionStatus.RUNNING,
            ),
        )
        showSearchHost(paired = false, cloudHistoryState = pending)

        compose.onNode(hasSetTextAction()).performTextInput("Refresh available range")
        compose.onNodeWithText("No matching settings").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Review selected range")
        compose.onNodeWithText("No matching settings").assertIsDisplayed()
    }

    @Test
    fun cloudHistoryActionsAreAbsentWithoutAReader() {
        showSearchHost(paired = false, cloudHistoryState = SettingsUiState(loading = false, configured = true))

        compose.onNode(hasSetTextAction()).performTextInput("Refresh available range")

        compose.onNodeWithText("No matching settings").assertIsDisplayed()
    }

    private lateinit var navController: TestNavHostController

    private fun showSearchHost(
        paired: Boolean,
        constrainedViewport: Boolean = false,
        installationCount: Int = 2,
        cloudHistoryState: SettingsUiState? = null,
        cloudConnectionState: SettingsUiState? = null,
        backups: BackupStatus? = null,
        actions: SettingsActions = noopActions(),
        onDiscover: () -> Unit = {},
        onVerifyAddress: (String) -> Unit = {},
        onRefresh: () -> Unit = {},
        onUnpair: () -> Unit = {},
    ) {
        val state = cloudConnectionState ?: cloudHistoryState ?: SettingsUiState(
            loading = false, configured = true, backups = backups ?: BackupStatus(),
        )
        val desktop = desktopFixture(paired, installationCount)
        compose.setContent {
            BacklogiumTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides if (constrainedViewport) Density(density.density, 1.8f) else density,
                ) {
                    Surface(Modifier.fillMaxSize()) {
                        val content: @Composable () -> Unit = {
                            val controller = remember {
                                TestNavHostController(InstrumentationRegistry.getInstrumentation().targetContext).apply {
                                    navigatorProvider.addNavigator(ComposeNavigator())
                                }
                            }
                            navController = controller
                            NavHost(controller, startDestination = SettingsRoutes.SEARCH, modifier = Modifier.fillMaxSize()) {
                                composable(SettingsRoutes.SEARCH) {
                                    SettingsSearchScreen(
                                        state,
                                        onBack = { controller.popBackStack() },
                                        desktopPaired = paired,
                                    ) { controller.navigate(it) }
                                }
                                val groups = buildList {
                                    add(SettingsGroup.NOTIFICATIONS)
                                    add(SettingsGroup.DESKTOP)
                                    if (backups != null) add(SettingsGroup.BACKUPS)
                                    if (cloudConnectionState != null) add(SettingsGroup.CLOUD_CONNECTION)
                                    if (cloudHistoryState != null) add(SettingsGroup.CLOUD_HISTORY)
                                }
                                for (group in groups) {
                                    composable(
                                        route = "${group.route}?setting={setting}",
                                        arguments = listOf(navArgument("setting") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }),
                                    ) { entry ->
                                        val target = entry.arguments?.getString("setting")
                                        val control = SettingsControl.entries.find {
                                            it.name == target && it.section.group == group
                                        }
                                        val section = control?.section ?: SettingsSection.entries.find {
                                            it.name == target && it.group == group
                                        }
                                        SettingsDetailScreen(
                                            group = group,
                                            state = state,
                                            actions = actions,
                                            selected = section,
                                            selectedControl = control,
                                            desktopPaired = paired,
                                            onBack = { controller.popBackStack() },
                                            desktopContent = {
                                                if (group == SettingsGroup.DESKTOP) {
                                                    DesktopAgentSettingsContent(
                                                        state = desktop.state,
                                                        pairing = DesktopPairingUi(),
                                                        onDiscover = onDiscover,
                                                        onVerifyCandidate = {},
                                                        onVerifyAddress = onVerifyAddress,
                                                        onRefresh = onRefresh,
                                                        onUnpair = onUnpair,
                                                        onDismiss = {},
                                                        onPair = { _, _ -> },
                                                        installations = desktop.installations,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (constrainedViewport) {
                            Box(Modifier.size(width = 360.dp, height = 200.dp)) { content() }
                        } else {
                            content()
                        }
                    }
                }
            }
        }
    }

    private fun desktopFixture(paired: Boolean, installationCount: Int = 2): DesktopFixture {
        if (!paired) return DesktopFixture(DesktopAgentState(), DesktopInstallationList())
        val desktop = PairedDesktop("Living room PC", AgentAddress("192.168.1.10"), "sample-pairing")
        val installations = listOf(
            DesktopInstallation(1, 100L, "Alpha"),
            DesktopInstallation(2, 200L, "Zulu"),
        ).take(installationCount)
        val report = InstalledReport(
            desktop.pairingId,
            1L,
            installations.associate { it.appId to it.sizeBytes },
        )
        return DesktopFixture(
            DesktopAgentState(desktop = desktop, connection = AgentConnection.UNREACHABLE, report = report),
            DesktopInstallationList(
                report,
                installations,
            ),
        )
    }

    private fun cloudHistoryState(): SettingsUiState {
        val now = 1_700_000_000_000L
        return SettingsUiState(
            loading = false,
            configured = true,
            cloudEndpoint = "https://reader.example",
            cloudHistoricalRangeControls = resolveCloudHistoricalRangeControls(
                controls = CloudHistoricalRangeControls(
                    lookupStatus = CloudHistoricalRangeLookupStatus.AVAILABLE,
                    metadata = CloudPresenceRangeMetadata(
                        account = "76561198000000000",
                        earliestObservedAt = now - 40L * 24L * 60L * 60L * 1000L,
                        current = null,
                        readAt = now,
                    ),
                ),
                historyImported = false,
                nowAt = now,
                zone = java.time.ZoneOffset.UTC,
            ),
        )
    }

    private fun historicalOperation() = CloudHistoricalOperation(
        operationId = "operation",
        account = "76561198000000000",
        readerGeneration = 1L,
        endpointIdentity = "https://reader.example",
        selectedStartAt = 10L,
        fromAt = 10L,
        throughAt = 20L,
        createdAt = 1L,
        updatedAt = 1L,
        state = CloudHistoricalStates.ACQUIRING,
    )

    private data class DesktopFixture(
        val state: DesktopAgentState,
        val installations: DesktopInstallationList,
    )

    private fun noopActions() = SettingsActions(
        onSyncNow = {},
        onReconcileNow = {},
        onLiveMonitorEnabledChanged = {},
        onFieldChanged = { _, _ -> },
        onQuestModeChanged = {},
        onAdvancedExpandedChanged = {},
        onRequestSave = {},
        onDiscardChanges = {},
        onConfirmSave = {},
        onDismissConfirmation = {},
        onImportHistory = {},
        onResetHistoryImport = {},
        onAutoSnapshotEnabledChanged = {},
        onSnapshotRetentionCountChanged = {},
        onSnapshotIntervalHoursChanged = {},
        onExportBackup = {},
        onImportBackup = {},
        onRestoreSnapshot = {},
        onDeleteSnapshot = {},
        onConfirmMismatchImport = {},
        onDismissMismatchImport = {},
        onDismissBackupMessage = {},
    )
}
