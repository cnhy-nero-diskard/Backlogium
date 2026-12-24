package com.example.backlogium.ui.screenshot

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.example.backlogium.domain.CollectionMemberSignals
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionRouletteGame
import com.example.backlogium.domain.CollectionRoulettePick
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionSummary
import com.example.backlogium.ui.collections.CollectionMemberUi
import com.example.backlogium.ui.collections.CollectionOverview
import com.example.backlogium.ui.collections.CollectionRouletteDialog
import com.example.backlogium.ui.collections.CollectionUiState
import com.example.backlogium.ui.collections.MemberRemovalState
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = NARROW_SCREEN_QUALIFIERS)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Category(ScreenshotTest::class)
class CollectionRouletteScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    @Test fun overviewOffersRandomChoiceNearTheGames() {
        val members = listOf(
            CollectionMemberUi(1, "A Short Hike", null, playtimeMinutes = 20),
            CollectionMemberUi(2, "Tunic", null),
        )
        val signals = members.map {
            CollectionMemberSignals(it.appId, it.name, it.playtimeMinutes, null,
                achievementsUnlocked = null, achievementsTotal = null)
        }
        val banner = CollectionSummary.derive(CollectionMode.BASIC, CollectionSort.NAME, null,
            signals, LocalDate.of(2026, 12, 7))
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                WithFixtureArtwork(unavailable = true) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        CollectionOverview(
                            state = CollectionUiState(loading = false, isNew = false, collectionId = 1,
                                name = "Weekend", members = members, banner = banner),
                            removal = MemberRemovalState(ready = true),
                            onCustomize = {}, onDeadlineChanged = {}, onDensityChanged = {},
                            onOpenGameDetail = {}, onRemoveMember = {}, onPickGame = {},
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Pick a random game").assertIsDisplayed()
        compose.onRoot().captureRoboImage("collections/roulette-overview/dark/narrow.png")
    }

    @Test fun queueResultExplainsTheSampleAndOffersExplicitActions() {
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                CollectionRouletteDialog(
                    pick = CollectionRoulettePick(CollectionRouletteGame(1, "A Short Hike"),
                        sampledCount = 2, unavailableCount = 1, doneCount = 1, previousExcluded = true),
                    canSpin = true, canMoveNext = true, busy = false, feedback = null,
                    onSpin = {}, onOpenGame = {}, onMoveNext = {}, onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Chosen from 2 games").assertIsDisplayed()
        compose.onNodeWithText("The previous pick was excluded for this spin.").assertIsDisplayed()
        compose.onNodeWithText("Move next").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("collections/roulette-result/dark/narrow.png")
    }
}
