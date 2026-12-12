package com.example.backlogium.ui.gamedetail

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.SuccessResult
import com.example.backlogium.domain.SetSharedGamePlaytimeUseCase
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameDetailCompletionProgressTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    @Suppress("DEPRECATION")
    @Test fun completionCaptionIsAccurateAndSegmentedBarIsDecorative() {
        val summary = mutableStateOf(GameSummaryUi(playtimeMinutes = 1, completionistMinutes = 2))
        val loader = imageLoader()
        try {
            compose.setContent {
                BacklogiumTheme {
                    CompositionLocalProvider(LocalImageLoader provides loader) {
                        GameDetailContent(
                            state = GameDetailUiState(
                                loading = false,
                                gameName = "Portal",
                                summary = summary.value,
                            ),
                            appId = 10,
                            presentation = GameDetailPresentation.COLLECTION_OVERLAY,
                        )
                    }
                }
            }

            assertProgressCaption("50% of an estimated 2 mins to do it all")
            compose.runOnIdle { summary.value = summary.value.copy(playtimeMinutes = 2) }
            assertProgressCaption("100% of an estimated 2 mins to do it all")
            compose.runOnIdle { summary.value = summary.value.copy(playtimeMinutes = 4) }
            assertProgressCaption("200% of an estimated 2 mins to do it all")

            // The maximum accepted manual estimate remains valid even when tracked time brings the
            // family-sharing headline to Int.MAX_VALUE; the spoken percentage must not wrap.
            compose.runOnIdle {
                summary.value = GameSummaryUi(
                    isFamilyShared = true,
                    trackedMinutes = Int.MAX_VALUE,
                    manualMinutes = SetSharedGamePlaytimeUseCase.MAX_MANUAL_SHARED_MINUTES,
                    completionistMinutes = 1,
                )
            }
            assertProgressCaption("214748364700% of an estimated 1 min to do it all")
        } finally {
            loader.shutdown()
        }
    }

    @Suppress("DEPRECATION")
    @Test fun matchCenterNavigationIsBoundToTheDetailVisit() {
        val state = mutableStateOf(
            GameDetailUiState(
                loading = false,
                gameName = "Portal",
                completionTime = CompletionTimeActionState(openMatchCenter = 10, visitToken = "old-visit"),
            ),
        )
        val opened = mutableStateOf<Long?>(null)
        val loader = imageLoader()
        try {
            compose.setContent {
                BacklogiumTheme {
                    CompositionLocalProvider(LocalImageLoader provides loader) {
                        GameDetailContent(
                            state = state.value,
                            appId = 10,
                            actions = GameDetailActions(onOpenMatchCenter = { opened.value = it }),
                            visitToken = "new-visit",
                        )
                    }
                }
            }
            compose.runOnIdle { assertNull(opened.value) }

            compose.runOnIdle {
                state.value = state.value.copy(
                    completionTime = CompletionTimeActionState(openMatchCenter = 10, visitToken = "new-visit"),
                )
            }
            compose.waitUntil { opened.value == 10L }
            compose.runOnIdle { assertEquals(10L, opened.value) }
        } finally {
            loader.shutdown()
        }
    }

    private fun assertProgressCaption(description: String) {
        compose.onNodeWithContentDescription(description).assertIsDisplayed()
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        ).assertCountEquals(0)
    }

    private fun imageLoader(): ImageLoader = ImageLoader.Builder(compose.activity).components {
        val banner = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)
        add(Interceptor { chain ->
            SuccessResult(BitmapDrawable(compose.activity.resources, banner), chain.request, DataSource.MEMORY_CACHE)
        })
    }.build()
}
