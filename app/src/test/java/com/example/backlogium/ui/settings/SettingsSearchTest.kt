package com.example.backlogium.ui.settings

import android.content.res.Configuration
import com.example.backlogium.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class SettingsSearchTest {
    private val resources = RuntimeEnvironment.getApplication().resources
    private val configured = SettingsUiState(loading = false, configured = true, wishlistStoreCountry = "DE",
        steamId = "private-account", apiKeyMasked = "private-key", cloudEndpoint = "private-reader",
        cloudTokenMasked = "private-token")

    @Test fun storefrontAndBuildGatedResultsUseOnlyAvailableRoutes() {
        val result = searchSettings(resources, "country", configured, false).single()
        assertEquals(SettingsSection.STOREFRONT, result.section)
        assertEquals("settings/library?setting=STOREFRONT", result.group.target(result.section))
        assertTrue(searchSettings(resources, "country", configured.copy(configured = false), false).isEmpty())
        assertTrue(searchSettings(resources, "release notes", configured, false).isEmpty())
        assertTrue(searchSettings(resources, "release notes", configured, true).isEmpty())
        assertEquals(SettingsSection.PROJECT, searchSettings(resources, "github repository", configured, false).single().section)
        assertEquals(SettingsControl.CHECK_UPDATE, searchSettings(resources, "check for updates", configured, true).single().control)
        assertEquals(SettingsControl.RETENTION, searchSettings(resources, "retention", configured, false).single().control)
        assertTrue(searchSettings(resources, "delete saved snapshots", configured, true).isEmpty())
        assertTrue(searchSettings(resources, "cutoff", configured.copy(cloudEndpoint = ""), true).isEmpty())
        assertTrue(searchSettings(resources, "xyznotasetting", configured, true).isEmpty())
    }

    @Test fun manualAdditionKeepsTheFamilySharingSearchEntry() {
        val result = searchSettings(resources, "manual addition", configured, false).single()
        assertEquals(SettingsSection.FAMILY_SHARING, result.section)
        assertEquals(result, searchSettings(resources, "family sharing", configured, false).single())
    }

    @Test fun exactVisibleControlLabelsResolveToTheirCanonicalControls() {
        val labels = listOf(
            R.string.progress_alerts_owned to SettingsControl.ALERT_NEW_GAMES,
            R.string.progress_alerts_shared to SettingsControl.ALERT_SHARED_GAMES,
            R.string.progress_alerts_streak to SettingsControl.ALERT_BROKEN_STREAKS,
            R.string.progress_alerts_quota to SettingsControl.ALERT_DAILY_QUOTA,
            R.string.progress_alerts_completion to SettingsControl.ALERT_COMPLETED_GAMES,
            R.string.progress_alerts_recap to SettingsControl.ALERT_YESTERDAY_RECAP,
            R.string.desktop_sort_installations to SettingsControl.DESKTOP_SORT,
            R.string.desktop_sort_name_ascending to SettingsControl.DESKTOP_SORT,
            R.string.desktop_sort_size_descending to SettingsControl.DESKTOP_SORT,
        )
        for ((labelRes, control) in labels) {
            val label = resources.getString(labelRes)
            val result = searchSettings(resources, label, configured, false).single()
            assertEquals(label, control, result.control)
            assertEquals(label, "${control.section.group.route}?setting=${control.name}", result.route)
        }
        assertEquals(
            SettingsControl.DESKTOP_SORT,
            searchSettings(resources, "sort by size", configured, false).single().control,
        )
        assertEquals(
            SettingsControl.ALERT_YESTERDAY_RECAP,
            searchSettings(resources, "Yesterday's recap", configured, false).single().control,
        )
    }

    @Test fun steamProfileSearchOpensLibrarySettingsForAConnectedAccount() {
        val state = configured.copy(steamId = "76561198000000000")
        val result = searchSettings(resources, "steam profile", state, false).single()
        assertEquals("settings/library?setting=STEAM_PROFILE", result.route)
        assertTrue(searchSettings(resources, "steam profile", state.copy(configured = false), false).isEmpty())
        assertTrue(searchSettings(resources, "steam profile", configured, false).isEmpty())
    }

    @Test fun fallbackLocaleUsesPublicLabelsAndSynonyms() {
        val context = RuntimeEnvironment.getApplication()
        val config = Configuration(resources.configuration).apply { setLocale(Locale.GERMANY) }
        val localized = context.createConfigurationContext(config).resources
        assertEquals(searchSettings(resources, "REGION", configured, false),
            searchSettings(localized, "region", configured, false))
        for (value in listOf(configured.steamId, configured.apiKeyMasked, configured.cloudEndpoint, configured.cloudTokenMasked)) {
            assertTrue(searchSettings(localized, value, configured, false).isEmpty())
        }
    }
}
