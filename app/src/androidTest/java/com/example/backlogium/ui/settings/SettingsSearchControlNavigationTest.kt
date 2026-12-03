package com.example.backlogium.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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

    private lateinit var navController: TestNavHostController

    private fun showSearchHost(paired: Boolean) {
        val state = SettingsUiState(loading = false, configured = true)
        val desktop = desktopFixture(paired)
        compose.setContent {
            BacklogiumTheme {
                Surface(Modifier.fillMaxSize()) {
                    val controller = remember {
                        TestNavHostController(InstrumentationRegistry.getInstrumentation().targetContext).apply {
                            navigatorProvider.addNavigator(ComposeNavigator())
                        }
                    }
                    navController = controller
                    NavHost(controller, startDestination = SettingsRoutes.SEARCH) {
                        composable(SettingsRoutes.SEARCH) {
                            SettingsSearchScreen(state, onBack = { controller.popBackStack() }) { controller.navigate(it) }
                        }
                        for (group in listOf(SettingsGroup.NOTIFICATIONS, SettingsGroup.DESKTOP)) {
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
                                    actions = noopActions(),
                                    selected = section,
                                    selectedControl = control,
                                    onBack = { controller.popBackStack() },
                                    desktopContent = {
                                        if (group == SettingsGroup.DESKTOP) {
                                            DesktopAgentSettingsContent(
                                                state = desktop.state,
                                                pairing = DesktopPairingUi(),
                                                onDiscover = {},
                                                onVerifyCandidate = {},
                                                onVerifyAddress = {},
                                                onRefresh = {},
                                                onUnpair = {},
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
            }
        }
    }

    private fun desktopFixture(paired: Boolean): DesktopFixture {
        if (!paired) return DesktopFixture(DesktopAgentState(), DesktopInstallationList())
        val desktop = PairedDesktop("Living room PC", AgentAddress("192.168.1.10"), "sample-pairing")
        val report = InstalledReport(
            desktop.pairingId,
            1L,
            mapOf(1L to 100L, 2L to 200L),
        )
        return DesktopFixture(
            DesktopAgentState(desktop = desktop, connection = AgentConnection.UNREACHABLE, report = report),
            DesktopInstallationList(
                report,
                listOf(
                    DesktopInstallation(1, 100L, "Alpha"),
                    DesktopInstallation(2, 200L, "Zulu"),
                ),
            ),
        )
    }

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
