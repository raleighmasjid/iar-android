package com.madinaapps.iarmasjid

import com.madinaapps.iarmasjid.model.NotificationEvent
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.json.AdhanSchedule
import com.madinaapps.iarmasjid.model.json.Hijri
import com.madinaapps.iarmasjid.model.json.IqamahSchedule
import com.madinaapps.iarmasjid.model.json.PrayerDay
import com.madinaapps.iarmasjid.model.json.PrayerSchedule
import com.madinaapps.iarmasjid.utils.NotificationController
import com.madinaapps.iarmasjid.utils.RefreshNotificationsWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.OffsetDateTime
import java.util.Date

class RefreshNotificationsWorkerTest {
    private var now = at("06:00")
    private val alarms = mutableMapOf<Int, NotificationEvent>()

    private fun at(time: String) = Date.from(OffsetDateTime.parse("2026-12-26T$time:00-05:00").toInstant())

    private fun schedule(isha: String) = PrayerSchedule(
        listOf(
            PrayerDay(
                at("00:00"),
                Hijri(16, 7, 1448, "Rajab"),
                AdhanSchedule(at("06:07"), at("07:23"), at("12:16"), at("14:49"), at("17:07"), at(isha)),
                IqamahSchedule(at("06:30"), at("13:35"), at("15:30"), at("17:17"), at("19:30"), null)
            )
        ),
        emptyList(),
        null
    )

    private fun setAlarms(schedule: PrayerSchedule) {
        val plan = NotificationController.planAlarms(schedule.prayerDays, Prayer.entries, false, now.toInstant())
        plan.schedule.forEach { alarms[it.requestCode()] = it }
    }

    private fun adhan(prayer: Prayer) = alarms.values.filter { it.prayer == prayer }.map { it.adhan }

    @Test
    fun fajrDuringASlowFetch_alreadyHasItsAlarm() = runBlocking {
        val result = RefreshNotificationsWorker.refreshAlarms(
            saved = schedule(isha = "18:23"),
            fetch = {
                now = at("06:08")
                assertEquals(listOf(at("06:07")), adhan(Prayer.FAJR))
                Result.success(schedule(isha = "18:25"))
            },
            setAlarms = ::setAlarms
        )

        assertTrue(result.isSuccess)
        // The new schedule updates the later alarms and leaves Fajr's in place
        assertEquals(listOf(at("06:07")), adhan(Prayer.FAJR))
        assertEquals(listOf(at("18:25")), adhan(Prayer.ISHA))
    }

    @Test
    fun failedFetch_keepsTheSavedAlarms() = runBlocking {
        val result = RefreshNotificationsWorker.refreshAlarms(
            saved = schedule(isha = "18:23"),
            fetch = { Result.failure(IOException()) },
            setAlarms = ::setAlarms
        )

        assertTrue(result.isFailure)
        assertEquals(listOf(at("18:23")), adhan(Prayer.ISHA))
    }
}
