package com.example.backlogium.ui.gamedetail

import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.backlogium.R
import com.example.backlogium.data.agent.DesktopLaunchState
import com.example.backlogium.data.agent.LaunchAttempt
import com.example.backlogium.data.agent.LaunchAvailability
import com.example.backlogium.data.agent.LaunchPresence
import com.example.backlogium.data.agent.LaunchResponse
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DesktopLaunchControlTest {
    @get:Rule val rule = createAndroidComposeRule<ScreenshotTestActivity>()

    @Test
    fun availabilityShowsCurrentStatusAndControls() {
        val state = mutableStateOf(DesktopLaunchState("test", LaunchAvailability.READY))
        var launches = 0
        var checks = 0
        rule.setContent { DesktopLaunchControl(state.value, { checks++ }, { launches++ }) }
        node(R.string.desktop_launch_action).assertIsEnabled().performClick()
        assertEquals(1, launches)
        val cases = listOf(
            Triple(LaunchAvailability.NOT_INSTALLED, R.string.desktop_launch_not_installed, false),
            Triple(LaunchAvailability.CHECKING, R.string.desktop_checking, false),
            Triple(LaunchAvailability.UNCHECKED, R.string.desktop_launch_unchecked, true),
            Triple(LaunchAvailability.REPORT_UNAVAILABLE, R.string.desktop_report_unavailable, true),
            Triple(LaunchAvailability.UNREACHABLE, R.string.desktop_unreachable, true),
            Triple(LaunchAvailability.UNVERIFIED, R.string.desktop_unverified, true),
            Triple(LaunchAvailability.AUTHENTICATION_FAILED, R.string.desktop_authentication_failed, true),
            Triple(LaunchAvailability.UPDATE_REQUIRED, R.string.desktop_launch_update_required, true),
        )
        for ((availability, message, retry) in cases) {
            rule.runOnIdle { state.value = state.value.copy(availability = availability) }
            node(R.string.desktop_launch_action).assertDoesNotExist()
            node(message).assertIsDisplayed()
            if (retry) node(R.string.desktop_launch_check_again).performClick()
            else node(R.string.desktop_launch_check_again).assertDoesNotExist()
        }
        assertEquals(cases.count { it.third }, checks)
    }

    @Test
    fun progressAndEachResultAreVisibleWithAnimationsDisabled() {
        Settings.Global.putFloat(rule.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val state = mutableStateOf(DesktopLaunchState("test", LaunchAvailability.READY, LaunchAttempt.Sending))
        rule.setContent { DesktopLaunchControl(state.value, {}, {}) }
        node(R.string.desktop_launch_sending).assertIsDisplayed()
        node(R.string.desktop_launch_action).assertIsNotEnabled()
        rule.runOnIdle { state.value = state.value.copy(attempt = LaunchAttempt.Acknowledged()) }
        node(R.string.desktop_launch_checking_steam).assertIsDisplayed()
        node(R.string.desktop_launch_action).assertIsNotEnabled()
        for ((presence, message) in listOf(
            LaunchPresence.MATCH to R.string.desktop_launch_steam_match,
            LaunchPresence.NO_MATCH to R.string.desktop_launch_steam_no_match,
            LaunchPresence.NO_INTERNET to R.string.desktop_launch_steam_no_internet,
            LaunchPresence.UNAVAILABLE to R.string.desktop_launch_steam_unavailable,
        )) {
            rule.runOnIdle { state.value = state.value.copy(attempt = LaunchAttempt.Acknowledged(presence)) }
            node(R.string.desktop_launch_requested).assertIsDisplayed()
            node(message).assertIsDisplayed()
            node(R.string.desktop_launch_action).assertIsEnabled()
        }
        rule.runOnIdle {
            state.value = state.value.copy(attempt = LaunchAttempt.Refused(LaunchResponse.Refused.INVOCATION_FAILED))
        }
        node(R.string.desktop_launch_refused_invocation).assertIsDisplayed()
        rule.runOnIdle {
            state.value = state.value.copy(
                attempt = LaunchAttempt.Refused(LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED),
            )
        }
        node(R.string.desktop_launch_refused_authorization).assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(attempt = LaunchAttempt.Unknown) }
        node(R.string.desktop_launch_unknown).assertIsDisplayed()
    }

    private fun node(message: Int) = rule.onNodeWithText(rule.activity.getString(message))
}
