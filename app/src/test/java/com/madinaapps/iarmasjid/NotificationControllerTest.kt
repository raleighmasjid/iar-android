package com.madinaapps.iarmasjid

import com.madinaapps.iarmasjid.model.NotificationEvent
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.json.AdhanSchedule
import com.madinaapps.iarmasjid.model.json.Hijri
import com.madinaapps.iarmasjid.model.json.IqamahSchedule
import com.madinaapps.iarmasjid.model.json.PrayerDay
import com.madinaapps.iarmasjid.utils.AlertSettings
import com.madinaapps.iarmasjid.utils.NotificationController
import com.madinaapps.iarmasjid.utils.resultWithin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date

class NotificationControllerTest {
    private val zone = ZoneId.of("America/New_York")
    private val firstDay = LocalDate.of(2026, 7, 1)
    private val week = (0L..6L).map { prayerDay(firstDay.plusDays(it)) }

    private fun at(day: LocalDate, time: String): Date = Date.from(day.atTime(LocalTime.parse(time)).atZone(zone).toInstant())

    private fun prayerDay(day: LocalDate, isha: String = "21:55"): PrayerDay {
        val adhan = AdhanSchedule(
            fajr = at(day, "04:30"),
            shuruq = at(day, "06:00"),
            dhuhr = at(day, "13:20"),
            asr = at(day, "17:10"),
            maghrib = at(day, "20:35"),
            isha = at(day, isha)
        )
        val iqamah = IqamahSchedule(
            fajr = adhan.fajr, dhuhr = adhan.dhuhr, asr = adhan.asr, maghrib = adhan.maghrib, isha = adhan.isha, taraweeh = null
        )
        return PrayerDay(at(day, "00:00"), Hijri(day = 1, year = 1448, month = 1, monthName = "Muharram"), adhan, iqamah)
    }

    private fun plan(now: Date, enabled: List<Prayer> = Prayer.entries, hasWidgets: Boolean = false) =
        NotificationController.planAlarms(week, enabled, hasWidgets, now.toInstant())

    private fun isFirstFajr(event: NotificationEvent) = event.prayer == Prayer.FAJR && event.adhan == at(firstDay, "04:30")

    @Test
    fun refreshBeforeDelivery_leavesTheLateAlarmAlone() {
        val fajr = plan(at(firstDay, "04:00")).schedule.first()
        assertTrue(isFirstFajr(fajr))

        val refreshed = plan(at(firstDay, "04:35"))

        // Not rescheduled, which would alert twice, not cancelled, and not taken over by another prayer
        assertFalse(refreshed.schedule.any(::isFirstFajr))
        assertFalse(refreshed.cancel.any(::isFirstFajr))
        assertFalse((refreshed.schedule + refreshed.cancel).any { it.requestCode() == fajr.requestCode() })
    }

    @Test
    fun requestCodes_stayTheSameAcrossRefreshes() {
        val before = plan(at(firstDay, "04:00")).schedule.associate { it.adhan to it.requestCode() }
        val after = plan(at(firstDay, "14:00")).schedule
        assertTrue(after.isNotEmpty())
        after.filter { it.adhan in before }.forEach { assertEquals(before[it.adhan], it.requestCode()) }
    }

    @Test
    fun requestCodes_areUniqueAndDontOverlapOldNumbering() {
        val plan = plan(at(firstDay, "00:00"), hasWidgets = true)
        val codes = (plan.schedule + plan.cancel).map { it.requestCode() }
        assertEquals(7 * 7, codes.size)
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(codes.all { it > 42 })
    }

    @Test
    fun requestCodes_differWhenPrayerCrossesMidnightUtc() {
        // 7:59 PM and 8:01 PM EDT are on either side of midnight UTC
        val days = listOf(prayerDay(firstDay, isha = "20:01"), prayerDay(firstDay.plusDays(1), isha = "19:59"))
        val codes = days.map { NotificationEvent(Prayer.ISHA, it.adhan.isha, null, false).requestCode() }
        assertEquals(codes[0] + 10, codes[1])
    }

    @Test
    fun disabledPrayers_areCancelledAndOthersKept() {
        val plan = plan(at(firstDay, "00:00"), enabled = listOf(Prayer.FAJR))
        assertEquals(7, plan.schedule.size)
        assertTrue(plan.schedule.all { it.prayer == Prayer.FAJR })
        assertEquals(6 * 7, plan.cancel.size)
        assertTrue(plan.cancel.none { it.prayer == Prayer.FAJR })
    }

    @Test
    fun sunriseTitle_usesTheTimeLeftAtDelivery() {
        val sunrise = at(firstDay, "06:00").toInstant()
        fun title(now: Instant) = NotificationController.alertTitle(Prayer.SHURUQ, sunrise, now)

        assertEquals("Sunrise is in 30 minutes", title(sunrise.minusSeconds(30 * 60)))
        assertEquals("Sunrise is in 30 minutes", title(sunrise.minusSeconds(30 * 60).plusMillis(250)))
        assertEquals("Sunrise is in 10 minutes", title(sunrise.minusSeconds(10 * 60)))
        assertEquals("Sunrise is in 1 minute", title(sunrise.minusSeconds(20)))
        assertNull(title(sunrise))
        assertNull(title(sunrise.plusSeconds(600)))
    }

    @Test
    fun title_withoutSunriseTimeOrOffset() {
        val now = at(firstDay, "06:00").toInstant()
        assertEquals("Sunrise is in 30 minutes", NotificationController.alertTitle(Prayer.SHURUQ, null, now))
        assertEquals("Fajr", NotificationController.alertTitle(Prayer.FAJR, now.minusSeconds(1200), now))
    }

    @Test
    fun alertType_usesTheSunriseSoundUnlessSilent() {
        assertEquals(NotificationType.SHURUQ, NotificationController.alertType(Prayer.SHURUQ, NotificationType.ALAFASY))
        assertEquals(NotificationType.SILENT, NotificationController.alertType(Prayer.SHURUQ, NotificationType.SILENT))
        assertEquals(NotificationType.ALAFASY, NotificationController.alertType(Prayer.ASR, NotificationType.ALAFASY))
    }

    @Test
    fun alertTypeAtDelivery_followsChangesMadeAfterTheAlarmWasSet() {
        fun deliver(prayer: Prayer, scheduled: NotificationType, settings: AlertSettings?) =
            NotificationController.alertTypeAtDelivery(prayer, scheduled, settings)
        val silent = AlertSettings(enabled = true, type = NotificationType.SILENT)

        // Switched to Silent between the prayer time and delivery
        assertEquals(NotificationType.SILENT, deliver(Prayer.FAJR, NotificationType.ALAFASY, silent))
        assertEquals(NotificationType.SILENT, deliver(Prayer.SHURUQ, NotificationType.SHURUQ, silent))
        assertEquals(
            NotificationType.SHURUQ,
            deliver(Prayer.SHURUQ, NotificationType.SILENT, AlertSettings(enabled = true, type = NotificationType.ALAFASY))
        )

        assertNull(deliver(Prayer.FAJR, NotificationType.ALAFASY, silent.copy(enabled = false)))
        assertEquals(NotificationType.ALAFASY, deliver(Prayer.FAJR, NotificationType.ALAFASY, null))
    }

    @Test
    fun resultWithin_failsOnErrorsAndTimeouts() = runBlocking {
        assertEquals(1, resultWithin(1_000) { 1 }.getOrNull())
        assertTrue(resultWithin(1_000) { error("unreadable") }.isFailure)
        assertTrue(resultWithin(20) { delay(10_000) }.isFailure)
    }
}
