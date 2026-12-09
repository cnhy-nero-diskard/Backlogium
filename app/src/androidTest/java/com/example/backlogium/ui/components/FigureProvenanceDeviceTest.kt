package com.example.backlogium.ui.components

import android.content.res.Configuration
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.analytics.AnalyticsDetailRow
import com.example.backlogium.ui.analytics.AnalyticsMetric
import com.example.backlogium.ui.theme.BacklogiumTheme
import compose.icons.TablerIcons
import compose.icons.tablericons.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * On a real accessibility stack: a figure is read with its meaning-changing qualifier and offers no
 * per-figure explanation action; the screen's one panel action is a named, full-size target.
 */
@RunWith(AndroidJUnit4::class)
class FigureProvenanceDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun aFigureIsReadWithItsQualifierAndOffersNoExplanationAction() {
        lateinit var host: View
        compose.setContent {
            val view = LocalView.current
            SideEffect { host = view }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BacklogiumTheme {
                    Box(Modifier.width(320.dp)) {
                        QualifiedFigure(
                            ProvenanceFigure.PLAYTIME,
                            title = "Total playtime",
                            value = "2 hr",
                            evidence = PlaytimeProvenance(steamMinutes = 120, cloudAdjustedMinutes = 90, estimatedMinutes = 30),
                            modifier = Modifier.testTag("total"),
                        ) { Text("2 hr") }
                    }
                }
            }
        }
        val figure = compose.onNodeWithTag("total").assertIsDisplayed().assertHasNoClickAction()
        val node = figure.fetchSemanticsNode()
        assertEquals(listOf("Total playtime. 2 hr"), node.config[SemanticsProperties.ContentDescription])
        val info = compose.runOnIdle { requireNotNull(host.accessibilityNodeProvider?.createAccessibilityNodeInfo(node.id)) }
        assertEquals("30 mins estimated", info.stateDescription?.toString())
        assertTrue(info.actionList.none { it.id == AccessibilityAction.ACTION_CLICK.id })
        compose.onAllNodesWithText("Tracked", substring = true).assertCountEquals(0)
    }

    @Test
    fun analyticsFiguresCarryOnlyTheirQualifier() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BacklogiumTheme {
                    Column(Modifier.width(320.dp)) {
                        AnalyticsMetric(
                            label = "Current Focus", value = "75%", icon = TablerIcons.Target,
                            modifier = Modifier.fillMaxWidth().testTag("focus"),
                            provenance = ProvenanceFigure.FOCUS_SHARE,
                        ) { Text("60/80 min") }
                        AnalyticsDetailRow(
                            label = "Recorded playtime", value = "2 hrs", caption = "Selected period",
                            modifier = Modifier.testTag("recorded"),
                            provenance = ProvenanceFigure.PLAYTIME,
                            evidence = PlaytimeProvenance(steamMinutes = 120, estimatedMinutes = 30),
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("focus").assertTextContains("75%").assertTextContains("Current Focus").assertHasNoClickAction()
        compose.onNodeWithTag("recorded").assertTextContains("2 hrs").assertTextContains("30 mins estimated")
            .assertHasNoClickAction()
        compose.onAllNodesWithText("Inferred", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Tracked", substring = true).assertCountEquals(0)
    }

    @Test
    fun theScreenPanelIsOneNamedFullSizeActionWithTheEvidence() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BacklogiumTheme {
                    AboutTheseNumbers(
                        listOf(
                            ProvenanceSection(
                                R.string.provenance_section_playtime,
                                listOf(ProvenanceEntry(
                                    ProvenanceFigure.PLAYTIME,
                                    PlaytimeProvenance(steamMinutes = 120, cloudAdjustedMinutes = 90),
                                )),
                            ),
                        ),
                    )
                }
            }
        }
        compose.onNodeWithTag("about-these-numbers").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("with an adjustment for polling cadence", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("with an adjustment for polling cadence", substring = true).assertDoesNotExist()
    }

    @Test
    fun qualifiersUseTheDeviceLocaleForEstimatedMinutes() {
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                setLocale(Locale.forLanguageTag("ar-EG"))
            }
            val context = LocalContext.current.createConfigurationContext(configuration)
            CompositionLocalProvider(LocalConfiguration provides configuration, LocalContext provides context) {
                BacklogiumTheme {
                    QualifiedFigure(
                        ProvenanceFigure.PLAYTIME, title = "Total playtime", value = "30",
                        modifier = Modifier.testTag("localized"),
                        evidence = PlaytimeProvenance(steamMinutes = 30, estimatedMinutes = 30),
                    ) { Text("30") }
                }
            }
        }
        compose.onNodeWithTag("localized").assert(hasStateDescription("٣٠ mins estimated"))
    }
}
