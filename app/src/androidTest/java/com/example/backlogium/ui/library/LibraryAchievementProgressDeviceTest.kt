package com.example.backlogium.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.request.CachePolicy
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.ui.collections.CollectionMemberUi
import com.example.backlogium.ui.collections.collectionMemberItems
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.theme.collectionAccentColor
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryAchievementProgressDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val offlineArt = ImageLoader.Builder(context).networkCachePolicy(CachePolicy.DISABLED).build()

    @After fun closeLoader() = offlineArt.shutdown()

    @Test fun libraryDensitiesKeepTrophiesSeparateFromPlaytimeAtLargeFont() {
        val mode = mutableStateOf(GameListDensity.LIST)
        val dark = mutableStateOf(true)
        val game = mutableStateOf(
            LibraryDisplayGame(
                appId = 440L,
                name = "An unusually long Steam library title",
                iconUrl = "",
                headerUrl = "",
                heroCapsuleUrl = "",
                playtimeForever = 360,
                completionistMinutes = 600,
                hltbStatus = HltbMatchState.RESOLVED,
                fetchOp = null,
                achievementUnlocked = 0,
                achievementTotal = 24,
                xpContributed = 1_160,
                isCurrentlyPlaying = false,
                recencyState = GameRecencyState.NEWLY_PLAYED,
            ),
        )
        compose.setContent {
            NarrowScreen(dark.value) {
                when (mode.value) {
                    GameListDensity.LIST -> LibraryGameRow(game.value, mode.value, false, false, {}, {}, {})
                    GameListDensity.GRID, GameListDensity.COMPACT_GRID -> LibraryGameCell(
                        game.value, mode.value, false, false, {}, {},
                        modifier = Modifier.width(if (mode.value == GameListDensity.GRID) 140.dp else 90.dp),
                    )
                }
            }
        }

        assertProgress(0, 24)
        capture("library-list-zero-dark")
        assertReadableFraction("0/24")
        compose.onNodeWithText("60%").assertIsDisplayed()
        compose.onNodeWithContentDescription("1160 XP contributed").assertIsDisplayed()

        compose.runOnUiThread {
            game.value = game.value.copy(achievementUnlocked = 12, playtimeForever = 900)
        }
        assertProgress(12, 24)
        capture("library-list-dark")
        assertReadableFraction("12/24")
        compose.onNodeWithContentDescription("Played 150%", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Newly played", useUnmergedTree = true).assertIsDisplayed()

        compose.runOnUiThread {
            mode.value = GameListDensity.GRID
            dark.value = false
        }
        assertProgress(12, 24)
        capture("library-grid-light")
        assertReadableFraction("12/24")
        compose.onNodeWithText("150%").assertIsDisplayed()
        compose.onNodeWithContentDescription("1160 XP contributed").assertDoesNotExist()

        compose.runOnUiThread { mode.value = GameListDensity.COMPACT_GRID }
        compose.onAllNodes(hasContentDescription("achievements unlocked", substring = true)).assertCountEquals(0)
        compose.onNodeWithText("150%").assertDoesNotExist()
        // The tile announces recency after the metrics and clears the artwork badge's semantics.
        compose.onNodeWithContentDescription("Newly played").assertIsDisplayed()

        compose.runOnUiThread {
            mode.value = GameListDensity.LIST
            game.value = game.value.copy(achievementUnlocked = 24)
        }
        val completed = compose.onNodeWithContentDescription("100% completed").assertIsDisplayed()
        assertFalse(completed.fetchSemanticsNode().config.contains(SemanticsProperties.ProgressBarRangeInfo))
        for (total in listOf(0, null)) {
            compose.runOnUiThread {
                game.value = game.value.copy(achievementUnlocked = total, achievementTotal = total)
            }
            compose.onNodeWithText("0/0", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithContentDescription("100% completed").assertDoesNotExist()
            compose.onAllNodes(hasContentDescription("achievements unlocked", substring = true)).assertCountEquals(0)
        }
    }

    @Test fun collectionMembersUseTheSameProgressField() {
        val density = mutableStateOf(GameListDensity.LIST)
        val member = CollectionMemberUi(
            appId = 440L, name = "Collection fixture", iconUrl = "",
            playtimeMinutes = 360, completionistMinutes = 600,
            achievementsUnlocked = 12, achievementsTotal = 24,
        )
        compose.setContent {
            NarrowScreen(dark = true) {
                val accent = MaterialTheme.colorScheme.collectionAccentColor(null)
                LazyColumn {
                    collectionMemberItems(listOf(member), density.value, accent, false, {})
                }
            }
        }
        assertProgress(12, 24)
        compose.runOnUiThread { density.value = GameListDensity.GRID }
        assertProgress(12, 24)
        capture("collection-grid-dark")
        assertReadableFraction("12/24")
        compose.runOnUiThread { density.value = GameListDensity.COMPACT_GRID }
        compose.onAllNodes(hasContentDescription("achievements unlocked", substring = true)).assertCountEquals(0)
    }

    @Composable
    private fun NarrowScreen(dark: Boolean, content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f),
            LocalImageLoader provides offlineArt,
        ) {
            BacklogiumTheme(darkTheme = dark) {
                Surface {
                    Box(Modifier.width(320.dp).padding(horizontal = 16.dp), content = { content() })
                }
            }
        }
    }

    private fun assertProgress(unlocked: Int, total: Int) {
        compose.onNode(
            hasContentDescription("$unlocked of $total achievements unlocked") and
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(unlocked.toFloat() / total, 0f..1f),
                ),
        ).assertIsDisplayed()
    }

    private fun assertReadableFraction(text: String) {
        compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayouts ->
                val layouts = mutableListOf<TextLayoutResult>()
                getLayouts(layouts)
                val layout = layouts.single()
                assertFalse("Ellipsized $text in ${layout.size}", layout.isLineEllipsized(0))
                assertEquals("Truncated $text in ${layout.size}", text.length, layout.getLineEnd(0, visibleEnd = true))
            }
    }

    private fun capture(name: String) {
        val directory = File(context.getExternalFilesDir(null), "library-legibility").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
