package com.example.backlogium.ui.settings

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.example.backlogium.data.backup.BackupExport
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolder
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupStatus
import com.example.backlogium.ui.screenshot.noopActions
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupSettingsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun thePageSaysWhenTheLatestBackupLeavesOutJevsAnswers() {
        val older = BackupEntry("older", "older.json", 1_000)
        val latest = BackupEntry("latest", "latest.json", 2_000, leavesOutJev = true)
        var state by mutableStateOf(state(latest, older))
        compose.setContent {
            BacklogiumTheme { SettingsDetailScreen(SettingsGroup.BACKUPS, state, noopActions()) }
        }
        val notice = compose.onNodeWithText(
            "Jev’s answers were left out of the latest backup, because it would be too large to restore with them.",
        )
        notice.performScrollTo().assertExists()

        // The next backup has room for them again.
        compose.runOnIdle { state = state(BackupEntry("next", "next.json", 3_000), latest, older) }
        notice.assertDoesNotExist()
    }

    @Test fun aFinishedExportSaysWhetherJevsAnswersAreInIt() {
        assertEquals("Backup exported.", text(BackupExport.COMPLETE))
        assertEquals(
            "Backup exported without Jev’s answers. With them, it would be too large to import.",
            text(BackupExport.WITHOUT_JEV_ANSWERS),
        )
    }

    private fun state(vararg entries: BackupEntry) = SettingsUiState(
        loading = false,
        backups = BackupStatus(
            folder = BackupFolder(BackupFolderAccess.Ready, "Backups"),
            entries = entries.toList(),
            lastVerifiedAt = entries.first().writtenAtMillis,
            attempt = BackupAttempt.Saved,
        ),
    )

    private fun text(export: BackupExport): String =
        export.describe().resolve(RuntimeEnvironment.getApplication().resources)
}
