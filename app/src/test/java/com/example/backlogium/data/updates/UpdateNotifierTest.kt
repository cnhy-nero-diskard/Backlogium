package com.example.backlogium.data.updates

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class UpdateNotifierTest {
    @Test
    fun notificationPermissionAndBlockedChannelBothPreventDelivery() {
        val context = RuntimeEnvironment.getApplication()
        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        val notifier = AndroidUpdateNotifier(context)
        val offer = AvailableUpdate("v1.8.0", "1.8.0", 1_008_000L, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")

        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(notifier.notify(offer))
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.createNotificationChannel(NotificationChannel("app_updates", "App updates", NotificationManager.IMPORTANCE_NONE))
        assertFalse(notifier.notify(offer))
        assertEquals(0, manager.activeNotifications.size)
    }
}
