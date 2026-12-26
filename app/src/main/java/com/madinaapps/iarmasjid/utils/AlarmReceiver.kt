package com.madinaapps.iarmasjid.utils

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.madinaapps.iarmasjid.MainActivity
import com.madinaapps.iarmasjid.R
import com.madinaapps.iarmasjid.data.DataStoreManager
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.ui.theme.AppColors
import com.madinaapps.iarmasjid.viewModel.PrayerTimesViewModel
import com.madinaapps.iarmasjid.widget.AppWidget
import com.madinaapps.iarmasjid.widget.updateAppWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.util.UUID

/** Runs [block], treating both an error and taking longer than [timeoutMillis] as a failure. */
internal suspend fun <T> resultWithin(timeoutMillis: Long, block: suspend () -> T): Result<T> {
    return try {
        Result.success(withTimeout(timeoutMillis) { block() })
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        Result.failure(e)
    }
}

class AlarmReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayerName = intent.getStringExtra(NotificationController.PRAYER_NAME_KEY) ?: return
        val typeName = intent.getStringExtra(NotificationController.NOTIFICATION_TYPE_KEY) ?: return
        val prayerTime = intent.getLongExtra(NotificationController.PRAYER_TIME_KEY, 0L).takeIf { it > 0 }
        val appContext = context.applicationContext

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // The alert goes first so that a slow or failing widget update can't hold it up
                if (typeName != NotificationController.WIDGET_NOTIFICATION_TYPE) {
                    postAlert(appContext, prayerName, typeName, prayerTime?.let(Instant::ofEpochMilli))
                }
                resultWithin(WIDGET_TIMEOUT_MILLIS) { updateWidgets(appContext) }
                    .onFailure { Log.e("AlarmReceiver", "Unable to update widgets", it) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun postAlert(context: Context, prayerName: String, typeName: String, prayerTime: Instant?) {
        val prayer: Prayer
        val scheduledType: NotificationType
        try {
            prayer = Prayer.valueOf(prayerName)
            scheduledType = NotificationType.valueOf(typeName)
        } catch (e: Exception) {
            Log.d("INFO", "Unable to parse extras $e")
            return
        }

        // A late alarm isn't updated when the settings change, so check them now
        val settings = resultWithin(SETTINGS_TIMEOUT_MILLIS) { readSettings(context, prayer) }
            .onFailure { Log.e("AlarmReceiver", "Unable to read the settings for $prayer", it) }
            .getOrNull()
        val type = NotificationController.alertTypeAtDelivery(prayer, scheduledType, settings) ?: return
        val title = NotificationController.alertTitle(prayer, prayerTime, Instant.now()) ?: return

        val contentIntent = Intent(context, MainActivity::class.java)
        val pendingIntent: PendingIntent = PendingIntent.getActivity(context, UUID.randomUUID().hashCode(), contentIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val builder = NotificationCompat.Builder(context, type.channelId())
            .setContentTitle(title)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(AppColors.primaryFixed.toArgb())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(type.soundUri(context))
            .setShowWhen(true)
            .setWhen(Instant.now().toEpochMilli())
        with(NotificationManagerCompat.from(context)) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                // Each prayer's alert replaces its previous one. Android drops new notifications
                // once an app has 50 showing, so uncleared alerts must not pile up.
                notify(PRAYER_ALERT_TAG, prayer.ordinal, builder.build())
            }
        }
    }

    private suspend fun readSettings(context: Context, prayer: Prayer): AlertSettings {
        val dataStoreManager = DataStoreManager(context)
        return AlertSettings(
            enabled = dataStoreManager.getNotificationEnabled(prayer).first(),
            type = dataStoreManager.getNotificationType().first()
        )
    }

    private suspend fun updateWidgets(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, AppWidget::class.java)
        )
        if (appWidgetIds.isEmpty()) return

        val dataStoreManager = DataStoreManager(context)
        val repository = com.madinaapps.iarmasjid.data.PrayerScheduleRepository(dataStoreManager)
        val viewModel = PrayerTimesViewModel(context, repository)
        viewModel.loadData(cacheOnly = true)
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, viewModel)
        }
    }

    private companion object {
        const val PRAYER_ALERT_TAG = "prayer_alert"

        // Android allows a receiver about 10 seconds in total
        const val SETTINGS_TIMEOUT_MILLIS = 3_000L
        const val WIDGET_TIMEOUT_MILLIS = 5_000L
    }
}
