package com.example.backlogium.ui.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.ui.settings.SettingsOverviewScreen
import com.example.backlogium.ui.settings.SettingsUiState
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class SettingsStatusScreenshotTest : MainScreenshotTestBase() {
    @Test fun lightStatuses() = captureStatuses(false)
    @Test fun darkStatuses() = captureStatuses(true)
    @Test
    @Config(qualifiers = NARROW_SCREEN_QUALIFIERS)
    fun narrowDeferredUpdate() {
        val update = offer()
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsOverviewScreen(
                        state = SettingsUiState(appUpdateState = AppUpdateState(available = update, declinedTag = update.tag)),
                        upgradeable = true,
                        onOpenGroup = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("settings-update-banner").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("settings-states/update/dark/narrow.png")
    }

    private fun captureStatuses(dark: Boolean) {
        composeRule.mainClock.autoAdvance = true
        val healthy = SettingsUiState(loading = false, configured = true, cloudHealthy = true)
        val update = offer()
        val scenes = mapOf(
            "healthy" to healthy,
            "unconfigured" to healthy.copy(configured = false),
            "error" to healthy.copy(lastSyncError = "fixture"),
            "syncing" to healthy.copy(isSyncing = true),
            "update" to healthy.copy(appUpdateState = AppUpdateState(available = update)),
        )
        val theme = if (dark) "dark" else "light"
        var scene by mutableStateOf("healthy")
        composeRule.setContent {
            BacklogiumTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    key(scene) {
                        SettingsOverviewScreen(state = scenes.getValue(scene), upgradeable = true, onOpenGroup = {})
                    }
                }
            }
        }
        for (name in scenes.keys) {
            composeRule.runOnIdle { scene = name }
            composeRule.waitForIdle()
            val tag = when (name) {
                "syncing", "error" -> "synchronization"
                else -> "steam-account"
            }
            if (name == "update") {
                composeRule.onNodeWithTag("settings-update-banner").assertIsDisplayed()
            } else {
                composeRule.onNodeWithTag("settings-group-$tag").performScrollTo().assertIsDisplayed()
            }
            composeRule.onRoot().captureRoboImage("settings-states/$name/$theme/standard.png")
        }
    }

    private fun offer() = AvailableUpdate(tag = "v2.0.0", versionName = "2.0.0", versionCode = 2_000_000,
        releaseName = "Release", releaseNotes = "Release notes", apkName = "app.apk",
        apkUrl = "https://example.test/app", checksumUrl = "https://example.test/sum")
}
