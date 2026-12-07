package com.example.backlogium.ui.components

import android.content.res.Configuration
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.analytics.AnalyticsDetailRow
import com.example.backlogium.ui.analytics.AnalyticsMetric
import com.example.backlogium.ui.theme.BacklogiumTheme
import compose.icons.TablerIcons
import compose.icons.tablericons.Target
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class ProvenanceDisclosureDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun readingServiceGetsFigureAmountPlacementAndNamedActionAtLargeType() {
        lateinit var host: View
        compose.setContent {
            val view = LocalView.current
            SideEffect { host = view }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BacklogiumTheme {
                    Box(Modifier.width(320.dp)) {
                        ProvenanceDisclosure(
                            ProvenanceFigure.PLAYTIME,
                            title = "Total playtime",
                            value = "2 hr",
                            evidence = PlaytimeProvenance(steamMinutes = 120, cloudAdjustedMinutes = 90, estimatedMinutes = 30),
                            modifier = Modifier.testTag("total-provenance"),
                        ) { Text("2 hr") }
                    }
                }
            }
        }
        val control = compose.onNodeWithTag("total-provenance")
        control.assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        val figure = control.fetchSemanticsNode()
        assertEquals(listOf("Total playtime. 2 hr"), figure.config[SemanticsProperties.ContentDescription])
        val node = compose.runOnIdle {
            requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(figure.id))
        }
        assertEquals("Tracked · 30 mins estimated", node.stateDescription?.toString())
        assertEquals(
            "Explain Total playtime",
            node.actionList.single { it.id == AccessibilityAction.ACTION_CLICK.id }.label.toString(),
        )
        control.performClick()
        compose.onNodeWithText("with an adjustment for polling cadence", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("with an adjustment for polling cadence", substring = true).assertDoesNotExist()
    }

    @Test
    fun analyticsFiguresExposeTheNumberAndExplanationOnOneTarget() {
        lateinit var host: View
        compose.setContent {
            val view = LocalView.current
            SideEffect { host = view }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BacklogiumTheme {
                    Column(Modifier.width(320.dp)) {
                        AnalyticsMetric(
                            label = "Current Focus",
                            value = "75%",
                            icon = TablerIcons.Target,
                            modifier = Modifier.fillMaxWidth(),
                            provenance = ProvenanceFigure.FOCUS_SHARE,
                        ) {
                            Text("60/80 min")
                            ProvenanceDisclosure(ProvenanceFigure.CURRENT_FOCUS, "Focus minutes", value = "60 min")
                        }
                        AnalyticsDetailRow(
                            label = "Recorded playtime",
                            value = "2 hrs",
                            caption = "Selected period",
                            provenance = ProvenanceFigure.PLAYTIME,
                            evidence = PlaytimeProvenance(steamMinutes = 120, estimatedMinutes = 30),
                        )
                    }
                }
            }
        }
        val figures = listOf(
            Triple("75%", "Current Focus", "Inferred"),
            Triple("2 hrs", "Recorded playtime", "Tracked · 30 mins estimated"),
        )
        for ((value, title, classification) in figures) {
            compose.onAllNodes(hasText(value) or hasContentDescription(value, substring = true))
                .assertCountEquals(1)
            val figure = compose.onNodeWithText(value)
                .assert(hasText(title) and hasStateDescription(classification) and hasClickAction())
                .assertHeightIsAtLeast(48.dp)
            val id = figure.fetchSemanticsNode().id
            val accessibilityNode = compose.runOnIdle {
                requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
            }
            assertEquals(classification, accessibilityNode.stateDescription?.toString())
            assertEquals(
                "Explain $title",
                accessibilityNode.actionList.single { it.id == AccessibilityAction.ACTION_CLICK.id }.label.toString(),
            )
            figure.performSemanticsAction(SemanticsActions.OnClick)
            compose.onNode(isDialog() and hasAnyDescendant(hasText(title))).assertIsDisplayed()
            compose.onNodeWithText("Close").performClick()
        }
        val focusMinutes = compose.onNode(hasContentDescription("Focus minutes. 60 min"))
            .assert(hasStateDescription("Tracked") and hasClickAction())
        focusMinutes.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(isDialog() and hasAnyDescendant(hasText("Focus minutes"))).assertIsDisplayed()
    }

    @Test
    fun fallbackLabelsUseTheDeviceLocaleForEstimatedMinutes() {
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag("ar-EG"))
            }
            val context = LocalContext.current.createConfigurationContext(configuration)
            CompositionLocalProvider(LocalConfiguration provides configuration, LocalContext provides context) {
                BacklogiumTheme {
                    ProvenanceDisclosure(
                        ProvenanceFigure.PLAYTIME,
                        title = "Total playtime",
                        modifier = Modifier.testTag("localized-provenance"),
                        evidence = PlaytimeProvenance(steamMinutes = 30, estimatedMinutes = 30),
                    )
                }
            }
        }
        compose.onNodeWithTag("localized-provenance")
            .assert(hasStateDescription("Tracked · ٣٠ mins estimated"))
    }
}
