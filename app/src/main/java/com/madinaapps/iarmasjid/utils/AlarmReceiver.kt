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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.util.UUID


class AlarmReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayerName = intent.getStringExtra(NotificationController.PRAYER_NAME_KEY) ?: return
        val typeName = intent.getStringExtra(NotificationController.NOTIFICATION_TYPE_KEY) ?: return

        // The alert goes first so that a slow or failing widget update can't hold it up
        if (typeName != NotificationController.WIDGET_NOTIFICATION_TYPE) {
            val prayerTime = intent.getLongExtra(NotificationController.PRAYER_TIME_KEY, 0L).takeIf { it > 0 }
            postAlert(context, prayerName, typeName, prayerTime?.let(Instant::ofEpochMilli))
        }

        try {
            updateWidgets(context)
        } catch (e: Exception) {
            Log.e("AlarmReceiver", "Unable to update widgets", e)
        }
    }

    private fun postAlert(context: Context, prayerName: String, typeName: String, prayerTime: Instant?) {
        val prayer: Prayer
        val type: NotificationType
        try {
            prayer = Prayer.valueOf(prayerName)
            type = NotificationType.valueOf(typeName)
        } catch (e: Exception) {
            Log.d("INFO", "Unable to parse extras $e")
            return
        }

        if (!isAlertEnabled(context, prayer)) return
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

    /** The alarm can outlive the setting if it was turned off while no schedule was loaded. */
    private fun isAlertEnabled(context: Context, prayer: Prayer): Boolean {
        return try {
            runBlocking { DataStoreManager(context).getNotificationEnabled(prayer).first() }
        } catch (e: Exception) {
            Log.e("AlarmReceiver", "Unable to read the setting for $prayer", e)
            true
        }
    }

    private fun updateWidgets(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, AppWidget::class.java)
        )
        if (appWidgetIds.isEmpty()) return

        val dataStoreManager = DataStoreManager(context)
        val repository = com.madinaapps.iarmasjid.data.PrayerScheduleRepository(dataStoreManager)
        val viewModel = PrayerTimesViewModel(context, repository)
        runBlocking {
            viewModel.loadData(cacheOnly = true)
        }
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, viewModel)
        }
    }

    private companion object {
        const val PRAYER_ALERT_TAG = "prayer_alert"
    }
}
