package com.example.backlogium.ui.components

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.backlogium.data.repo.LivePresence
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.shell.ProfileHeaderUiState
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shell header as the entry to the player profile: one button, named, and big enough to hit. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileHeaderSemanticsTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val state = ProfileHeaderUiState(
        loading = false, configured = true, personaName = "Fixture Player", presence = LivePresence.ONLINE,
    )

    @Test fun theHeaderIsOneButtonThatOpensTheProfileAndAnnouncesWhoAndPresence() {
        var opened = 0
        compose.setContent { BacklogiumTheme { ProfileHeaderStrip(state, onOpenProfile = { opened++ }) } }

        val node = compose.onNodeWithTag(PROFILE_HEADER_TAG).fetchSemanticsNode()
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        assertEquals("Open your profile", node.config[SemanticsActions.OnClick].label)
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertEquals(listOf("Fixture Player", "Online"), text)
        val minimum = with(compose.density) { 48.dp.toPx() }
        assertTrue("header is ${node.size.height}px tall", node.size.height >= minimum)

        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()
        assertEquals(1, opened)
    }

    @Test fun withoutAnEntryTheHeaderStaysInert() {
        compose.setContent { BacklogiumTheme { ProfileHeaderStrip(state) } }

        val node = compose.onNodeWithTag(PROFILE_HEADER_TAG).fetchSemanticsNode()
        assertNull(node.config.getOrNull(SemanticsActions.OnClick))
    }
}
