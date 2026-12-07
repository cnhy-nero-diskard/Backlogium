package com.example.backlogium.data.notifications

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal fun Context.canPostToChannel(channel: String): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(this).areNotificationsEnabled() &&
        getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
