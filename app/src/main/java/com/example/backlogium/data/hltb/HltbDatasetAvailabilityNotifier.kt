package com.example.backlogium.data.hltb

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.example.backlogium.R
import com.example.backlogium.data.notifications.canPostToChannel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

const val OPEN_HLTB_DATASET_EXTRA = "com.example.backlogium.OPEN_HLTB_DATASET"

@Singleton
class HltbDatasetAvailabilityNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    @SuppressLint("MissingPermission")
    fun post(version: Long): Boolean {
        if (!context.canPostToChannel(CHANNEL_ID)) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.putExtra(OPEN_HLTB_DATASET_EXTRA, version) ?: return false
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.hltb_update_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
            val action = PendingIntent.getActivity(
                context, NOTIFICATION_ID, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.notify(NOTIFICATION_ID, NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_backlogium)
                .setContentTitle(context.getString(R.string.hltb_update_title, version))
                .setContentText(context.getString(R.string.hltb_update_body))
                .setContentIntent(action)
                .setAutoCancel(true)
                .build())
            true
        }.getOrDefault(false)
    }

    private companion object {
        const val CHANNEL_ID = "completion_times_updates"
        const val NOTIFICATION_ID = 4212
    }
}
