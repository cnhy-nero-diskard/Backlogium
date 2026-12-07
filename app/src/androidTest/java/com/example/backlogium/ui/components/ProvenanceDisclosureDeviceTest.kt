package com.example.backlogium.ui.components

import android.content.res.Configuration
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.View
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.theme.BacklogiumTheme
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
