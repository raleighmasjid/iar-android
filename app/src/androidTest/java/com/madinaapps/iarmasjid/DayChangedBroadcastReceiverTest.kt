package com.madinaapps.iarmasjid

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.madinaapps.iarmasjid.utils.DayChangedBroadcastReceiver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.Date
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class DayChangedBroadcastReceiverTest {
    private val phoneZone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(phoneZone)

    @Test
    fun dayChangesAtMidnightAtTheMasjid() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        var now = Instant.parse("2026-12-27T04:59:00Z") // 11:59 PM in Raleigh
        var changes = 0
        val receiver = object : DayChangedBroadcastReceiver({ Date.from(now) }) {
            override fun onDayChanged() { changes++ }
        }
        fun tickAt(time: String) {
            now = Instant.parse(time)
            receiver.onReceive(InstrumentationRegistry.getInstrumentation().targetContext, Intent(Intent.ACTION_TIME_TICK))
        }

        tickAt("2026-12-27T04:59:59Z")
        assertEquals(0, changes)
        tickAt("2026-12-27T05:00:00Z")
        assertEquals(1, changes)
        tickAt("2026-12-27T08:00:00Z") // Midnight on the phone
        assertEquals(1, changes)
    }
}
