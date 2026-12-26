package com.madinaapps.iarmasjid.model

import java.time.Instant
import java.time.ZoneId
import java.util.Date

data class NotificationEvent(
    val prayer: Prayer,
    val adhan: Date,
    val iqamah: Date?,
    val widgetOnly: Boolean
) {
    companion object {
        private val MASJID_ZONE: ZoneId = ZoneId.of("America/New_York")
    }

    /**
     * Identifies this prayer on this day, so that refreshing the schedule updates the same alarm and
     * never takes over another prayer's.
     */
    fun requestCode(): Int {
        val day = adhan.toInstant().atZone(MASJID_ZONE).toLocalDate().toEpochDay().toInt()
        val slot = if (widgetOnly) Prayer.entries.size else prayer.ordinal
        return day * 10 + slot
    }

    fun notificationTime(): Instant {
        return if (widgetOnly) {
            adhan.toInstant()
        } else {
            adhan.toInstant().minusSeconds(60 * prayer.notificationOffset())
        }
    }

    fun shouldSchedule(enabledPrayers: List<Prayer>, hasWidgets: Boolean): Boolean {
        if (prayer == Prayer.SHURUQ) {
            return (widgetOnly && hasWidgets) || (!widgetOnly && enabledPrayers.contains(prayer))
        }

        return enabledPrayers.contains(prayer) || hasWidgets
    }
}