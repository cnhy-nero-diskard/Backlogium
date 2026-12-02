package com.example.backlogium.ui.library

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.key
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.data.network.ConnectivityStatus
import com.example.backlogium.ui.analytics.AnalyticsActions
import com.example.backlogium.ui.analytics.AnalyticsContent
import com.example.backlogium.ui.analytics.AnalyticsGame
import com.example.backlogium.ui.analytics.AnalyticsUiState
import com.example.backlogium.ui.components.OfflineStatus
import com.example.backlogium.ui.history.HistoryContent
import com.example.backlogium.ui.history.HistoryUiState
import com.example.backlogium.ui.home.HomeContent
import com.example.backlogium.ui.home.HomeUiState
import com.example.backlogium.ui.settings.SettingsOverviewScreen
import com.example.backlogium.ui.settings.SettingsUiState
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.navigation.NavigationViewport
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.rememberNavigationBackdrop
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Captures production Library content and bar while checking viewport ownership and system Back. */
@RunWith(AndroidJUnit4::class)
class LibraryInsetCaptureTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun onlyTheFiveTopLevelRoutesShowTheirSelectedTab() {
        val route = mutableStateOf<String?>(null)
        val output = File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "library-insets",
        ).apply { mkdirs() }
        composeRule.setContent {
            BacklogiumTheme {
                Box(Modifier.width(375.dp)) {
                    AppBottomNavigation(route.value, {}, Modifier.testTag("app-bottom-bar"))
                }
            }
        }
        Destination.entries.forEach { destination ->
            composeRule.runOnUiThread { route.value = destination.route }
            val barNode = composeRule.onNodeWithTag("app-bottom-bar").assertIsDisplayed()
            val bar = barNode.getBoundsInRoot()
            val tab = composeRule.onNodeWithText(destination.label).assertIsSelected()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).getBoundsInRoot()
            assertTrue(destination.label, tab.left >= bar.left + 7.dp && tab.right <= bar.right - 7.dp)
            assertTrue(destination.label, tab.top >= bar.top + 7.dp && tab.bottom <= bar.bottom - 7.dp)
            if (destination == Destination.HOME || destination == Destination.SETTINGS) {
                File(output, "capsule-${destination.route}.png").outputStream().use {
                    barNode.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
        listOf(
            null, "settings_graph", "onboarding", "setup", "hltb_review?appId={appId}",
            "diagnostics", "game_detail/{appId}", "collections", "collection/{collectionId}",
            "smart_collection/{collectionId}", "gap_plan", "settings/account-sync",
            "settings/gameplay", "settings/data-privacy", "settings/advanced", "hidden_games",
            "cloud_activity", "a_future_pushed_screen",
        ).forEach { pushedRoute ->
            composeRule.runOnUiThread { route.value = pushedRoute }
            composeRule.onNodeWithTag("app-bottom-bar").assertDoesNotExist()
        }
    }

    @Test fun selectorMovesBetweenTabsAndRespectsReducedMotion() {
        val tab = mutableStateOf(Destination.HOME)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val motionScale = Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        )
        composeRule.setContent {
            BacklogiumTheme {
                Box(Modifier.width(375.dp)) {
                    AppBottomNavigation(tab.value.route, { tab.value = it })
                }
            }
        }
        val indicator = composeRule.onNodeWithTag("app-bottom-indicator")
        val home = composeRule.onNodeWithText("Home")
        val settings = composeRule.onNodeWithText("Settings")
        val homeLeft = indicator.getBoundsInRoot().left
        val settingsLeft = settings.getBoundsInRoot().left

        composeRule.mainClock.autoAdvance = false
        try {
            settings.performClick()
            composeRule.mainClock.advanceTimeByFrame()
            settings.assertIsSelected()
            if (motionScale == 0f) {
                assertEquals(settingsLeft.value, indicator.getBoundsInRoot().left.value, 1f)
            } else {
                composeRule.mainClock.advanceTimeBy((110 * motionScale).toLong())
                val inFlight = indicator.getBoundsInRoot().left
                assertTrue("The selector should be between the tabs", inFlight > homeLeft && inFlight < settingsLeft)
            }

            home.performClick()
            composeRule.mainClock.advanceTimeByFrame()
            home.assertIsSelected()
            if (motionScale > 0f) {
                assertTrue("A second tap should keep the selector in motion", indicator.getBoundsInRoot().left > homeLeft)
                composeRule.mainClock.advanceTimeBy((300 * motionScale).toLong())
            }
            assertEquals(homeLeft.value, indicator.getBoundsInRoot().left.value, 1f)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test fun capsuleBlursAndUpdatesTheContentBehindIt() {
        val reversed = mutableStateOf(false)
        composeRule.setContent {
            BacklogiumTheme(darkTheme = false) {
                val backdrop = rememberNavigationBackdrop()
                val route = Destination.HOME.route
                Scaffold(bottomBar = {
                    AppBottomNavigation(route, {}, Modifier.testTag("app-bottom-bar"), backdrop)
                }) { insets ->
                    NavigationViewport(route, insets, backdrop) {
                        Canvas(Modifier.fillMaxSize()) {
                            val left = if (reversed.value) Color.White else Color.Black
                            val right = if (reversed.value) Color.Black else Color.White
                            val half = size.width / 2f
                            drawRect(left, size = Size(half, size.height))
                            drawRect(right, topLeft = Offset(half, 0f), size = Size(half, size.height))
                        }
                    }
                }
            }
        }
        fun sample(): Triple<Float, Float, Float> {
            val image = composeRule.onNodeWithTag("app-bottom-bar").captureToImage()
            val pixels = image.toPixelMap()
            val y = image.height / 8
            return Triple(pixels[image.width / 3, y].red, pixels[image.width / 2, y].red,
                pixels[image.width * 2 / 3, y].red)
        }
        val (dark, seam, light) = sample()
        assertTrue("Backdrop seam should be softened across the capsule", seam > dark + 0.025f && seam < light - 0.025f)
        composeRule.runOnIdle { reversed.value = true }
        val (newLight, _, newDark) = sample()
        assertTrue("Backdrop should follow content changes", newLight > dark + 0.06f && newDark < light - 0.06f)
    }

    @Test fun narrowOfflineTabsLeaveTheLastContentReachableAtLargeText() {
        val tab = mutableStateOf(Destination.HOME)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                BacklogiumTheme {
                    Scaffold(
                        modifier = Modifier.width(320.dp),
                        topBar = { OfflineStatus(ConnectivityStatus.OFFLINE) },
                        bottomBar = {
                            AppBottomNavigation(tab.value.route, { tab.value = it }, Modifier.testTag("app-bottom-bar"))
                        },
                    ) { padding ->
                        NavigationViewport(tab.value.route, padding) {
                            key(tab.value) {
                                when (tab.value) {
                                    Destination.HOME -> HomeContent(HomeUiState(loading = false))
                                    Destination.LIBRARY -> LibraryContent(
                                        LibraryUiState(loading = false, libraryEmpty = false, backlog = (1..20).map {
                                            BacklogGameUi(it.toLong(), "Library game $it", "", playtimeForever = 60)
                                        }),
                                    )
                                    Destination.HISTORY -> HistoryContent(HistoryUiState(loading = false, hasOlderHistory = true))
                                    Destination.ANALYTICS -> AnalyticsContent(
                                        AnalyticsUiState(loading = false, topGames = listOf(AnalyticsGame(1, "Last game", "", 60))), AnalyticsActions(),
                                    )
                                    Destination.SETTINGS -> SettingsOverviewScreen(SettingsUiState()) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        val targets = listOf(
            Destination.HOME to hasText("New"),
            Destination.LIBRARY to hasText("Library game 20"),
            Destination.HISTORY to hasText("Load older"),
            Destination.ANALYTICS to hasText("Last game"),
            Destination.SETTINGS to androidx.compose.ui.test.hasTestTag("settings-group-advanced"),
        )
        for ((destination, target) in targets) {
            val tabButton = composeRule.onNode(hasContentDescription(destination.label))
            tabButton.performClick().assertIsSelected().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100000f) }
            composeRule.waitForIdle()
            val item = composeRule.onAllNodes(target).onLast()
            item.assertIsDisplayed()
            assertTrue(destination.label, item.getBoundsInRoot().bottom <=
                composeRule.onNodeWithTag("app-bottom-bar").getBoundsInRoot().top)
            if (destination == Destination.HOME) {
                composeRule.onNode(hasContentDescription("Collection actions")).performClick()
                composeRule.onNodeWithText("View all").assertIsDisplayed()
                ParcelFileDescriptor.AutoCloseInputStream(
                    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 4"),
                ).use { it.readBytes() }
                composeRule.onNodeWithText("View all").assertDoesNotExist()
                tabButton.assertIsSelected()
            }
        }
    }

    @Test fun finalItemsAndSystemBackRespectTheShellInBothThemesAndAtLargeFont() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val output = File(instrumentation.targetContext.getExternalFilesDir(null), "library-insets")
            .apply { mkdirs() }
        val density = mutableStateOf(GameListDensity.LIST)
        val dark = mutableStateOf(false)
        val fontScale = mutableStateOf(1f)
        val visit = LibraryVisitState()
        var scaffoldBottomPx = 0
        var systemBottomPx = 0
        composeRule.setContent {
            val physicalDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(physicalDensity.density, fontScale.value),
            ) {
                BacklogiumTheme(darkTheme = dark.value) {
                    val navController = rememberNavController()
                    val entry by navController.currentBackStackEntryAsState()
                    val localDensity = LocalDensity.current
                    val navigationInsets = WindowInsets.navigationBars
                    val backdrop = rememberNavigationBackdrop()
                    Scaffold(
                        bottomBar = {
                            AppBottomNavigation(
                                entry?.destination?.route,
                                { navController.navigate(it.route) },
                                Modifier.testTag("app-bottom-bar"),
                                backdrop,
                            )
                        },
                    ) { innerPadding ->
                        SideEffect {
                            scaffoldBottomPx = with(localDensity) {
                                innerPadding.calculateBottomPadding().roundToPx()
                            }
                            systemBottomPx = navigationInsets.getBottom(localDensity)
                        }
                        NavigationViewport(entry?.destination?.route, innerPadding, backdrop) {
                        NavHost(
                            navController,
                            startDestination = "library",
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable("library") {
                                LibraryContent(
                                    state = LibraryUiState(
                                        loading = false,
                                        libraryEmpty = false,
                                        density = density.value,
                                        backlog = (1..18).map { index ->
                                            BacklogGameUi(
                                                appId = index.toLong(),
                                                name = if (index == 18) "Fixture Final Game" else "Fixture Game $index",
                                                iconUrl = "",
                                                playtimeForever = index * 60,
                                            )
                                        },
                                    ),
                                    visit = visit,
                                    actions = LibraryContentActions(
                                        onOpenGameDetail = { navController.navigate("game_detail/$it") },
                                    ),
                                )
                            }
                            composable("game_detail/{appId}") {
                                Box(Modifier.fillMaxSize()) { Text("Pushed game detail") }
                            }
                        }
                        }
                    }
                }
            }
        }
        val metrics = mutableListOf<String>()
        listOf(false, true).forEach { darkTheme ->
            listOf(1f, 1.3f).forEach { scale ->
                GameListDensity.entries.forEach { mode ->
                    composeRule.runOnUiThread {
                        dark.value = darkTheme
                        fontScale.value = scale
                        density.value = mode
                    }
                    composeRule.waitForIdle()
                    if (mode == GameListDensity.LIST && scale == 1f) {
                        composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
                            it(0f, -100000f)
                        }
                        composeRule.waitForIdle()
                        val theme = if (darkTheme) "dark" else "light"
                        File(output, "$theme-under-capsule.png").outputStream().use {
                            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                    composeRule.onNode(hasScrollAction())
                        .performScrollToNode(hasText("Fixture Final Game"))
                    composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2000f) }
                    composeRule.waitForIdle()
                    val viewport = composeRule.onNode(hasScrollAction()).getBoundsInRoot()
                    val bar = composeRule.onNodeWithTag("app-bottom-bar").getBoundsInRoot()
                    assertTrue("Content scrolls behind the capsule", viewport.bottom > bar.bottom)
                    val finalItem = composeRule.onNode(hasText("Fixture Final Game") and hasClickAction())
                    finalItem.assertIsDisplayed()
                    val finalBounds = finalItem.getBoundsInRoot()
                    assertTrue("Final item must fit above the bar", finalBounds.bottom <= bar.top)
                    composeRule.onNode(hasText("Library") or hasContentDescription("Library")).assertIsSelected()
                    val name = "${if (darkTheme) "dark" else "light"}-${if (scale > 1f) "large" else "standard"}-${mode.name.lowercase()}"
                    metrics += "$name: systemBottomPx=$systemBottomPx scaffoldBottomPx=$scaffoldBottomPx " +
                        "viewportBottom=${viewport.bottom} barTop=${bar.top} finalItemBottom=${finalBounds.bottom}"
                    val screenshot = instrumentation.uiAutomation.takeScreenshot()
                    File(output, "$name.png").outputStream().use {
                        screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    screenshot.recycle()
                    finalItem.performClick()
                    composeRule.onNodeWithText("Pushed game detail").assertIsDisplayed()
                    composeRule.onNodeWithTag("app-bottom-bar").assertDoesNotExist()
                    composeRule.runOnIdle {
                        assertEquals("Pushed screen retains only the system inset", systemBottomPx, scaffoldBottomPx)
                    }
                    ParcelFileDescriptor.AutoCloseInputStream(
                        instrumentation.uiAutomation.executeShellCommand("input keyevent 4"),
                    ).use { it.readBytes() }
                    composeRule.waitUntil(timeoutMillis = 5_000) {
                        composeRule.onAllNodes(hasText("Library") or hasContentDescription("Library")).fetchSemanticsNodes().isNotEmpty()
                    }
                    composeRule.waitForIdle()
                    composeRule.onNode(hasText("Library") or hasContentDescription("Library")).assertIsSelected()
                    composeRule.onNode(hasText("Fixture Final Game") and hasClickAction()).assertIsDisplayed()
                    val restoredViewport = composeRule.onNode(hasScrollAction()).getBoundsInRoot()
                    val restoredBar = composeRule.onNodeWithTag("app-bottom-bar").getBoundsInRoot()
                    assertTrue(restoredViewport.bottom > restoredBar.bottom)
                }
            }
        }
        File(output, "measurements.txt").writeText(metrics.joinToString("\n"))
    }
}
