package com.example.backlogium.ui.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import com.example.backlogium.gamification.RuleConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsOverviewScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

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
