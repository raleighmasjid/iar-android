package com.madinaapps.iarmasjid.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import java.util.Date

/**
 * Reports when the day changes at the masjid. Android's own signal for a new day follows the
 * phone's time zone, so this checks the date every minute instead.
 */
abstract class DayChangedBroadcastReceiver(private val now: () -> Date = { Date() }) : BroadcastReceiver() {

    companion object {
        fun getIntentFilter() = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
        }
    }

    private var today = now().asMasjidDate()

    override fun onReceive(context: Context, intent: Intent) {
        val date = now().asMasjidDate()
        if (date != today) {
            today = date
            onDayChanged()
        }
    }

    abstract fun onDayChanged()
}
