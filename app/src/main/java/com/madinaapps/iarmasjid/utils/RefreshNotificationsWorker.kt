package com.madinaapps.iarmasjid.utils

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.madinaapps.iarmasjid.data.DataStoreManager
import com.madinaapps.iarmasjid.data.PrayerScheduleRepository
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.json.PrayerSchedule
import com.madinaapps.iarmasjid.widget.AppWidget
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class RefreshNotificationsWorker(private val appContext: Context, workerParams: WorkerParameters):
    CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val MAX_RETRIES = 5

        private fun periodicRequest(): PeriodicWorkRequest {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            return PeriodicWorkRequestBuilder<RefreshNotificationsWorker>(24, TimeUnit.HOURS, 6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInitialDelay(24, TimeUnit.HOURS)
                .addTag("DAILY_REFRESH_NOTIFICATIONS_WORKER")
                .build()
        }

        /**
         * Doesn't wait for a connection. Restarting the device clears all alarms, and without a
         * connection they can still be restored from the saved schedule.
         */
        private fun oneTimeRequest(): OneTimeWorkRequest {
            return OneTimeWorkRequestBuilder<RefreshNotificationsWorker>()
                .addTag("ONETIME_REFRESH_NOTIFICATIONS_WORKER")
                .build()
        }

        fun schedulePeriodic(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("DAILY_REFRESH_NOTIFICATIONS",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    periodicRequest()
                )
        }

        fun scheduleOneTime(context: Context) {
            WorkManager.getInstance(context)
                .enqueue(oneTimeRequest())
        }
    }

    override suspend fun doWork(): Result {
        val dataStoreManager = DataStoreManager(appContext = appContext)
        val repository = PrayerScheduleRepository(dataStoreManager)

        val scheduleResult = repository.fetchPrayerSchedule(forceRefresh = false)
        scheduleNotifications(dataStoreManager, scheduleResult.getOrNull() ?: repository.getCachedPrayerSchedule())
        return when {
            scheduleResult.isSuccess -> Result.success()
            runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> Result.failure()
        }
    }

    private suspend fun scheduleNotifications(dataStoreManager: DataStoreManager, schedule: PrayerSchedule?) {
        val notificationsMap = dataStoreManager.getAllNotificationsEnabled().first()
        val enabledPrayers = Prayer.entries.filter { notificationsMap[it] == true }
        val appWidgetManager = AppWidgetManager.getInstance(appContext)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(
            ComponentName(appContext, AppWidget::class.java)
        )
        val widgetsEnabled = appWidgetIds.isNotEmpty()
        val type: NotificationType = dataStoreManager.getNotificationType().first()
        val prayerDays = schedule?.validDays() ?: emptyList()
        if (prayerDays.isNotEmpty() && (enabledPrayers.isNotEmpty() || widgetsEnabled)) {
            NotificationController.scheduleNotifications(appContext, type, prayerDays, enabledPrayers, widgetsEnabled)
        }
    }
}
