package com.example.backlogium.ui.gamedetail

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.decode.DataSource
import coil.request.SuccessResult
import com.example.backlogium.data.agent.DesktopLaunchState
import com.example.backlogium.data.agent.LaunchAvailability
import com.example.backlogium.domain.GameArtworkPreference
import com.example.backlogium.domain.GameArtworkVariant
import com.example.backlogium.domain.VisibilityChangeEffect
import com.example.backlogium.gamification.RarityStanding
import com.example.backlogium.ui.components.ProfileHeaderStrip
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.shell.ProfileHeaderUiState
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run on the 320 dp test emulator with TalkBack active and detailTalkBackFontScale set. */
@RunWith(AndroidJUnit4::class)
class GameDetailTalkBackTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    @Suppress("DEPRECATION") // The fixture keeps Coil's loader local to this composition.
    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun menuFocusHideAndDesktopLaunchAcrossThemesAndPresentations() {
        val scale = InstrumentationRegistry.getArguments().getString("detailTalkBackFontScale")?.toFloatOrNull()
        assumeTrue("Needs a TalkBack test device configured at 320 dp", scale != null)
        val configuration = compose.activity.resources.configuration
        assertEquals(320, configuration.screenWidthDp)
        assertEquals(scale!!, configuration.fontScale, 0.01f)

        val automation = InstrumentationRegistry.getInstrumentation()
            .getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val accessibility = compose.activity.getSystemService(AccessibilityManager::class.java)
        compose.waitUntil(10_000) {
            accessibility.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.name.endsWith(".TalkBackService") }
        }
        val dark = mutableStateOf(true)
        val presentation = mutableStateOf(GameDetailPresentation.FULL_DESTINATION)
        val hide = mutableStateOf<VisibilityChangeEffect?>(null)
        val loader = ImageLoader.Builder(compose.activity).components {
            val banner = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(0xff386fa0.toInt()) }
            add(coil.intercept.Interceptor { chain ->
                SuccessResult(BitmapDrawable(compose.activity.resources, banner), chain.request, DataSource.MEMORY_CACHE)
            })
        }.build()
        try {
            compose.setContent {
                BacklogiumTheme(darkTheme = dark.value) {
                    CompositionLocalProvider(LocalImageLoader provides loader) {
                        Scaffold(topBar = {
                            ProfileHeaderStrip(ProfileHeaderUiState(loading = false, configured = true, personaName = "Player"))
                        }) { padding ->
                            if (presentation.value == GameDetailPresentation.COLLECTION_OVERLAY) {
                                GameDetailOverlay(
                                    appId = 10,
                                    onDismiss = {},
                                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                ) { Detail(presentation.value, hide.value, { hide.value = it }) }
                            } else {
                                Box(Modifier.fillMaxSize().padding(padding)) {
                                    Detail(presentation.value, hide.value, { hide.value = it })
                                }
                            }
                        }
                    }
                }
            }

            for (theme in listOf(true, false)) {
                for (mode in GameDetailPresentation.entries) {
                    compose.runOnIdle {
                        dark.value = theme
                        presentation.value = mode
                    }
                    val scenario = "$mode, dark=$theme, fontScale=$scale"
                    val launch = compose.onNodeWithText("Play on Desktop")
                    val viewport = compose.onNodeWithTag("game-detail-list").getUnclippedBoundsInRoot()
                    val launchBounds = launch.getUnclippedBoundsInRoot()
                    assertTrue("$scenario: Play on Desktop $launchBounds fits in $viewport", launchBounds.bottom <= viewport.bottom)
                    launch.assertIsDisplayed().assertIsEnabled()

                    focus(automation, "Focus game")
                    val menu = focus(automation, "More actions for Portal")
                    assertEquals("android.widget.Button", menu.className.toString())
                    assertTrue(menu.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                    val menuItems = listOf(
                        "View on Steam", "Add to collection", "Remove from Focus", "Change cover",
                        "About these numbers", "Hide this game",
                    )
                    for (label in menuItems) {
                        focus(automation, label)
                    }

                    click(automation, "About these numbers")
                    compose.onNodeWithTag("about-these-numbers-panel").assertIsDisplayed()
                    focus(automation, "About these numbers")
                    click(automation, "Close")
                    compose.onNodeWithTag("about-these-numbers-panel").assertDoesNotExist()
                    click(automation, "More actions for Portal")
                    click(automation, "Hide this game")
                    compose.onNodeWithText("Hide Portal?").assertIsDisplayed()
                    focus(automation, "Hide Portal?")
                    compose.onNodeWithText("XP: 1000 → 500").assertIsDisplayed()
                    compose.onNodeWithText("Level drops: 3 → 2").assertIsDisplayed()
                    compose.onNodeWithText("Portal stops being a Focus game. Unhiding does not restore that.").assertIsDisplayed()
                    click(automation, "Cancel")
                    compose.onNodeWithText("Hide Portal?").assertDoesNotExist()
                    focus(automation, "Focus game")
                    Log.i("BacklogiumTalkBack", "$scenario passed")
                }
            }
        } finally {
            loader.shutdown()
        }
    }

    @Composable
    private fun Detail(
        presentation: GameDetailPresentation,
        hide: VisibilityChangeEffect?,
        setHide: (VisibilityChangeEffect?) -> Unit,
    ) {
        GameDetailContent(
            GameDetailUiState(
                loading = false,
                gameName = "Portal",
                summary = GameSummaryUi(
                    playtimeMinutes = 300, trackedMinutes = 60, importedMinutes = 240,
                    isGoal = true, mainStoryMinutes = 480,
                    achievementsUnlocked = 1, achievementsTotal = 2, xpContributed = 120,
                ),
                rarityStanding = RarityStanding.Result(2, 1, 0.365, 36.5),
                installation = DesktopInstallationUi("Gaming PC", 18_000_000_000, 1_768_464_000_000),
                desktopLaunch = DesktopLaunchState("fixture", LaunchAvailability.READY),
                hideEffect = hide,
            ),
            appId = 10,
            presentation = presentation,
            artworkState = ArtworkActionState(GameArtworkPreference(10, GameArtworkVariant.HEADER, "fixture")),
            actions = GameDetailActions(
                onHide = { setHide(VisibilityChangeEffect(listOf(10), listOf("Portal"), true, 1_000, 500, 3, 2, listOf("Portal"))) },
                onDismissHide = { setHide(null) },
            ),
        )
    }

    private fun focus(automation: UiAutomation, label: String): AccessibilityNodeInfo {
        val target = node(automation, label)
        if (!target.isAccessibilityFocused) {
            automation.executeAndWaitForEvent(
                { assertTrue("Accessibility can focus $label", target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) },
                { event ->
                    event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED &&
                        (event.source?.label() == label || event.contentDescription?.toString() == label ||
                            event.text.any { it.toString() == label })
                },
                5_000,
            )
        }
        return target
    }

    private fun click(automation: UiAutomation, label: String) {
        val target = generateSequence(node(automation, label)) { it.parent }.firstOrNull { it.isClickable }
        assertTrue("Accessibility can activate $label", target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun node(automation: UiAutomation, label: String): AccessibilityNodeInfo {
        var match: AccessibilityNodeInfo? = null
        compose.waitUntil(5_000) {
            match = automation.rootInActiveWindow?.findVisible(label)
            match != null
        }
        return checkNotNull(match)
    }

    private fun AccessibilityNodeInfo.findVisible(label: String): AccessibilityNodeInfo? {
        if (isVisibleToUser && label() == label) return this
        for (index in 0 until childCount) {
            getChild(index)?.findVisible(label)?.let { return it }
        }
        return null
    }

    private fun AccessibilityNodeInfo.label(): String? = contentDescription?.toString() ?: text?.toString()
}
