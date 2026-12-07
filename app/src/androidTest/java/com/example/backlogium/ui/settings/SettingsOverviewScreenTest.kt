package com.example.backlogium.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsOverviewScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun eligibleDeferredOfferUsesTheUpdateBannerUntilItClears() {
        val offer = AvailableUpdate("v1.8.0", "1.8.0", 1_008_000, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
        val updates = mutableStateOf(AppUpdateState(available = offer, declinedTag = offer.tag))
        val eligible = mutableStateOf(false)
        var reviewTag: String? = null
        composeRule.setContent {
            SettingsOverviewScreen(
                state = SettingsUiState(appUpdateState = updates.value),
                upgradeable = eligible.value,
                onOpenUpdate = { reviewTag = it },
                onOpenGroup = {},
            )
        }
        val banner = composeRule.onNodeWithTag("settings-update-banner")
        banner.assertDoesNotExist()
        composeRule.runOnIdle { eligible.value = true }
        banner.assertIsDisplayed().performClick()
        assertEquals(offer.tag, reviewTag)
        composeRule.runOnIdle { updates.value = updates.value.copy(available = null) }
        banner.assertDoesNotExist()
    }

    @Test
    fun loadingKeepsTaskRowsNavigableAndDoesNotExposeResolvedAction() {
        var openedGroup: SettingsGroup? = null
        composeRule.setContent {
            SettingsOverviewScreen(
                state = SettingsUiState(),
                onOpenGroup = { openedGroup = it },
            )
        }

        SettingsGroup.entries.filter { it == SettingsGroup.STEAM_ACCOUNT || it.category != null }.forEach { group ->
            composeRule.onNodeWithTag("settings-group-${group.route.substringAfterLast('/')}")
                .performScrollTo().assertIsDisplayed()
        }
        composeRule.onAllNodesWithText("Loading saved settings", substring = true)
            .assertCountEquals(0)
        composeRule.onNodeWithText("Connect account").assertDoesNotExist()

        SettingsGroup.entries.filter { it == SettingsGroup.STEAM_ACCOUNT || it.category != null }.forEach { group ->
            composeRule.onNodeWithTag("settings-group-${group.route.substringAfterLast('/')}")
                .performScrollTo().performClick()
            assertEquals(group, openedGroup)
        }
    }

    @Test
    fun rowsExposePlainLanguageStatusAndNextAction() {
        composeRule.setContent {
            SettingsOverviewScreen(
                state = SettingsUiState(
                    loading = false,
                    configured = true,
                    cloudHealthy = true,
                    savedConfig = RuleConfig(),
                    draft = RuleDraft.from(RuleConfig()),
                ),
                onOpenGroup = {},
            )
        }

        composeRule.onNodeWithText("Steam account").assertIsDisplayed()
        composeRule.onNodeWithText("Preferences").assertIsDisplayed()
        composeRule.onNodeWithText("Connectivity & data").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Application").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Status:", substring = true).assertCountEquals(0)

    }

    @Test
    fun openingGroupInvokesOnlyThatGroupDestination() {
        var opened: SettingsGroup? = null
        composeRule.setContent {
            SettingsOverviewScreen(
                state = SettingsUiState(loading = false),
                onOpenGroup = { opened = it },
            )
        }

        composeRule.onNodeWithTag("settings-group-privacy").performScrollTo().performClick()
        assertEquals(SettingsGroup.PRIVACY, opened)
    }
}
