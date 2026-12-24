package com.example.backlogium.ui.profile

import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.BuildConfig
import com.example.backlogium.MainActivity
import com.example.backlogium.data.repo.LivePresence
import com.example.backlogium.ui.ROUTE_PLAYER_PROFILE
import com.example.backlogium.ui.components.PROFILE_HEADER_TAG
import com.example.backlogium.ui.components.ProfileHeaderStrip
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.navigateToTopLevelDestination
import com.example.backlogium.ui.openPlayerProfile
import com.example.backlogium.ui.shell.ProfileHeaderUiState
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private fun deviceBack() {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent 4")).use { it.readBytes() }
}

private fun tabMatcher(label: String): SemanticsMatcher = (hasText(label) or hasContentDescription(label)) and isSelectable()

/**
 * The real shell: the header opens the profile from a tab and from inside the Settings graph, the
 * profile hides the shell header and bottom navigation, and Back returns to the origin intact.
 *
 * Runs on a debug build, whose credentials are seeded from `local.properties`; the header only
 * renders for a configured account. A build without one skips these tests. Made-up values are
 * enough, because no sync is needed — the header and the profile both render from what is stored.
 */
class PlayerProfileShellDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before fun requireAccount() = assumeTrue(
        "Set steam.apiKey and steam.steamId in local.properties to run this test. Made-up values work.",
        BuildConfig.STEAM_API_KEY.isNotBlank() && BuildConfig.STEAM_ID.isNotBlank(),
    )

    private fun AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>.exists(matcher: SemanticsMatcher) =
        runCatching { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    /** Past the notification permission prompt and any first-run takeover, with the header shown. */
    private fun reachShell() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val appPackage = instrumentation.targetContext.packageName
        var lastBack = System.currentTimeMillis()
        compose.waitUntil(60_000) {
            val root = automation.rootInActiveWindow
            val activePackage = root?.packageName?.toString()
            when {
                root != null && activePackage?.endsWith("permissioncontroller") == true -> {
                    root.findAccessibilityNodeInfosByViewId("com.android.permissioncontroller:id/permission_deny_button")
                        .firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    false
                }
                compose.exists(tabMatcher("Library")) -> compose.exists(SemanticsMatcher.expectValue(
                    androidx.compose.ui.semantics.SemanticsProperties.TestTag, PROFILE_HEADER_TAG,
                ))
                activePackage == appPackage -> {
                    // A pushed first-run route (setup or onboarding) hides the tabs; Back leaves it.
                    if (System.currentTimeMillis() - lastBack > 3_000) {
                        deviceBack()
                        lastBack = System.currentTimeMillis()
                    }
                    false
                }
                else -> false
            }
        }
    }

    private fun assertProfileShownWithoutShellChrome() {
        compose.waitUntil(10_000) { compose.exists(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.TestTag, "profile-back",
        )) }
        compose.onNodeWithText("Profile").assertIsDisplayed()
        compose.onNodeWithTag(PROFILE_HEADER_TAG).assertDoesNotExist()
        compose.onNodeWithTag("app-bottom-indicator").assertDoesNotExist()
    }

    @Test fun libraryHeaderOpensTheProfileWithoutShellChromeAndBackRestoresLibrary() {
        reachShell()
        compose.onNode(tabMatcher("Library")).performClick()
        compose.onNode(tabMatcher("Library")).assertIsSelected()

        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()
        assertProfileShownWithoutShellChrome()

        deviceBack()
        compose.waitUntil(10_000) { compose.exists(tabMatcher("Library")) }
        compose.onNode(tabMatcher("Library")).assertIsSelected()
        compose.onNodeWithTag(PROFILE_HEADER_TAG).assertIsDisplayed()
    }

    @Test fun anUnsavedSettingsDraftSurvivesOpeningTheProfileAndReturning() {
        reachShell()
        compose.onNode(tabMatcher("Settings")).performClick()
        compose.onNodeWithTag("settings-overview-title").assertIsDisplayed()
        compose.onNodeWithTag("settings-group-gameplay").performScrollTo().performClick()
        compose.onNodeWithText("Daily quest goal (minutes)").performScrollTo().performTextReplacement("123")

        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()
        assertProfileShownWithoutShellChrome()

        deviceBack()
        compose.waitUntil(10_000) { compose.exists(hasText("Daily quest goal (minutes)")) }
        compose.onNodeWithText("Daily quest goal (minutes)").performScrollTo().assertTextContains("123")
    }
}

/**
 * Stacking through game detail, which needs a synced game the real shell cannot have on a fresh
 * install. This host uses the shell's own pieces — the profile route and its single-profile
 * helper, the header strip, the bottom navigation, and the profile content with its highlight
 * callback — and the shell's rule that the header is absent on the profile route.
 */
class PlayerProfileStackingDeviceTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var navController: NavHostController

    private val header = ProfileHeaderUiState(
        loading = false, configured = true, personaName = "Fixture Player", presence = LivePresence.ONLINE,
    )
    private val profile = PlayerProfileUiState.Ready(
        identityVisible = true,
        hero = ProfileHero("Fixture Player", null, ProfileProgression(3, 10, 100, 210, 1, 2, false, true)),
        freshness = ProfileFreshness.Synced(1L),
        lifetime = ProfileLifetime(
            ProfileSteamFigures(steamLevel = 7, gamesOwned = 12, playtimeMinutes = 600),
            achievementsUnlocked = 3,
            ProfileTracked.Since(LocalDate.of(2026, 11, 10), activeDays = 1, questMetDays = 1),
        ),
        highlights = ProfileHighlights(null, listOf(ProfileUnlock(440, "Deep Orchard", "Root Cellar", 1L, null, null))),
    )

    private fun setContent() {
        compose.setContent {
            BacklogiumTheme {
                val nav = rememberNavController().also { navController = it }
                val entry by nav.currentBackStackEntryAsState()
                val route = entry?.destination?.route
                Scaffold(
                    topBar = {
                        if (route != ROUTE_PLAYER_PROFILE) ProfileHeaderStrip(header, onOpenProfile = { nav.openPlayerProfile() })
                    },
                    bottomBar = { AppBottomNavigation(route, { nav.navigateToTopLevelDestination(it.route) }) },
                ) { padding ->
                    NavHost(nav, Destination.LIBRARY.route, Modifier.padding(padding)) {
                        composable(Destination.LIBRARY.route) {
                            TextButton(onClick = { nav.navigate("game_detail/730") }) { Text("Open Harbor Lights") }
                        }
                        composable("game_detail/{appId}", listOf(navArgument("appId") { type = NavType.LongType })) {
                            Column { Text("Game ${it.arguments?.getLong("appId")}") }
                        }
                        composable(ROUTE_PLAYER_PROFILE) {
                            PlayerProfileContent(profile, onBack = { nav.popBackStack() }, onIdentityVisibleChange = {},
                                onOpenGame = { appId -> nav.navigate("game_detail/$appId") })
                        }
                    }
                }
            }
        }
    }

    private fun routes(): List<String> = compose.runOnIdle {
        navController.currentBackStack.value.mapNotNull { it.destination.route }.filter { it != navController.graph.route }
    }

    @Test fun theHeaderOnGameDetailOpensTheProfileAboveItAndBackReturnsThere() {
        setContent()
        compose.onNodeWithText("Open Harbor Lights").performClick()
        compose.onNodeWithText("Game 730").assertIsDisplayed()

        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()
        compose.onNodeWithTag("profile-back").assertIsDisplayed()
        assertEquals(listOf("library", "game_detail/{appId}", ROUTE_PLAYER_PROFILE), routes())

        deviceBack()
        compose.onNodeWithText("Game 730").assertIsDisplayed()
    }

    @Test fun profileToGameToHeaderReturnsToTheSameProfile() {
        setContent()
        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()
        val profileEntry = compose.runOnIdle { navController.currentBackStackEntry!!.id }

        compose.onNodeWithTag("profile-recent-0").performScrollTo().performClick()
        compose.onNodeWithText("Game 440").assertIsDisplayed()
        compose.onNodeWithTag(PROFILE_HEADER_TAG).performClick()

        compose.onNodeWithTag("profile-back").assertIsDisplayed()
        assertEquals(listOf("library", ROUTE_PLAYER_PROFILE), routes())
        assertEquals(profileEntry, compose.runOnIdle { navController.currentBackStackEntry!!.id })
    }
}
