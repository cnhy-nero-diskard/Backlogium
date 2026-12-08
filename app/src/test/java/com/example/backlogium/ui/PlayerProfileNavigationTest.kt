package com.example.backlogium.ui

import androidx.compose.material3.Text
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The back stack holds at most one player profile, wherever the header is tapped from. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerProfileNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private lateinit var navController: NavHostController

    private fun setContent() {
        compose.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = "library") {
                composable("library") { Text("Library") }
                composable("game_detail/{appId}") { Text("Game") }
                composable(ROUTE_PLAYER_PROFILE) { Text("Profile") }
            }
        }
        compose.waitForIdle()
    }

    private fun routes(): List<String> = compose.runOnIdle {
        navController.currentBackStack.value.mapNotNull { it.destination.route }
            .filter { it != navController.graph.route }
    }

    private fun act(block: NavHostController.() -> Unit) = compose.runOnIdle { navController.block() }

    @Test fun profileThenGameThenHeaderReturnsToTheSameProfile() {
        setContent()
        act { openPlayerProfile() }
        val profileEntry = compose.runOnIdle { navController.currentBackStackEntry!!.id }
        act { navigate("game_detail/7") }

        act { openPlayerProfile() }

        assertEquals(listOf("library", ROUTE_PLAYER_PROFILE), routes())
        assertEquals(profileEntry, compose.runOnIdle { navController.currentBackStackEntry!!.id })
    }

    @Test fun theHeaderOnAGameDetailOpensTheProfileAboveIt() {
        setContent()
        act { navigate("game_detail/7") }

        act { openPlayerProfile() }
        assertEquals(listOf("library", "game_detail/{appId}", ROUTE_PLAYER_PROFILE), routes())

        act { popBackStack() }
        assertEquals(listOf("library", "game_detail/{appId}"), routes())
    }

    @Test fun openingTwiceInARowKeepsOneProfile() {
        setContent()
        act { openPlayerProfile() }
        act { openPlayerProfile() }

        assertEquals(listOf("library", ROUTE_PLAYER_PROFILE), routes())
    }
}
