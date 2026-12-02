package com.example.backlogium.ui.settings

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.MainActivity
import org.junit.Rule
import org.junit.Test

class SettingsShellNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun deviceBack() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent 4")).use { it.readBytes() }
        compose.waitForIdle()
    }

    private fun openSettings() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(15_000) {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString()?.endsWith("permissioncontroller") == true) {
                root.findAccessibilityNodeInfosByViewId("com.android.permissioncontroller:id/permission_deny_button")
                    .firstOrNull()?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                false
            } else {
                runCatching {
                    compose.onAllNodesWithText("Steam Web API key").fetchSemanticsNodes().isNotEmpty() ||
                        compose.onAllNodes(hasText("Settings") or hasContentDescription("Settings")).fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
        }
        if (compose.onAllNodesWithText("Steam Web API key").fetchSemanticsNodes().isNotEmpty()) deviceBack()
        compose.onNode((hasText("Settings") or hasContentDescription("Settings")) and hasClickAction()).performClick()
        compose.onNodeWithTag("settings-overview-title").assertIsDisplayed()
    }

    @Test fun searchBackAndRecreationKeepTheOriginAndNestedOperation() {
        openSettings()
        compose.onNodeWithTag("settings-group-about").performScrollTo()
        compose.onNodeWithContentDescription("Search settings").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("backup")
        compose.onNodeWithText("Storage & backups").performClick()
        compose.onNodeWithText("Backups & snapshots").performScrollTo().performClick()
        compose.onNodeWithText("Snapshots to keep").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Backups & snapshots")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Storage & backups")
        deviceBack()
        compose.onNode(hasSetTextAction()).assertTextContains("backup")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-group-about").assertIsDisplayed()
    }

    @Test fun unsavedRulesHistoryReadinessAndNotificationControlsRemainReachable() {
        openSettings()
        compose.onNodeWithTag("settings-group-gameplay").performScrollTo().performClick()
        compose.onNodeWithText("Daily quest goal (minutes)").performScrollTo().performTextReplacement("123")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithText("Unsaved rule changes").assertIsDisplayed()
        compose.onNode(isDialog()).assertExists()
        compose.onNode(hasText("Discard") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithTag("settings-group-synchronization").performScrollTo().performClick()
        compose.onNodeWithText("Steam history").performScrollTo().performClick()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Steam history")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-group-notifications").performScrollTo().performClick()
        compose.onNodeWithText("Achievement unlock alerts").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Daily quota").performScrollTo().assertExists()
    }
}
