package com.madinaapps.iarmasjid

import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.json.AdhanSchedule
import com.madinaapps.iarmasjid.model.json.Hijri
import com.madinaapps.iarmasjid.model.json.IqamahSchedule
import com.madinaapps.iarmasjid.model.json.PrayerDay
import com.madinaapps.iarmasjid.model.json.PrayerSchedule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.OffsetDateTime
import java.util.Date
import java.util.TimeZone

class PrayerScheduleTest {
    private val phoneZone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    private fun at(day: Int, time: String) = Date.from(OffsetDateTime.parse("2026-12-${day}T$time:00-05:00").toInstant())

    private fun prayerDay(day: Int) = PrayerDay(
        at(day, "00:00"),
        Hijri(16, 7, 1448, "Rajab"),
        AdhanSchedule(at(day, "06:07"), at(day, "07:23"), at(day, "12:16"), at(day, "14:49"), at(day, "17:07"), at(day, "18:23")),
        IqamahSchedule(at(day, "06:30"), at(day, "13:35"), at(day, "15:30"), at(day, "17:17"), at(day, "19:30"), null)
    )

    @Test
    fun daysFollowTheMasjidWhereverThePhoneIs() {
        val days = listOf(prayerDay(25), prayerDay(26), prayerDay(27))
        val schedule = PrayerSchedule(days, emptyList(), null)

        listOf("America/New_York", "America/Chicago", "Pacific/Honolulu", "Asia/Dubai", "Pacific/Auckland").forEach { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))

            assertEquals(zone, days.drop(1), schedule.validDays(at(26, "00:00")))
            assertEquals(zone, days.drop(1), schedule.validDays(at(26, "23:59")))
            assertEquals(zone, days.drop(2), schedule.validDays(at(27, "00:00")))

            assertEquals(zone, Prayer.ISHA, days[1].currentPrayer(at(26, "23:59"))?.prayer)
            assertEquals(zone, null, days[1].currentPrayer(at(27, "00:00")))
        }
    }
}
