package com.madinaapps.iarmasjid.model.json

import androidx.annotation.Keep
import com.madinaapps.iarmasjid.utils.asMasjidDate
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.util.Date

@Keep
@JsonClass(generateAdapter = true)
data class PrayerSchedule(
    @Json(name = "prayer_days")
    val prayerDays: List<PrayerDay>,

    @Json(name = "friday_schedule")
    val fridaySchedule: List<FridayPrayer>,

    @Json(name = "cache_timestamp")
    var cacheTimestamp: Long?
 ) {
    fun validDays(now: Date = Date()): List<PrayerDay> {
        val today = now.asMasjidDate()
        return prayerDays.filter { it.date.asMasjidDate() >= today }
    }

    fun isValidCache(): Boolean {
        val cacheTime = cacheTimestamp ?: return false
        return Date().time - cacheTime < (5 * 60 * 1000)
    }
}