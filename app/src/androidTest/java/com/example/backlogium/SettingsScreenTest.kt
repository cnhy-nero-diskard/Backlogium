package com.example.backlogium

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.backlogium.data.agent.AgentAddress
import com.example.backlogium.data.agent.DesktopAgentState
import com.example.backlogium.data.agent.VerifiedDesktop
import com.example.backlogium.ui.settings.DesktopAgentSettingsContent
import com.example.backlogium.ui.settings.DesktopPairingUi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.data.repo.CloudReadSummaryOutcome
import com.example.backlogium.data.repo.CloudRoutinePolicy
import com.example.backlogium.data.repo.CloudRoutineState
import com.example.backlogium.ui.settings.RuleDraft
import com.example.backlogium.ui.settings.RuleField
import com.example.backlogium.ui.settings.SettingsActions
import com.example.backlogium.ui.settings.SettingsDetailScreen
import com.example.backlogium.ui.settings.SettingsGroup
import com.example.backlogium.ui.settings.SettingsOverviewScreen
import com.example.backlogium.ui.settings.SettingsUiState
import com.example.backlogium.ui.settings.SETTINGS_INVENTORY
import com.example.backlogium.ui.settings.SettingsSection
import com.example.backlogium.ui.settings.settingsInventoryIssues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Compose behavior of the Settings screen that state alone cannot express — chiefly that the
 * advanced rule controls are genuinely not composed while the section is collapsed, rather than
 * composed and hidden.
 */
class SettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    // The emulator may advertise a hardware keyboard even when the test needs the software IME.
    private fun withSoftwareKeyboard(test: () -> Unit) {
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand(command),
        ).bufferedReader().use { it.readText().trim() }
        val previous = shell("settings get secure show_ime_with_hard_keyboard")
        try {
            shell("settings put secure show_ime_with_hard_keyboard 1")
            test()
        } finally {
            if (previous == "null") shell("settings delete secure show_ime_with_hard_keyboard")
            else shell("settings put secure show_ime_with_hard_keyboard $previous")
        }
    }

    @Test
    fun narrowDesktopFormKeepsAddressAndPinReachableWithIme() = withSoftwareKeyboard {
        val restoration = StateRestorationTester(composeRule)
        val verified = VerifiedDesktop(AgentAddress("desktop.example"), "a".repeat(64))
        val pairing = mutableStateOf(DesktopPairingUi())
        var submitted = ""
        var imeHeight = 0
        restoration.setContent {
            val density = LocalDensity.current
            imeHeight = WindowInsets.ime.getBottom(density)
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
                Box(Modifier.width(360.dp)) {
                    SettingsDetailScreen(SettingsGroup.DESKTOP, state(false), noopActions(), desktopContent = {
                        DesktopAgentSettingsContent(DesktopAgentState(), pairing.value, {}, {}, { address ->
                            assertEquals("desktop.example", address)
                            pairing.value = DesktopPairingUi(verified = verified)
                        }, {}, {}, { pairing.value = DesktopPairingUi() }, { _, pin -> submitted = pin })
                    })
                }
            }
        }
        composeRule.onNodeWithText("Enter address").performClick()
        val address = composeRule.onNodeWithText("Desktop address")
        address.performClick().performTextInput("desktop.example")
        composeRule.waitUntil(5_000) { imeHeight > 0 }
        address.assertIsFocused().assertTextContains("desktop.example").assertIsDisplayed()
        val edit = address.fetchSemanticsNode().config
        assertEquals("desktop.example".length, edit[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange].end)
        composeRule.onNodeWithText("Continue").performScrollTo().assertIsDisplayed()
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent 4")).use { it.readBytes() }
        restoration.emulateSavedInstanceStateRestore()
        address.assertTextContains("desktop.example")
        composeRule.onNodeWithText("Continue").performScrollTo().performClick()
        composeRule.onNodeWithText("Pair desktop").assertIsNotEnabled()
        composeRule.onNodeWithText("The fingerprints match").performScrollTo().performClick()
        composeRule.onNodeWithText("Six-digit pairing code").performScrollTo().performClick().performTextInput("123456")
        composeRule.onNodeWithText("Pair desktop").assertIsEnabled().performClick()
        assertEquals("123456", submitted)
    }

    @Test
    fun storefrontMatchKeepsTheSavedCountryUntilExplicitlyEditedAndHandlesAccountRemoval() {
        val state = mutableStateOf(state(false).copy(configured = true, wishlistStoreCountry = "PH"))
        var changes = 0
        composeRule.setContent {
            SettingsDetailScreen(SettingsGroup.LIBRARY, state.value, noopActions().copy(
                onWishlistStoreCountryChanged = { country ->
                    changes++
                    state.value = state.value.copy(wishlistStoreCountry = country)
                },
            ), selected = SettingsSection.STOREFRONT)
        }
        composeRule.onNodeWithText("PH").performScrollTo().assertIsDisplayed()
        assertEquals(0, changes)
        composeRule.onNodeWithText("PH").performClick()
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextClearance()
        composeRule.onNode(hasClickAction() and hasText("Save") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, changes)
        composeRule.onNodeWithText("Auto").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle { state.value = state.value.copy(configured = false) }
        composeRule.onNodeWithText("This setting is currently unavailable.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Auto").assertDoesNotExist()
    }

    @Test
    fun registeredActionsReachTheirExistingCallbacks() {
        val group = androidx.compose.runtime.mutableStateOf(SettingsGroup.STEAM_ACCOUNT)
        val visits = mutableListOf<String>()
        composeRule.setContent {
            SettingsDetailScreen(
                group = group.value,
                state = state(advancedExpanded = false).copy(configured = true),
                actions = noopActions(),
                onEditCredentials = { visits += "onboarding" },
                onOpenSetup = { visits += "setup" },
                onOpenHiddenGames = { visits += "hidden_games" },
                onOpenReview = { visits += "match_center" },
                onOpenDiagnostics = { visits += "diagnostics" },
            )
        }
        for ((page, label) in listOf(
            SettingsGroup.STEAM_ACCOUNT to "Edit",
            SettingsGroup.STEAM_ACCOUNT to "Run setup",
            SettingsGroup.LIBRARY to "Nothing is hidden",
            SettingsGroup.COMPLETION_TIMES to "Match Center",
            SettingsGroup.ADVANCED to "Sync diagnostics",
        )) {
            composeRule.runOnIdle { group.value = page }
            composeRule.onNodeWithText(label).performScrollTo().performClick()
        }
        assertEquals(listOf("onboarding", "setup", "hidden_games", "match_center", "diagnostics"), visits)
    }

    @Test
    fun allDetailDestinations_keepTheirTitleAndBackAffordance() {
        val selectedGroup = androidx.compose.runtime.mutableStateOf(SettingsGroup.STEAM_ACCOUNT)

        composeRule.setContent {
            SettingsDetailScreen(
                group = selectedGroup.value,
                state = state(advancedExpanded = false),
                actions = noopActions(),
            )
        }

        SettingsGroup.entries.forEachIndexed { index, group ->
            if (index > 0) {
                selectedGroup.value = group
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("settings-detail-title")
                .assertIsDisplayed()
            composeRule.onNodeWithTag("settings-detail-title").assertTextEquals(
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(group.titleRes))
            composeRule.onNodeWithTag("settings-back").assertIsDisplayed()
        }
    }

    @Test
    fun overviewLoadingAndAttention_usePlayerFacingStatusAndActionCopy() {
        val state = androidx.compose.runtime.mutableStateOf(SettingsUiState())
        composeRule.setContent {
            SettingsOverviewScreen(
                state = state.value,
                onOpenGroup = {},
            )
        }

        composeRule.onNodeWithTag("settings-group-steam-account").assertIsDisplayed()
        composeRule.onNodeWithText("Your Steam account is not connected").assertDoesNotExist()

        state.value = SettingsUiState(loading = false, configured = false)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Your Steam account is not connected")
            .assertIsDisplayed()
    }

    @Test
    fun inventory_keepsEverySectionAndActionReachableExactlyOnce() {
        assertEquals(SettingsSection.entries.size, SETTINGS_INVENTORY.size)
        assertEquals(SettingsSection.entries.toSet(), SETTINGS_INVENTORY.map { it.section }.toSet())
        assertTrue(settingsInventoryIssues().isEmpty())

    }

    @Test
    fun advancedControls_areNotComposedUntilTheSectionIsExpanded() {
        var expanded = false
        val expansions = mutableListOf<Boolean>()

        composeRule.setContent {
            SettingsDetailScreen(
                group = SettingsGroup.ADVANCED,
                state = state(advancedExpanded = expanded),
                onEditCredentials = {},
                actions = noopActions().copy(
                    onAdvancedExpandedChanged = {
                        expansions += it
                        expanded = it
                    },
                ),
            )
        }

        // Collapsed: the advanced fields do not exist in the tree at all.
        RuleField.entries.filter { it.advanced }.forEach { field ->
            composeRule.onNodeWithText(field.label).assertDoesNotExist()
        }
        composeRule.onNodeWithTag("settings-advanced-toggle")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(true), expansions)
        assertTrue(expanded)
    }

    @Test
    fun advancedControls_areComposedOnceExpanded() {
        composeRule.setContent {
            SettingsDetailScreen(
                group = SettingsGroup.ADVANCED,
                state = state(advancedExpanded = true),
                onEditCredentials = {},
                actions = noopActions(),
            )
        }

        composeRule.onNodeWithText(RuleField.XP_PER_MINUTE.label).assertExists()
        composeRule.onNodeWithText(RuleField.LEVEL_BASE.label).assertExists()
        composeRule.onNodeWithText(RuleField.LEGENDARY_ACHIEVEMENT_XP.label).assertExists()
    }

    @Test
    fun manualOnlyKeepsReaderAndManualReadAvailableAndReenabledCadenceShowsEligibility() {
        val policy = androidx.compose.runtime.mutableStateOf(CloudRoutinePolicy.OFF_MANUAL_ONLY)
        val routine = CloudRoutineState(
            policy = CloudRoutinePolicy.OFF_MANUAL_ONLY,
            lastAdmittedAt = 1_758_000_000_000L,
            lastOutcome = CloudReadSummaryOutcome.FAILED,
        )
        val settings = state(advancedExpanded = false).copy(
            cloudEndpoint = "https://reader.example.com/read",
            cloudRoutine = routine,
        )
        val changedPolicies = mutableListOf<CloudRoutinePolicy>()
        composeRule.setContent {
            SettingsDetailScreen(
                group = SettingsGroup.CLOUD_CONNECTION,
                state = settings.copy(cloudRoutine = routine.copy(policy = policy.value)),
                actions = noopActions().copy(onCloudRoutinePolicyChanged = {
                    changedPolicies += it
                    policy.value = it
                }),
            )
        }

        composeRule.onNodeWithText("Read now").performScrollTo().assertIsDisplayed()
        val slider = composeRule.onNodeWithContentDescription("Routine catch-up")
        slider.performScrollTo().assertIsDisplayed().assert(hasStateDescription("Off · Manual only"))
        assertEquals("https://reader.example.com/read", settings.cloudEndpoint)
        composeRule.onNodeWithText(
            "Automatic is the initial policy when a reader is first verified.", substring = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Routine catch-up is off.", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Last routine attempt:", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Next eligible after", substring = true).assertDoesNotExist()

        composeRule.onNodeWithText("How routine catch-up works").performScrollTo().performClick()
        composeRule.onNodeWithText("manual Read now", substring = true)
            .performScrollTo().assertIsDisplayed()

        slider.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(2f) }
        composeRule.waitForIdle()
        assertEquals(listOf(CloudRoutinePolicy.DAILY), changedPolicies)
        assertEquals(CloudRoutinePolicy.DAILY, policy.value)
        slider.assert(hasStateDescription("At least 24 hours apart"))
        composeRule.onNodeWithText("Next eligible after", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    private fun state(advancedExpanded: Boolean) = SettingsUiState(
        loading = false,
        configured = true,
        steamId = "76561197960287930",
        apiKeyMasked = "••••1234",
        savedConfig = RuleConfig(),
        draft = RuleDraft.from(RuleConfig()),
        advancedExpanded = advancedExpanded,
    )

    private fun noopActions() = SettingsActions(
        onSyncNow = {},
        onReconcileNow = {},
        onFieldChanged = { _, _ -> },
        onQuestModeChanged = {},
        onAdvancedExpandedChanged = {},
        onRequestSave = {},
        onDiscardChanges = {},
        onConfirmSave = {},
        onDismissConfirmation = {},
        onLiveMonitorEnabledChanged = {},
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
