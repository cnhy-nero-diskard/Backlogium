package com.example.backlogium.ui.settings

import android.content.res.Configuration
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
