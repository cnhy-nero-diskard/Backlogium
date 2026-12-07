package com.example.backlogium.data.updates

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import android.widget.Toast
import com.example.backlogium.work.ActivityVisibilityTracker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bridges PackageInstaller callbacks to the selected release and its artifact. */
@AndroidEntryPoint
class UpdateInstallReceiver : BroadcastReceiver() {
    @Inject lateinit var updateStateStore: UpdateStateStore
    @Inject lateinit var notifier: UpdateNotifier
    @Inject lateinit var installRecovery: UpdateInstallRecovery
    @Inject lateinit var activityVisibility: ActivityVisibilityTracker
    @Inject lateinit var installedPackage: InstalledPackageInfoProvider
    @Inject lateinit var artifactStore: UpdateArtifactStore

    override fun onReceive(context: Context, intent: Intent) {
        val tag = intent.getStringExtra(INSTALL_UPDATE_TAG_EXTRA) ?: return
        val release = ReleaseVersion.parse(tag) ?: return
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                if (status == PackageInstaller.STATUS_SUCCESS) {
                    artifactStore.delete(tag)
                    val versionCode = runCatching { installedPackage.installed().versionCode }.getOrNull()
                    updateStateStore.clearAvailableThrough(versionCode ?: release.versionCode)
                    relaunch(context, release.versionName)
                } else {
                    installRecovery.withActiveSession(tag, sessionId) {
                        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                            requestConfirmation(context, intent, tag, sessionId)
                        } else {
                            failInstall(
                                context, tag,
                                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.takeIf { it.isNotBlank() }
                                    ?: "The update was not installed.",
                            )
                        }
                    }
                }
            } catch (failure: Exception) {
                Log.w("UpdateInstallReceiver", "Could not handle installer callback for $tag", failure)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun requestConfirmation(context: Context, intent: Intent, tag: String, sessionId: Int) {
        val confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        if (confirmation == null) {
            failInstall(context, tag, "Android did not provide an update confirmation screen.")
            return
        }
        updateStateStore.markInstallPending(tag)
        if (launchWhileVisible(context, confirmation) || notifier.notifyInstallConfirmation(confirmation)) return

        artifactStore.delete(tag)
        installRecovery.recoverFromUnavailableNotification(tag, sessionId)
        Toast.makeText(context, UPDATE_CONFIRMATION_UNAVAILABLE_MESSAGE, Toast.LENGTH_LONG).show()
    }

    private suspend fun failInstall(context: Context, tag: String, message: String) {
        artifactStore.delete(tag)
        updateStateStore.markInstallFailed(tag, message)
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    private fun launchWhileVisible(context: Context, intent: Intent): Boolean =
        activityVisibility.hasResumedActivity && runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess

    private fun relaunch(context: Context, versionName: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP) ?: return
        if (!launchWhileVisible(context, launch)) notifier.notifyInstallComplete(versionName)
    }
}
