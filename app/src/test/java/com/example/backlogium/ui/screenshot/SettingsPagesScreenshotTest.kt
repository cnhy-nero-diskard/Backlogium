package com.example.backlogium.ui.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
    fun detailPages() {
        var group by mutableStateOf(SettingsGroup.entries.first())
        var dark by mutableStateOf(false)
        val state = SettingsUiState(loading = false, configured = true)
        val actions = noopActions()
        composeRule.setContent {
            BacklogiumTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    key(group) { SettingsDetailScreen(group, state, actions) }
                }
            }
        }
        for (page in SettingsGroup.entries) {
            for (theme in listOf("light", "dark")) {
                composeRule.runOnIdle {
                    group = page
                    dark = theme == "dark"
                }
                composeRule.mainClock.advanceTimeByFrame()
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage("settings-pages/${page.route.substringAfterLast('/')}/$theme/$viewport.png")
            }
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
