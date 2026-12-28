package com.madinaapps.iarmasjid

import android.text.format.DateFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.madinaapps.iarmasjid.utils.formatToTime
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat

// Runs on a device because formatToTime uses Android's DateFormat, which is only a stub in JVM unit tests.
@RunWith(AndroidJUnit4::class)
class DateUtilsTest {

    @Test
    fun formatToTimeTest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Adhan time for 'asr for February 1st, 2022 is 3:21 PM
        val correctAdhanDateTimeString = "2022-02-01T15:21:00-05:00"
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssX")
        val date = formatter.parse(correctAdhanDateTimeString) // This should say:  Feb 01 15:21:00 EST 2022

        val expected = if (DateFormat.is24HourFormat(context)) "15:21" else "3:21 PM"
        // Newer Android versions may put a narrow no-break space before AM/PM
        Assert.assertEquals(expected, date!!.formatToTime(context).replace('\u202F', ' '))
    }
}
