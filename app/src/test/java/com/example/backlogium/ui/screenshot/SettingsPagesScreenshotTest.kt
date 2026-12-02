package com.example.backlogium.ui.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onRoot
import com.example.backlogium.ui.settings.*
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = NARROW_SCREEN_QUALIFIERS)
internal class SettingsPagesNarrowTest : SettingsPagesScreenshots("narrow")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class SettingsPagesStandardTest : SettingsPagesScreenshots("standard")

internal abstract class SettingsPagesScreenshots(private val viewport: String) : MainScreenshotTestBase() {
    @Test
    fun lightPages() = capturePages(false)

    @Test
    fun darkPages() = capturePages(true)

    private fun capturePages(dark: Boolean) {
        composeRule.mainClock.autoAdvance = true
        var group by mutableStateOf(SettingsGroup.entries.first())
        val theme = if (dark) "dark" else "light"
        val state = SettingsUiState(loading = false, configured = true, steamId = "76561198000000000", apiKeyMasked = "••••1234", cloudEndpoint = "https://reader.example")
        val actions = noopActions()
        composeRule.setContent {
            BacklogiumTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    key(group) {
                        SettingsDetailScreen(group, state, actions, installedVersion = "2.0.0", desktopContent = {
                            DesktopAgentSettingsContent(com.example.backlogium.data.agent.DesktopAgentState(),
                                DesktopPairingUi(), {}, {}, {}, {}, {}, {}, { _, _ -> })
                        })
                    }
                }
            }
        }
        for (page in SettingsGroup.entries) {
            composeRule.runOnIdle { group = page }
            composeRule.mainClock.advanceTimeBy(64)
            composeRule.onNodeWithTag("settings-detail-title").assertTextEquals(composeRule.activity.getString(page.titleRes))
            composeRule.onRoot().captureRoboImage("settings-pages/${page.route.substringAfterLast('/')}/$theme/$viewport.png")
        }
    }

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
