package com.madinaapps.iarmasjid

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.madinaapps.iarmasjid.data.DataStoreManager
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.utils.AlarmReceiver
import com.madinaapps.iarmasjid.utils.NotificationController
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Delivers alarms that were set with the Alafasy sound, after the settings have changed. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
class AlarmReceiverTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val settings = DataStoreManager(context)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        NotificationController.setupNotificationChannels(context)
        notificationManager.cancelAll()
    }

    @After
    fun tearDown() = runBlocking {
        notificationManager.cancelAll()
        settings.setNotification(false, Prayer.FAJR)
        settings.setNotificationType(NotificationType.SAADALGHAMIDI)
    }

    @Test
    fun lateAlert_usesTheCurrentSound() = runBlocking {
        settings.setNotification(true, Prayer.FAJR)
        settings.setNotificationType(NotificationType.SILENT)
        assertEquals(listOf(NotificationType.SILENT.channelId()), channelsAfterDelivery())
    }

    @Test
    fun lateAlert_isNotPostedOnceTurnedOff() = runBlocking {
        settings.setNotification(false, Prayer.FAJR)
        assertEquals(emptyList<String>(), channelsAfterDelivery())
    }

    private fun channelsAfterDelivery(): List<String> {
        val intent = Intent(context, AlarmReceiver::class.java)
            .putExtra(NotificationController.PRAYER_NAME_KEY, Prayer.FAJR.toString())
            .putExtra(NotificationController.NOTIFICATION_TYPE_KEY, NotificationType.ALAFASY.toString())
        context.sendBroadcast(intent)
        Thread.sleep(3_000)
        return notificationManager.activeNotifications.map { it.notification.channelId }
    }
}
