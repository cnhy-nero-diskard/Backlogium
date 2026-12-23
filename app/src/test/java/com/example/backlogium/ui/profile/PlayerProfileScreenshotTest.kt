package com.example.backlogium.ui.profile

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.example.backlogium.data.repo.LivePresence
import com.example.backlogium.ui.components.PROFILE_HEADER_TAG
import com.example.backlogium.ui.components.ProfileHeaderStrip
import com.example.backlogium.ui.screenshot.FIXED_SCREEN_TIME_MILLIS
import com.example.backlogium.ui.screenshot.ScreenshotTest
import com.example.backlogium.ui.shell.ProfileHeaderUiState
import com.example.backlogium.ui.screenshot.NARROW_SCREEN_QUALIFIERS
import com.example.backlogium.ui.screenshot.STANDARD_SCREEN_QUALIFIERS
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.screenshot.WithFixtureArtwork
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/**
 * The profile's first viewport is the screenshot a player shares, so each baseline captures the
 * window as opened, before any scroll: the hero and freshness line must be in it at default type.
 * The large-type captures show the reflow. The highlights captures scroll to the unlock rows.
 */
@Category(ScreenshotTest::class)
internal abstract class PlayerProfileScreenshotBase(private val width: String) {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private lateinit var previousLocale: Locale
    private lateinit var previousTimeZone: TimeZone

    @Before fun freezeEnvironment() {
        previousLocale = Locale.getDefault()
        previousTimeZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        SystemClock.setCurrentTimeMillis(FIXED_SCREEN_TIME_MILLIS)
        compose.mainClock.autoAdvance = false
    }

    @After fun restoreEnvironment() {
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousTimeZone)
    }

    private fun capture(
        name: String,
        state: PlayerProfileUiState,
        dark: Boolean,
        fontScale: Float = 1f,
        scrollToHighlights: Boolean = false,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                BacklogiumTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        WithFixtureArtwork {
                            PlayerProfileContent(state, onBack = {}, onIdentityVisibleChange = {}, onOpenGame = {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        if (scrollToHighlights) {
            compose.mainClock.autoAdvance = true
            try {
                compose.onNodeWithTag("profile-highlights").performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("profile-recent-2").assertIsDisplayed()
            } finally {
                compose.mainClock.autoAdvance = false
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("profile/$name/${if (dark) "dark" else "light"}/$width.png")
    }

    /**
     * The shell header is the profile's entry point on every tab; its trailing chevron is the
     * visible cue that it opens the profile, so it is pinned here beside the screen it opens.
     */
    private fun captureHeader(dark: Boolean) {
        val header = ProfileHeaderUiState(
            loading = false,
            configured = true,
            personaName = "An Extraordinarily Long Steam Persona Name",
            presence = LivePresence.IN_GAME,
            gameName = "Outer Reaches",
        )
        compose.setContent {
            BacklogiumTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column { ProfileHeaderStrip(header, onOpenProfile = {}) }
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.onNodeWithTag(PROFILE_HEADER_TAG)
            .captureRoboImage("profile/shell-header/${if (dark) "dark" else "light"}/$width.png")
    }

    @Test fun shellHeaderLight() = captureHeader(dark = false)
    @Test fun shellHeaderDark() = captureHeader(dark = true)

    @Test fun populatedLight() = capture("populated", PlayerProfileFixtures.populated(), dark = false)
    @Test fun populatedDark() = capture("populated", PlayerProfileFixtures.populated(), dark = true)
    @Test fun sparseLight() = capture("sparse", PlayerProfileFixtures.sparse(), dark = false)
    @Test fun sparseDark() = capture("sparse", PlayerProfileFixtures.sparse(), dark = true)
    @Test fun neverSyncedLight() = capture("never-synced", PlayerProfileFixtures.neverSynced(), dark = false)
    @Test fun neverSyncedDark() = capture("never-synced", PlayerProfileFixtures.neverSynced(), dark = true)
    @Test fun syncFailedLight() = capture("sync-failed", PlayerProfileFixtures.syncFailed(), dark = false)
    @Test fun syncFailedDark() = capture("sync-failed", PlayerProfileFixtures.syncFailed(), dark = true)
    @Test fun identityHiddenLight() = capture("identity-hidden", PlayerProfileFixtures.populated(identityVisible = false), dark = false)
    @Test fun identityHiddenDark() = capture("identity-hidden", PlayerProfileFixtures.populated(identityVisible = false), dark = true)
    @Test fun largeFontLight() = capture("large-font", PlayerProfileFixtures.imported(), dark = false, fontScale = 2f)
    @Test fun largeFontDark() = capture("large-font", PlayerProfileFixtures.imported(), dark = true, fontScale = 2f)
    @Test fun highlightsLight() = capture("highlights", PlayerProfileFixtures.populated(), dark = false, scrollToHighlights = true)
    @Test fun highlightsDark() = capture("highlights", PlayerProfileFixtures.populated(), dark = true, scrollToHighlights = true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = NARROW_SCREEN_QUALIFIERS)
internal class PlayerProfileScreenshotNarrowTest : PlayerProfileScreenshotBase("narrow")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class PlayerProfileScreenshotStandardTest : PlayerProfileScreenshotBase("standard")
