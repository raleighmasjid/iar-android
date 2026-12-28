package com.madinaapps.iarmasjid.utils

import android.content.Context
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Prayer times and days follow the masjid, wherever the phone is. */
private val MASJID_ZONE: ZoneId = ZoneId.of("America/New_York")

class Utils {
    companion object {
        private fun dayFormatter(): SimpleDateFormat {
            val timeFormatter = SimpleDateFormat("E, MMM d, y", Locale.getDefault())
            timeFormatter.timeZone = TimeZone.getTimeZone(MASJID_ZONE)
            return timeFormatter
        }

        val dayFormatter = dayFormatter()

        fun formatDuration(durationMS: Long): String {
            val duration = durationMS / 1000
            val totalMinutes = duration / 60
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            val seconds = duration % 60

            val outputComponents = mutableListOf<String>()
            if (hours > 0) {
                outputComponents.add("$hours hr")
            }
            if (minutes > 0) {
                outputComponents.add("$minutes min")
            }
            if (hours == 0L) {
                outputComponents.add("$seconds sec")
            }
            return outputComponents.joinToString(separator = ", ")
        }
    }
}

fun Date.isToday(): Boolean {
    return this.isSameDay(Date())
}

fun Date.isSameDay(comparison: Date): Boolean {
    return this.asMasjidDate() == comparison.asMasjidDate()
}

fun Date.asMasjidDate(): LocalDate {
    return this.toInstant().atZone(MASJID_ZONE).toLocalDate()
}

fun Date.formatToTime(context: Context): String {
    val formatter = android.text.format.DateFormat.getTimeFormat(context)
    formatter.timeZone = TimeZone.getTimeZone(MASJID_ZONE)
    return formatter.format(this)
}

fun Date.formatToDay(): String {
    return Utils.dayFormatter.format(this)
}
