package com.madinaapps.iarmasjid

import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.concurrent.CompletableFuture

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

        val delivery = deliverFajr()

        val posted = waitFor { postedAlerts().isNotEmpty() }
        assertTrue("No alert $TIMEOUT_SECONDS seconds after the receiver finished. $delivery", posted)
        assertEquals(listOf(NotificationType.SILENT.channelId()), postedAlerts())
    }

    @Test
    fun lateAlert_isNotPostedOnceTurnedOff() = runBlocking {
        settings.setNotification(false, Prayer.FAJR)

        deliverFajr()

        // The receiver has finished, so this only allows for Android showing an alert it was given
        Thread.sleep(1_000)
        assertEquals(emptyList<String>(), postedAlerts())
    }

    private fun postedAlerts() = notificationManager.activeNotifications.map { it.notification.channelId }

    /** Sends the alarm and waits until the receiver has finished with it. Returns when that happened. */
    private fun deliverFajr(): String {
        val intent = Intent(context, AlarmReceiver::class.java)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra(NotificationController.PRAYER_NAME_KEY, Prayer.FAJR.toString())
            .putExtra(NotificationController.NOTIFICATION_TYPE_KEY, NotificationType.ALAFASY.toString())
        val finished = CompletableFuture<Instant>()
        val onFinished = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                finished.complete(Instant.now())
            }
        }
        val sent = Instant.now()
        context.sendOrderedBroadcast(intent, null, onFinished, null, Activity.RESULT_OK, null, null)
        assertTrue("Sent at $sent, but the receiver hadn't finished by ${Instant.now()}", waitFor { finished.isDone })
        return "Sent at $sent, receiver finished at ${finished.get()}"
    }

    private fun waitFor(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_SECONDS * 1_000
        while (!condition()) {
            if (SystemClock.elapsedRealtime() > deadline) return false
            Thread.sleep(50)
        }
        return true
    }

    private companion object {
        const val TIMEOUT_SECONDS = 30L
    }
}
