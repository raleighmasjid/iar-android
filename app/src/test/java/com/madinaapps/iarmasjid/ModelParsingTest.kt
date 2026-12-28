package com.madinaapps.iarmasjid

import org.junit.Assert
import org.junit.Test
import com.madinaapps.iarmasjid.api.ApiClient
import com.madinaapps.iarmasjid.api.decodeList
import com.madinaapps.iarmasjid.model.json.Campus
import com.madinaapps.iarmasjid.model.json.News
import com.madinaapps.iarmasjid.model.json.PrayerDay
import com.madinaapps.iarmasjid.model.json.PrayerSchedule
import java.time.OffsetDateTime
import java.util.Date

class ModelParsingTest {
    @Test
    fun parsingPrayerTimes() {

        val prayerDays = ApiClient.moshi.decodeList<PrayerDay>(testJSON)
        Assert.assertEquals(2, prayerDays?.count())
    }

    @Test
    fun parsingHijriDate() {
        val prayerDays = ApiClient.moshi.decodeList<PrayerDay>(testJSON)
        val hijri = prayerDays!![0].hijri
        Assert.assertEquals("Jumada al-thani", hijri.monthName)
        Assert.assertEquals(28, hijri.day)
        Assert.assertEquals(6, hijri.month)
        Assert.assertEquals(1443, hijri.year)
    }

    @Test
    fun adhanTimes() {
        val prayerDays = ApiClient.moshi.decodeList<PrayerDay>(testJSON)
        val adhan = prayerDays!![0].adhan

        assertTime("2022-01-31T05:48:00-05:00", adhan.fajr)
        assertTime("2022-01-31T07:16:00-05:00", adhan.shuruq)
        assertTime("2022-01-31T12:33:00-05:00", adhan.dhuhr)
        assertTime("2022-01-31T15:20:00-05:00", adhan.asr)
        assertTime("2022-01-31T17:44:00-05:00", adhan.maghrib)
        assertTime("2022-01-31T19:05:00-05:00", adhan.isha)
    }

    @Test
    fun iqamahTimes() {
        val prayerDays = ApiClient.moshi.decodeList<PrayerDay>(testJSON)
        val iqamah = prayerDays!![0].iqamah

        assertTime("2022-01-31T06:15:00-05:00", iqamah.fajr)
        assertTime("2022-01-31T13:35:00-05:00", iqamah.dhuhr)
        assertTime("2022-01-31T15:30:00-05:00", iqamah.asr)
        assertTime("2022-01-31T17:54:00-05:00", iqamah.maghrib)
        assertTime("2022-01-31T19:30:00-05:00", iqamah.isha)
        Assert.assertNull(iqamah.taraweeh)
    }

    @Test
    fun newsDoesNotNeedEvents() {
        val adapter = ApiClient.moshi.adapter(News::class.java)
        val announcements = """{ "special": null, "featured": null, "posts": [] }"""

        Assert.assertNotNull(adapter.fromJson("""{ "announcements": $announcements }"""))
        Assert.assertNotNull(adapter.fromJson("""{ "announcements": $announcements, "events": [{ "id": 1 }] }"""))
    }

    @Test
    fun unknownCampusDoesNotStopTheScheduleFromLoadingOrCaching() {
        fun fridayPrayer(campus: String) = """{ "title": "Title", "shift_name": "1st Shift", "time": "11:30",
            "campus": "$campus", "speaker": "Speaker", "description": "", "image_url": "" }"""
        val fridays = listOf("atwater", "new-campus", "page").joinToString { fridayPrayer(it) }
        val adapter = ApiClient.moshi.adapter(PrayerSchedule::class.java)
        val expected = listOf(Campus.atwater, null, Campus.page)

        val schedule = adapter.fromJson("""{ "prayer_days": [], "friday_schedule": [$fridays] }""")!!
        Assert.assertEquals(expected, schedule.fridaySchedule.map { it.campus })

        val cached = adapter.fromJson(adapter.toJson(schedule))!!
        Assert.assertEquals(expected, cached.fridaySchedule.map { it.campus })
    }

    private fun assertTime(expected: String, actual: Date?) {
        Assert.assertEquals(OffsetDateTime.parse(expected).toInstant(), actual?.toInstant())
    }

    private val testJSON =
        """
            [
              {
                "date": "2022-01-31T00:00:00-05:00",
                "hijri": {
                  "month": "Jumada al-thani",
                  "day": 28,
                  "year": 1443,
                  "month_numeric": 6
                },
                "adhan": {
                  "fajr": "2022-01-31T05:48:00-05:00",
                  "shuruq": "2022-01-31T07:16:00-05:00",
                  "dhuhr": "2022-01-31T12:33:00-05:00",
                  "asr": "2022-01-31T15:20:00-05:00",
                  "maghrib": "2022-01-31T17:44:00-05:00",
                  "isha": "2022-01-31T19:05:00-05:00"
                },
                "iqamah": {
                  "fajr": "2022-01-31T06:15:00-05:00",
                  "dhuhr": "2022-01-31T13:35:00-05:00",
                  "asr": "2022-01-31T15:30:00-05:00",
                  "maghrib": "2022-01-31T17:54:00-05:00",
                  "isha": "2022-01-31T19:30:00-05:00",
                  "taraweeh": null
                }
              },
              {
                "date": "2022-02-01T00:00:00-05:00",
                "hijri": {
                  "month": "Jumada al-thani",
                  "day": 29,
                  "year": 1443,
                  "month_numeric": 6
                },
                "adhan": {
                  "fajr": "2022-02-01T05:48:00-05:00",
                  "shuruq": "2022-02-01T07:15:00-05:00",
                  "dhuhr": "2022-02-01T12:33:00-05:00",
                  "asr": "2022-02-01T15:21:00-05:00",
                  "maghrib": "2022-02-01T17:45:00-05:00",
                  "isha": "2022-02-01T19:06:00-05:00"
                },
                "iqamah": {
                  "fajr": "2022-02-01T06:15:00-05:00",
                  "dhuhr": "2022-02-01T13:35:00-05:00",
                  "asr": "2022-02-01T16:00:00-05:00",
                  "maghrib": "2022-02-01T17:55:00-05:00",
                  "isha": "2022-02-01T19:30:00-05:00",
                  "taraweeh": null
                }
              }]
        """
}