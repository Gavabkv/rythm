package com.example.pulse

import com.example.pulse.workout.durationText
import com.example.pulse.workout.durationTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationFormatTest {

    @Test
    fun underAnHourShowsMinutes() {
        assertEquals("59 мин", durationText(59 * 60_000L + 30_000L))
        assertEquals(59.toString() to "мин", durationTile(59 * 60_000L + 30_000L))
        assertEquals("0 мин", durationText(0L))
    }

    @Test
    fun upToADayShowsHoursMinutesSeconds() {
        val ms = (2 * 3600 + 3 * 60 + 4) * 1000L
        assertEquals("2:03:04", durationText(ms))
        assertEquals("2:03:04" to null, durationTile(ms))
        assertEquals("1:00:00", durationText(60 * 60_000L))
        assertEquals("24:10:15", durationText((24 * 3600 + 10 * 60 + 15) * 1000L))
    }

    @Test
    fun negativeInputIsClampedToZero() {
        assertEquals("0 мин", durationText(-5000))
    }

    @Test
    fun overADayDropsSeconds() {
        val ms = (25 * 3600 + 30 * 60 + 15) * 1000L
        assertEquals("25:30", durationText(ms))
        assertEquals("25:30" to null, durationTile(ms))
        assertNull(durationTile(ms).second)
    }
}
