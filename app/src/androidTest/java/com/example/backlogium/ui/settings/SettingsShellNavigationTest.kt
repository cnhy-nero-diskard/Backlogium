package com.example.backlogium.ui.settings

import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.MainActivity
import com.example.backlogium.data.hltb.OPEN_HLTB_DATASET_EXTRA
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
        compose.onNode(hasText("Automatic snapshots") and isToggleable())
            .assertHeightIsAtLeast(48.dp).assertHasClickAction()
        compose.onNodeWithTag("settings-back").assertHasClickAction()
            .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val appPackage = instrumentation.targetContext.packageName
        for (operation in listOf("Choose backup folder", "Export backup", "Import backup")) {
            compose.onNodeWithText(operation).performScrollTo().performClick()
            compose.waitUntil(10_000) {
                automation.rootInActiveWindow?.packageName?.toString()?.endsWith("documentsui") == true
            }
            // The picker may remember a nested folder or have the keyboard open.
            repeat(4) {
                if (automation.rootInActiveWindow?.packageName?.toString()?.endsWith("documentsui") == true) {
                    deviceBack()
                    automation.waitForIdle(250, 5_000)
                }
            }
            compose.waitUntil(10_000) {
                automation.rootInActiveWindow?.packageName?.toString() == appPackage
            }
            compose.onNodeWithTag("settings-detail-title").assertTextEquals("Backups & snapshots")
        }
        compose.onNodeWithText("Choose backup folder").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Backups & snapshots")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Storage & backups")
        deviceBack()
        compose.onNode(hasSetTextAction()).assertTextContains("backup")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-group-about").assertIsDisplayed()
    }

    @Test fun searchHighlightsTheControlAndRestoresTheScrolledResults() {
        openSettings()
        compose.onNodeWithContentDescription("Search settings").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("retention")
        compose.onNodeWithText("Snapshots to keep").performClick()
        compose.onNode(hasStateDescription("Search match")).assertIsDisplayed().assertTextContains("Snapshots to keep")
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("a")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Enter address"))
        val resultScroll = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        org.junit.Assert.assertTrue(resultScroll > 0f)
        compose.onNodeWithText("Enter address").performClick()
        compose.activityRule.scenario.recreate()
        deviceBack()
        compose.onNode(hasSetTextAction()).assertTextContains("a")
        val restored = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value()
        org.junit.Assert.assertEquals(resultScroll, restored, 0.01f)
    }

    @Test fun privacyShortcutsOpenTheirOwningSettings() {
        openSettings()
        compose.onNodeWithTag("settings-group-privacy").performScrollTo().performClick()
        for ((shortcut, page) in listOf(
            "Steam API key" to "Steam account",
            "Android notifications" to "Notifications",
            "Cloud reader" to "Cloud connection",
            "Completion-time sharing" to "Completion times",
        )) {
            compose.onNodeWithText(shortcut).performScrollTo().performClick()
            compose.onNodeWithTag("settings-detail-title").assertTextEquals(page)
            deviceBack()
            compose.onNodeWithTag("settings-detail-title").assertTextEquals("Privacy & permissions")
        }
    }

    @Test fun warmDatasetIntentOpensCompletionTimesAndSurvivesRecreation() {
        openSettings()
        compose.onNodeWithTag("settings-group-about").performScrollTo().performClick()
        val activity = compose.activity
        activity.startActivity(Intent(activity.intent)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(OPEN_HLTB_DATASET_EXTRA, 12L))

        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Completion times")
        compose.onNodeWithText("Check for a newer dataset").performScrollTo().assertIsEnabled()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Completion times")
    }

    @Test fun unsavedRulesHistoryReadinessAndNotificationControlsRemainReachable() {
        openSettings()
        compose.onNodeWithTag("settings-group-gameplay").performScrollTo().performClick()
        val goal = compose.onNodeWithText("Daily quest goal (minutes)").performScrollTo()
        goal.performClick().performTextReplacement("123")
        goal.assertTextContains("123").performImeAction()
        compose.waitUntil(5_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == false
        }
        compose.onNodeWithText("Review rule changes").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Apply new rules?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Apply new rules?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithText("Unsaved rule changes").assertIsDisplayed()
        compose.onNode(isDialog()).assertExists()
        compose.onNode(hasText("Discard") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithTag("settings-group-synchronization").performScrollTo().performClick()
        compose.onNodeWithText("Steam history").performScrollTo().performClick()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Steam history")
        compose.onNodeWithText("Review synchronization").performScrollTo().performClick()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Synchronization")
        deviceBack()
        compose.onNodeWithTag("settings-detail-title").assertTextEquals("Steam history")
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-group-notifications").performScrollTo().performClick()
        compose.onNodeWithText("Achievement unlock alerts").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Daily quota").performScrollTo().assertExists()
    }
}
