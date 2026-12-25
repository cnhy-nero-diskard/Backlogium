package com.example.backlogium.ui.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.backlogium.R
import com.example.backlogium.data.agent.AgentAddress
import com.example.backlogium.data.agent.AgentConnection
import com.example.backlogium.data.agent.DesktopAgentState
import com.example.backlogium.data.agent.DesktopInstallation
import com.example.backlogium.data.agent.DesktopInstallationList
import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.agent.PairedDesktop
import com.example.backlogium.data.repo.CloudPresenceRangeMetadata
import com.example.backlogium.data.repo.SteamLibraryStats
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.AvailableUpdate
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.domain.BackupStatus
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.settings.*
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = NARROW_SCREEN_QUALIFIERS)
internal class SettingsPagesNarrowTest : SettingsPagesScreenshots("narrow")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class SettingsPagesStandardTest : SettingsPagesScreenshots("standard")

internal abstract class SettingsPagesScreenshots(private val viewport: String) : MainScreenshotTestBase() {
    private val steamLibraryStats = SteamLibraryStats(
        steamId = "76561198000000000",
        personaName = "Sample Player",
        steamLevel = 24,
        ownedGameCount = 342,
        playtimeMinutes = 52_320,
    )

    @Test
    fun lightPages() = capturePages(false)

    @Test
    fun darkPages() = capturePages(true)

    @Test
    fun datasetOfferShowsSeparateCheckApplyAndDailyControls() {
        var checks = 0
        var applied: Long? = null
        var daily by mutableStateOf(false)
        var state by mutableStateOf(SettingsUiState(
            loading = false,
            hltbDatasetAppliedVersion = 11L,
            hltbDatasetGatheredAt = 1_795_953_600_000L,
            hltbDatasetCoveredGameCount = 83,
        ))
        val actions = noopActions().copy(
            onCheckHltbDataset = {
                checks++
                state = state.copy(hltbDatasetAvailableVersion = 12L)
            },
            onApplyHltbDataset = { version ->
                applied = version
                state = state.copy(hltbDatasetAppliedVersion = version)
            },
            onDailyHltbDatasetChecksChanged = { daily = it },
        )
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(SettingsGroup.COMPLETION_TIMES, state.copy(hltbDatasetDailyEnabled = daily), actions)
                }
            }
        }
        val installedVersion = composeRule.onNodeWithText("Installed dataset v11")
        val offer = composeRule.onNodeWithText("Dataset v12 is available")
        val apply = composeRule.onNodeWithText("Download and apply v12")
        installedVersion.assertIsDisplayed()
        offer.assertDoesNotExist()
        composeRule.onNodeWithText("Check for a newer dataset").performScrollTo().performClick()
        offer.assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(6_000L)
        offer.assertDoesNotExist()
        installedVersion.assertIsDisplayed()
        apply.assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("settings-pages/completion-times-offer/dark/$viewport.png")
        val dailySwitch = composeRule.onNode(hasText("Daily dataset checks") and isToggleable())
        dailySwitch.performScrollTo().assertIsOff()
        dailySwitch.performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(1, checks)
            assertTrue(daily)
            assertEquals(null, applied)
        }
        apply.performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(12L, applied) }
        composeRule.onNodeWithText("Installed dataset v12").performScrollTo().assertIsDisplayed()
        // The installed version can refresh before the availability flow clears the old offer.
        apply.assertDoesNotExist()
    }

    @Test
    fun authorizedBackupsShowTheVerifiedDateAndSavedFile() {
        val latest = BackupEntry("sample", "Backlogium-backup-20261206T120000.000Z-sample.json", 1_796_558_400_000L)
        val older = BackupEntry("legacy", "1796472000000.json", 1_796_472_000_000L, isPrivate = true)
        val state = SettingsUiState(
            loading = false,
            backups = BackupStatus(
                folder = BackupFolder(BackupFolderAccess.Ready, "Backlogium backups"),
                entries = listOf(latest, older),
                lastVerifiedAt = latest.writtenAtMillis,
                attempt = BackupAttempt.Saved,
            ),
        )
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(SettingsGroup.BACKUPS, state, noopActions())
                }
            }
        }
        composeRule.onNodeWithText("Backlogium backups").assertIsDisplayed()
        composeRule.onNodeWithText("Share latest").assertIsDisplayed()
        composeRule.onNodeWithText("Shared backup", substring = true).assertExists()
        // JDKs newer than CI's put a narrower space before "PM" in this localized timestamp.
        composeRule.onRoot().captureWithPixelDiffThreshold(
            "settings-pages/backups-authorized/dark/$viewport.png",
            BACKUP_TIMESTAMP_DIFF_THRESHOLD,
        )
    }

    @Test
    fun backupActionsFollowTheSelectedRowAndStayAvailableWhenAutomationIsPausedOrOff() {
        val older = BackupEntry("legacy", "1796472000000.json", 1_796_472_000_000L, isPrivate = true)
        val latest = BackupEntry("latest", "latest-backup.json", 1_796_558_400_000L)
        var state by mutableStateOf(SettingsUiState(loading = false))
        val shared = mutableListOf<BackupEntry>()
        val restored = mutableListOf<BackupEntry>()
        val deleted = mutableListOf<BackupEntry>()
        var chooseCalls = 0
        val actions = noopActions().copy(
            onChooseBackupFolder = { chooseCalls++ },
            onShareBackup = { shared += it },
            onRestoreSnapshot = { restored += it },
            onDeleteSnapshot = { deleted += it },
        )
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(SettingsGroup.BACKUPS, state, actions)
                }
            }
        }
        composeRule.onNodeWithText("Automatic backups are paused until you choose a folder.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share latest backup").assertDoesNotExist()
        composeRule.onNodeWithText("Choose backup folder").performClick()
        assertEquals(1, chooseCalls)

        composeRule.runOnIdle {
            state = state.copy(backups = BackupStatus(
                BackupFolder(BackupFolderAccess.PermissionLost, "Backlogium backups"),
                entries = listOf(older), migration = BackupMigration.NeedsAttention,
            ))
        }
        composeRule.onNodeWithText("Reconnect backup folder").performScrollTo().performClick()
        assertEquals(2, chooseCalls)
        composeRule.onNodeWithText("Private snapshot", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share latest backup").assertIsEnabled()

        composeRule.runOnIdle {
            state = state.copy(autoSnapshotEnabled = false, backups = BackupStatus(
                BackupFolder(BackupFolderAccess.Ready, "Backlogium backups"),
                entries = listOf(latest, older), lastVerifiedAt = latest.writtenAtMillis,
                attempt = BackupAttempt.RetentionIncomplete, migration = BackupMigration.NeedsAttention,
            ))
        }
        composeRule.onNodeWithText("Backup saved. Some older backups couldn’t be removed. Check folder access.")
            .performScrollTo().assertIsDisplayed()
        val date = UiFormat.dateTime(older.writtenAtMillis)
        val share = composeRule.onNodeWithContentDescription("Share backup from $date")
        share.performScrollTo().performClick()
        composeRule.onNodeWithText("Backlogium-backup-2026-12-05_12-00-00_UTC.json").assertIsDisplayed()
        composeRule.onNodeWithText("This file contains personal data from your Steam library and play history.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertTrue(shared.isEmpty())
        share.performScrollTo().performClick()
        val confirmShare = composeRule.onNode(hasText("Share backup") and hasClickAction() and hasAnyAncestor(isDialog()))
        confirmShare.performClick()
        composeRule.onNodeWithContentDescription("Share latest backup").performScrollTo().performClick()
        composeRule.onNodeWithText("Backlogium-backup-2026-12-06_12-00-00_UTC.json").assertIsDisplayed()
        confirmShare.performClick()
        assertEquals(listOf(older, latest), shared)

        val menu = composeRule.onNodeWithContentDescription("More actions for backup from $date")
        menu.performScrollTo().performClick()
        composeRule.onNodeWithText("Restore").performClick()
        assertEquals(listOf(older), restored)
        menu.performScrollTo().performClick()
        composeRule.onNodeWithText("Delete").performClick()
        assertTrue(deleted.isEmpty())
        composeRule.onNode(hasText("Delete") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf(older), deleted)
        composeRule.onNodeWithText("Export backup").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("Import backup").performScrollTo().assertIsEnabled()
    }

    @Test
    fun libraryShowsTheConnectedSteamProfileBeforeAndAfterSync() {
        val openedLinks = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedLinks += uri
            }
        }
        var state by mutableStateOf(SettingsUiState(loading = false))
        val actions = noopActions()
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                BacklogiumTheme(darkTheme = true) {
                    Surface(Modifier.fillMaxSize()) {
                        SettingsDetailScreen(SettingsGroup.LIBRARY, state, actions)
                    }
                }
            }
        }
        val openProfile = composeRule.onNodeWithText("Steam profile")
        openProfile.assertDoesNotExist()
        composeRule.runOnIdle {
            state = state.copy(configured = true, steamId = steamLibraryStats.steamId)
        }
        composeRule.onNodeWithText("Stats after first sync").assertIsDisplayed()
        openProfile.performClick()

        composeRule.runOnIdle { state = state.copy(steamLibraryStats = steamLibraryStats) }
        composeRule.onNodeWithText("Sample Player").assertIsDisplayed().performClick()
        for (text in listOf("24", "Level", "342", "Owned games", "872 hrs", "Playtime")) {
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        val expected = "https://steamcommunity.com/profiles/${steamLibraryStats.steamId}"
        assertEquals(listOf(expected, expected), openedLinks)
    }

    @Test
    fun cloudConnectionKeepsTheFormAndShowsVerificationOutcomes() {
        val endpoint = "https://reader.example"
        val credential = "sample-token"
        val requests = mutableListOf<Pair<String, String>>()
        var state by mutableStateOf(SettingsUiState(loading = false, configured = true))
        val actions = noopActions().copy(onVerifyCloudPresence = { url, token ->
            requests += url to token
            state = state.copy(cloudBusy = true, cloudReaderStatus = CloudReaderStatus(CloudReaderAction.VERIFY))
        })
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(SettingsGroup.CLOUD_CONNECTION, state, actions)
                }
            }
        }
        composeRule.onNodeWithText("HTTPS reader URL").performTextInput(endpoint)
        composeRule.onNodeWithText("Reader credential").performTextInput(credential)
        val verify = composeRule.onNodeWithText("Verify and save")
        verify.performScrollTo().performClick()
        verify.assertIsNotEnabled()
        composeRule.onNodeWithText(endpoint).assertIsDisplayed()
        captureCloudFeedback("verifying", "Verifying cloud reader…")

        composeRule.runOnIdle {
            state = state.copy(cloudBusy = false, cloudReaderStatus = CloudReaderStatus(
                CloudReaderAction.VERIFY,
                SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_credential_rejected)),
            ))
        }
        composeRule.onNodeWithText("Connection failed").performScrollTo().assertIsDisplayed()
        captureCloudFeedback("failed", "The reader credential was rejected.")
        verify.assertIsEnabled().performClick()
        assertEquals(listOf(endpoint to credential, endpoint to credential), requests)

        composeRule.runOnIdle {
            state = state.copy(
                cloudBusy = false,
                cloudEndpoint = endpoint,
                cloudTokenMasked = "••••oken",
                cloudHealthy = true,
                cloudReaderStatus = CloudReaderStatus(
                    CloudReaderAction.VERIFY,
                    SettingsActionFeedback.success(SettingsText(R.string.settings_cloud_feedback_connected)),
                ),
            )
        }
        composeRule.onNodeWithText("Verify replacement").performScrollTo().assertIsNotEnabled()
        captureCloudFeedback("connected", "Cloud presence connected.")
    }

    private fun captureCloudFeedback(status: String, message: String) {
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("settings-pages/cloud-connection-$status/dark/$viewport.png")
        composeRule.mainClock.autoAdvance = true
    }

    @Test
    fun cloudHistoryExplainsTheOptionalImportedPlaytimeCutoff() {
        var state by mutableStateOf(SettingsUiState(
            loading = false,
            cloudEndpoint = "https://reader.example",
            historyImported = true,
            cloudHistoricalRangeControls = resolveCloudHistoricalRangeControls(
                controls = CloudHistoricalRangeControls(
                    lookupStatus = CloudHistoricalRangeLookupStatus.AVAILABLE,
                    metadata = CloudPresenceRangeMetadata(
                        account = "76561198000000000",
                        earliestObservedAt = FIXED_SCREEN_TIME_MILLIS - 2_678_400_000L,
                        current = null,
                        readAt = FIXED_SCREEN_TIME_MILLIS,
                    ),
                ),
                historyImported = true,
                nowAt = FIXED_SCREEN_TIME_MILLIS,
                zone = java.time.ZoneOffset.UTC,
            ),
        ))
        val actions = noopActions().copy(onCloudHistoricalTransferChanged = { enabled ->
            state = state.copy(cloudHistoricalRangeControls = state.cloudHistoricalRangeControls.copy(transferPreDataPlay = enabled))
        })
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(SettingsGroup.CLOUD_HISTORY, state, actions)
                }
            }
        }
        composeRule.onNodeWithText("Add dates to imported Steam playtime").performScrollTo().performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_cloud_range_cutoff_hint))
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Choose date and time").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Review selected range").assertIsNotEnabled()
        composeRule.onRoot().captureRoboImage("settings-pages/cloud-history-imported-playtime/dark/$viewport.png")
    }

    @Test
    fun pairedDesktopShowsNamedInstallationsInline() {
        val desktop = PairedDesktop("Living room PC", AgentAddress("192.168.1.10"), "sample-pairing")
        val report = InstalledReport(
            desktop.pairingId,
            FIXED_SCREEN_TIME_MILLIS,
            mapOf(620L to 600_000_000L, 413150L to 12_000_000_000L, 123L to 100_000_000L),
        )
        val installations = DesktopInstallationList(report, listOf(
            DesktopInstallation(413150, report.games.getValue(413150), "Stardew Valley", "https://fixture.example/stardew.jpg"),
            DesktopInstallation(620, report.games.getValue(620), "Portal 2", "https://fixture.example/portal.jpg"),
            DesktopInstallation(123, 100_000_000L),
        ))
        var desktopState by mutableStateOf(DesktopAgentState(
            desktop = desktop,
            connection = AgentConnection.UNREACHABLE,
            report = report,
        ))
        var refreshes = 0
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize()) {
                    SettingsDetailScreen(
                        SettingsGroup.DESKTOP,
                        SettingsUiState(loading = false),
                        noopActions(),
                        desktopContent = {
                            WithFixtureArtwork {
                                DesktopAgentSettingsContent(
                                    desktopState, DesktopPairingUi(), {}, {}, {}, { refreshes++ }, {}, {},
                                    { _, _ -> }, installations,
                                )
                            }
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithText("3 installations").assertIsDisplayed()
        composeRule.onNodeWithText("Saved report", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Portal 2").assertIsDisplayed()
        composeRule.onNodeWithText("Stardew Valley").assertIsDisplayed()
        composeRule.onNodeWithText("App ID 123").assertIsDisplayed()
        composeRule.onNodeWithText("App ID 620").assertDoesNotExist()
        composeRule.onNode(isDialog()).assertDoesNotExist()
        val portal = composeRule.onNodeWithText("Portal 2")
        val stardew = composeRule.onNodeWithText("Stardew Valley")
        val sort = composeRule.onNodeWithContentDescription("Sort installed games")
        assertTrue(portal.fetchSemanticsNode().boundsInRoot.top < stardew.fetchSemanticsNode().boundsInRoot.top)
        sort.performClick()
        composeRule.onNodeWithText("Size (largest first)").performClick()
        assertTrue(stardew.fetchSemanticsNode().boundsInRoot.top < portal.fetchSemanticsNode().boundsInRoot.top)
        sort.performClick()
        composeRule.onNodeWithText("Name (A–Z)").performClick()
        assertTrue(portal.fetchSemanticsNode().boundsInRoot.top < stardew.fetchSemanticsNode().boundsInRoot.top)
        composeRule.onRoot().captureRoboImage("settings-pages/desktop-paired/dark/$viewport.png")
        composeRule.onNodeWithText("Check installed games").performClick()
        assertEquals(1, refreshes)
        composeRule.runOnIdle {
            desktopState = desktopState.copy(connection = AgentConnection.CONNECTED, supportsLaunch = true)
        }
        composeRule.onNodeWithText("Play on Desktop supported").assertIsDisplayed()
        composeRule.onNodeWithText("Saved report", substring = true).assertDoesNotExist()
        composeRule.onRoot().captureRoboImage("settings-pages/desktop-connected/dark/$viewport.png")
    }

    @Test
    fun aboutOpensProjectLinksInBothBuildsAndGatesTheInAppCheck() {
        val openedLinks = mutableListOf<String>()
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedLinks += uri
            }
        }
        var upgradeable by mutableStateOf(false)
        var state by mutableStateOf(SettingsUiState(loading = false))
        var reviewed = false
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                BacklogiumTheme(darkTheme = true) {
                    Surface(Modifier.fillMaxSize()) {
                        SettingsDetailScreen(
                            SettingsGroup.ABOUT,
                            state,
                            noopActions(),
                            installedVersion = "2.0.0",
                            upgradeable = upgradeable,
                            onOpenUpdate = { reviewed = true },
                        )
                    }
                }
            }
        }
        val owner = "https://github.com/cnhy-nero-diskard"
        val repository = "$owner/Backlogium"
        val links = linkedMapOf(
            "GitHub repository" to repository,
            "Maintained by Scansky" to owner,
            "Issue tracker" to "$repository/issues",
            "GitHub releases" to "$repository/releases",
            "MIT license" to "$repository/blob/master/LICENSE",
        )
        composeRule.onNodeWithText("Backlogium 2.0.0").assertIsDisplayed()
        composeRule.onNodeWithText("Check for updates").assertDoesNotExist()
        links.keys.forEach { composeRule.onNodeWithText(it).performScrollTo().performClick() }
        assertEquals(links.values.toList(), openedLinks)

        composeRule.runOnIdle { upgradeable = true }
        composeRule.onNodeWithText("Check for updates").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("GitHub repository").performScrollTo().performClick()
        assertEquals(links.values.toList() + repository, openedLinks)
        composeRule.onRoot().captureRoboImage("settings-pages/about-release/dark/$viewport.png")

        composeRule.onNodeWithText("No check has completed").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            val offer = AvailableUpdate("v2.1.0", "2.1.0", 2_001_000, "Release", "", "app.apk",
                "https://example.test/app.apk", "https://example.test/app.apk.sha256")
            state = state.copy(
                appUpdateState = AppUpdateState(
                    available = offer,
                    lastCheckAtMillis = 1_796_558_400_000L,
                    lastAttemptAtMillis = 1_796_558_500_000L,
                ),
                updateCheckMessage = SettingsText(R.string.settings_update_check_failed),
                updateCheckSeverity = SettingsResultSeverity.ERROR,
            )
        }
        composeRule.onNodeWithText("Last completed check", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Check did not complete", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Review update").performScrollTo().performClick()
        assertTrue(reviewed)
    }

    private fun capturePages(dark: Boolean) {
        composeRule.mainClock.autoAdvance = true
        var group by mutableStateOf(SettingsGroup.entries.first())
        val theme = if (dark) "dark" else "light"
        val state = SettingsUiState(
            loading = false,
            configured = true,
            steamId = steamLibraryStats.steamId,
            steamLibraryStats = steamLibraryStats,
            cachedLibraryCounts = screenshotCachedLibraryCounts,
            apiKeyMasked = "••••1234",
            cloudEndpoint = "https://reader.example",
        )
        val actions = noopActions()
        composeRule.setContent {
            BacklogiumTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    key(group) {
                        SettingsDetailScreen(group, state, actions, installedVersion = "2.0.0", desktopContent = {
                            DesktopAgentSettingsContent(com.example.backlogium.data.agent.DesktopAgentState(),
                                DesktopPairingUi(), {}, {}, {}, {}, {}, {}, { _, _ -> })
                        }, gameTagsContent = {
                            GameTagsContent(
                                GameTagsState(
                                    TagLookupStatus(TagSource.STEAM, lastLookupAt = 1_767_225_600_000),
                                    games = 345, answered = 341,
                                ),
                                onAction = {},
                            )
                        })
                    }
                }
            }
        }
        for (page in SettingsGroup.entries) {
            composeRule.runOnIdle { group = page }
            composeRule.mainClock.advanceTimeBy(64)
            composeRule.onNodeWithTag("settings-detail-title").assertTextEquals(composeRule.activity.getString(page.titleRes))
            if (page == SettingsGroup.PRIVACY) {
                composeRule.onNodeWithText("Cached library · All time").assertIsDisplayed()
                composeRule.onNodeWithText("357 cached entries").assertIsDisplayed()
                composeRule.onNodeWithText("345 visible · 12 hidden").assertIsDisplayed()
            }
            composeRule.onRoot().captureRoboImage("settings-pages/${page.route.substringAfterLast('/')}/$theme/$viewport.png")
        }
    }
}

/** Actions that do nothing, for tests of what a Settings page shows. */
internal fun noopActions() = SettingsActions(
    onSyncNow = {},
    onReconcileNow = {},
    onFieldChanged = { _, _ -> },
    onQuestModeChanged = {},
    onAdvancedExpandedChanged = {},
    onRequestSave = {},
    onDiscardChanges = {},
    onConfirmSave = {},
    onDismissConfirmation = {},
    onLiveMonitorEnabledChanged = {},
    onImportHistory = {},
    onResetHistoryImport = {},
    onAutoSnapshotEnabledChanged = {},
    onSnapshotRetentionCountChanged = {},
    onSnapshotIntervalHoursChanged = {},
    onExportBackup = {},
    onImportBackup = {},
    onRestoreSnapshot = {},
    onDeleteSnapshot = {},
    onConfirmMismatchImport = {},
    onDismissMismatchImport = {},
    onDismissBackupMessage = {},
)

private const val BACKUP_TIMESTAMP_DIFF_THRESHOLD = 0.001f
