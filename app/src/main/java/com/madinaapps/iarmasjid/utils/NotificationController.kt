package com.madinaapps.iarmasjid.utils

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import androidx.annotation.RequiresApi
import com.madinaapps.iarmasjid.MainActivity
import com.madinaapps.iarmasjid.model.NotificationEvent
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.json.PrayerDay
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** The user's current choices for one prayer's alert. */
data class AlertSettings(val enabled: Boolean, val type: NotificationType)

class NotificationController {
    companion object {
        const val PRAYER_NAME_KEY = "PRAYER_NAME"
        const val PRAYER_TIME_KEY = "PRAYER_TIME"
        const val NOTIFICATION_TYPE_KEY = "NOTIFICATION_TYPE"
        const val WIDGET_NOTIFICATION_TYPE = "WIDGET"

        private const val MAX_NOTIFICATIONS: Int = 42

        fun setupNotificationChannels(context: Context) {
            // Create the NotificationChannel, but only on API 26+ because
            // the NotificationChannel class is new and not in the support library
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationType.entries.forEach { type ->
                    createChannel(type, context)
                }
                val channelId = "general_notifications" // Must match manifest value
                val channelName = "General Notifications" // User-visible title in Settings
                val channelDescription = "Important updates and announcements"
                val importance = NotificationManager.IMPORTANCE_HIGH // Controls heads-up banner

                val channel = NotificationChannel(channelId, channelName, importance).apply {
                    description = channelDescription
                }

                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            }
        }

        @RequiresApi(Build.VERSION_CODES.O)
        private fun createChannel(type: NotificationType, context: Context) {
            val soundUri = type.soundUri(context)
            val descriptionText = "Notifications for the IAR prayer times (${type.title()})"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(type.channelId(), channelName(type), importance).apply {
                description = descriptionText

                if (soundUri != null) {
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(soundUri, audioAttributes)
                } else {
                    setSound(null, null)
                }
            }
            // Register the channel with the system
            val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

        /** The name shown in system settings. */
        fun channelName(type: NotificationType): String = "IAR Prayer Times - ${type.title()}"

        /** The sound the alert for [prayer] uses when [type] is the selected adhan sound. */
        fun alertType(prayer: Prayer, type: NotificationType): NotificationType {
            return if (prayer == Prayer.SHURUQ && type != NotificationType.SILENT) NotificationType.SHURUQ else type
        }

        /**
         * The sound to use for an alert that is being delivered, or null if it was turned off. Falls
         * back to [scheduledType] when the settings couldn't be read, so that the alert isn't lost.
         */
        internal fun alertTypeAtDelivery(prayer: Prayer, scheduledType: NotificationType, settings: AlertSettings?): NotificationType? {
            if (settings == null) return scheduledType
            return if (settings.enabled) alertType(prayer, settings.type) else null
        }

        /** The sounds whose channel is turned off in system settings, which blocks their alerts. */
        fun blockedTypes(context: Context): Set<NotificationType> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptySet()
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            return NotificationType.entries.filter {
                notificationManager.getNotificationChannel(it.channelId())?.importance == NotificationManager.IMPORTANCE_NONE
            }.toSet()
        }

        /**
         * The title of the alert for [prayer], or null if it's too late to be useful. Alarms can be
         * delivered late, so the time left is worked out from [prayerTime] when the alert is posted.
         */
        internal fun alertTitle(prayer: Prayer, prayerTime: Instant?, now: Instant): String? {
            if (prayer.notificationOffset() == 0L) return prayer.title()

            // Alarms set by older versions don't include the time
            val secondsLeft = if (prayerTime != null) Duration.between(now, prayerTime).seconds else prayer.notificationOffset() * 60
            if (secondsLeft <= 0) return null
            val minutesLeft = (secondsLeft + 59) / 60
            return "${prayer.title()} is in $minutesLeft ${if (minutesLeft == 1L) "minute" else "minutes"}"
        }

        internal class AlarmPlan(val schedule: List<NotificationEvent>, val cancel: List<NotificationEvent>)

        /**
         * Decides which alarms to set and which to cancel. Events that are already due are in neither
         * list: Android may still be about to deliver their alarm, so it has to be left alone.
         */
        internal fun planAlarms(prayerDays: List<PrayerDay>, enabledPrayers: List<Prayer>, hasWidgets: Boolean, now: Instant): AlarmPlan {
            val prayerEvents = prayerDays
                .flatMap { it.prayerTimes }
                .map { NotificationEvent(it.prayer, it.adhan, it.iqamah, false) }
            val widgetEvents = prayerDays.map { NotificationEvent(Prayer.SHURUQ, it.adhanTime(Prayer.SHURUQ), null, true) }
            val upcoming = (prayerEvents + widgetEvents).filter { it.notificationTime() > now }
            val schedule = upcoming
                .filter { it.shouldSchedule(enabledPrayers, hasWidgets) }
                .sortedBy { it.notificationTime() }
                .take(MAX_NOTIFICATIONS)
            return AlarmPlan(schedule, upcoming - schedule.toSet())
        }

        fun scheduleNotifications(context: Context, type: NotificationType, prayerDays: List<PrayerDay>, enabledPrayers: List<Prayer>, widgetsEnabled: Boolean) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val plan = planAlarms(prayerDays, enabledPrayers, widgetsEnabled, Instant.now())

            // Older versions numbered their alarms from 0, and these would otherwise go off as well
            (0..MAX_NOTIFICATIONS).forEach { cancelAlarm(context, alarmManager, it) }
            plan.cancel.forEach { cancelAlarm(context, alarmManager, it.requestCode()) }

            plan.schedule.forEach { event ->
                val isWidgetUpdate = event.widgetOnly || !enabledPrayers.contains(event.prayer)
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    putExtra(PRAYER_NAME_KEY, event.prayer.toString())
                    putExtra(PRAYER_TIME_KEY, event.adhan.time)
                    putExtra(NOTIFICATION_TYPE_KEY, if (isWidgetUpdate) WIDGET_NOTIFICATION_TYPE else alertType(event.prayer, type).toString())
                }
                val pendingIntent = PendingIntent.getBroadcast(context, event.requestCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                setAlarm(context, alarmManager, event.notificationTime().toEpochMilli(), pendingIntent)
            }
        }

        private fun cancelAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
            val intent = Intent(context, AlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE) ?: return
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        private fun setAlarm(context: Context, alarmManager: AlarmManager, triggerTime: Long, pendingIntent: PendingIntent) {
            // Android 12 lets users turn off exact alarms, and setAlarmClock throws when they have.
            // The alert can then arrive late, but it still arrives.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                return
            }
            val contentIntent = Intent(context, MainActivity::class.java)
            val alarmIntent: PendingIntent = PendingIntent.getActivity(context, UUID.randomUUID().hashCode(), contentIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerTime, alarmIntent), pendingIntent)
        }
    }
}