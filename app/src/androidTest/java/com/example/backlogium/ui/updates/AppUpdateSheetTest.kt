package com.example.backlogium.ui.updates

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.backlogium.BuildConfig
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.data.updates.ReleaseHistoryEntry
import com.example.backlogium.data.updates.ReleaseNoteSection
import com.example.backlogium.data.updates.ReleaseNotesContract
import com.example.backlogium.data.updates.ReleaseNotesPresentation
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppUpdateSheetTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun oneReleaseShowsAReadableHeadingCapsuleAndValidatedLink() {
        var opened: String? = null
        val entry = ReleaseHistoryEntry("v1.8.0", "v1.7.0", structuredNotes = notes())
        setSheet(AppUpdateUiState(available = update().copy(history = listOf(entry))), onOpenUri = { opened = it })

        composeRule.onNode(hasText("v1.8.0") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("app-update-version-transition")
            .assertIsDisplayed().assertTextEquals("${BuildConfig.VERSION_NAME} → 1.8.0")
        composeRule.onNodeWithText("Minor").assertIsDisplayed()
        composeRule.onNodeWithText("Features").assertIsDisplayed()
        composeRule.onNodeWithText("A readable update.").assertIsDisplayed()
        composeRule.onNodeWithText("v1.7.0").assertDoesNotExist()
        scrollTo("View full changelog")
        composeRule.onNodeWithText("View full changelog").performClick()
        composeRule.runOnIdle { assertEquals(notes().fullChangelogUrl, opened) }
        composeRule.onNodeWithText("Update now").assertIsDisplayed()
    }

    @Test
    fun historyShowsDistinctClassificationsAndHonestMissingNotes() {
        val history = listOf(
            ReleaseHistoryEntry("v1.8.0", "v1.7.1"),
            ReleaseHistoryEntry("v1.7.1", "v1.7.0", legacyNotes = "## Changed\n* fix: Keep offline progress by @user"),
            ReleaseHistoryEntry("v1.7.0"),
        )
        setSheet(AppUpdateUiState(available = update().copy(history = history)))
        composeRule.onNodeWithText("Minor").assertExists()
        composeRule.onNodeWithText("Patch").assertExists()
        composeRule.onNodeWithText("Classification unavailable").assertExists()
        scrollTo("Keep offline progress")
        composeRule.onNodeWithText("Keep offline progress").assertIsDisplayed()
        composeRule.onAllNodesWithText("No release notes were provided.").assertCountEquals(2)
    }

    @Test
    fun explicitMaintenanceNotesAreReadable() {
        val maintenance = notes().copy(sections = listOf(
            ReleaseNoteSection("maintenance", "Maintenance", listOf("Maintenance update with no user-visible changes.")),
        ))
        setSheet(AppUpdateUiState(available = update(maintenance)))
        composeRule.onNodeWithText("Maintenance").assertIsDisplayed()
        composeRule.onNodeWithText("Maintenance update with no user-visible changes.").assertIsDisplayed()
    }

    @Test
    fun scrollingLongNotesAtLargeTextLeavesTheProgressAndCancelInPlace() {
        val long = notes().copy(sections = listOf(
            ReleaseNoteSection("features", "Features", (1..12).map { "Last item $it" }),
        ))
        setSheet(
            AppUpdateUiState(available = update(long), operation = UpdateOperation.Downloading(10L, 100L)),
            fontScale = 1.8f,
        )
        composeRule.onNodeWithText("Downloading update · 10%").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel download").assertIsDisplayed()
        val footer = composeRule.onNodeWithTag("app-update-footer")
        val footerBounds = footer.getBoundsInRoot()
        val notes = composeRule.onNodeWithTag("app-update-sheet-content")
        assertTrue(notes.getBoundsInRoot().bottom + 8.dp <= footerBounds.top)
        scrollTo("Last item 12")
        val lastItem = composeRule.onNodeWithText("Last item 12").assertIsDisplayed()
        assertTrue(lastItem.getBoundsInRoot().bottom <= footerBounds.top)
        assertEquals(footerBounds, footer.getBoundsInRoot())
        composeRule.onNodeWithText("Cancel download").assertIsDisplayed()
    }

    @Test
    fun unknownDownloadTotalShowsIndeterminateProgressAndCancel() {
        setSheet(AppUpdateUiState(available = update(), operation = UpdateOperation.Downloading(10L, null)))
        composeRule.onNodeWithText("Downloading update…").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel download").assertIsDisplayed()
    }

    @Test
    fun failureLeavesTheErrorAndRetryVisible() {
        setSheet(AppUpdateUiState(available = update(), operation = UpdateOperation.Failed("The update failed.")))
        composeRule.onNodeWithText("The update failed.").assertIsDisplayed()
        composeRule.onNodeWithText("Retry update").assertIsDisplayed()
    }

    @Test
    fun waitingForConfirmationOffersCancellationForThePendingSession() {
        var canceled: Pair<String, Int>? = null
        setSheet(
            AppUpdateUiState(
                available = update(),
                operation = UpdateOperation.AwaitingConfirmation("v1.7.1", sessionId = 42),
            ),
            onCancelInstall = { tag, sessionId -> canceled = tag to sessionId },
        )
        composeRule.onNodeWithText("Confirm the update to v1.7.1 in the Android installer.").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel installation").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals("v1.7.1" to 42, canceled) }
    }

    private fun setSheet(
        state: AppUpdateUiState,
        fontScale: Float = 1f,
        onOpenUri: (String) -> Unit = {},
        onCancelInstall: (String, Int) -> Unit = { _, _ -> },
    ) = composeRule.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) = onOpenUri(uri)
            },
        ) {
            BacklogiumTheme {
                AppUpdateSheet(
                    state, onUpdate = {}, onLater = {}, onCancel = {}, onCancelInstall = onCancelInstall, onDismiss = {},
                )
            }
        }
    }

    private fun scrollTo(text: String) =
        composeRule.onNodeWithTag("app-update-sheet-content").performScrollToNode(hasText(text))

    private fun update(structuredNotes: ReleaseNotesPresentation? = null) = AvailableUpdate(
        tag = "v1.8.0",
        versionName = "1.8.0",
        versionCode = 1_008_000L,
        releaseName = "Backlogium 1.8.0",
        releaseNotes = "",
        apkName = "Backlogium-1.8.0.apk",
        apkUrl = "https://example.test/app.apk",
        checksumUrl = "https://example.test/app.sha256",
        structuredNotes = structuredNotes,
        historyComplete = true,
    )

    private fun notes() = ReleaseNotesPresentation(
        schemaVersion = ReleaseNotesContract.SCHEMA_VERSION,
        tag = "v1.8.0",
        sections = listOf(ReleaseNoteSection("features", "Features", listOf("A readable update."))),
        fullChangelogUrl = "https://github.com/cnhy-nero-diskard/Backlogium/compare/v1.7.0...v1.8.0",
    )
}
