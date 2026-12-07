package com.example.backlogium

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.backlogium.data.hltb.OPEN_HLTB_DATASET_EXTRA
import com.example.backlogium.data.updates.OPEN_UPDATE_EXTRA
import com.example.backlogium.data.updates.OPEN_UPDATE_TAG_EXTRA
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.ui.BacklogiumAppRoot
import com.example.backlogium.ui.navigation.GameNotificationViewModel
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.updates.AppUpdateViewModel
import com.example.backlogium.ui.updates.UpdateOnboardingState
import com.example.backlogium.ui.updates.UpdatePreviewRequest
import com.example.backlogium.work.setup.FirstRunSetupGateway
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val gameNotifications: GameNotificationViewModel by viewModels()
    private val updates: AppUpdateViewModel by viewModels()
    @Inject lateinit var credentials: CredentialsRepository
    @Inject lateinit var setup: FirstRunSetupGateway

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readNotification(intent)
        updates.observeOnboarding(combine(credentials.credentialsStateFlow, setup.firstRunSetupActive) { credentials, active ->
            UpdateOnboardingState(credentials is CredentialsState.Configured, active)
        })
        updates.onColdLaunch()
        enableEdgeToEdge()
        setContent {
            BacklogiumTheme {
                BacklogiumAppRoot(
                    gameNotifications = gameNotifications,
                    updateViewModel = updates,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readNotification(intent)
    }

    private fun readNotification(intent: Intent) {
        GameNotificationIntent.read(intent)?.let(gameNotifications::request)
        val datasetVersion = intent.getLongExtra(OPEN_HLTB_DATASET_EXTRA, 0)
        if (datasetVersion > 0) updates.requestDatasetSettings(datasetVersion)
        if (intent.getBooleanExtra(OPEN_UPDATE_EXTRA, false)) {
            updates.requestPreview(UpdatePreviewRequest(intent.getStringExtra(OPEN_UPDATE_TAG_EXTRA), openAbout = true))
        }
    }
}
