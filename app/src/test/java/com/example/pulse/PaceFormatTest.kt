package com.example.pulse

import com.example.pulse.workout.PaceFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class PaceFormatTest {

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("5:30", PaceFormat.format(330))
        assertEquals("0:45", PaceFormat.format(45))
        assertEquals("10:00", PaceFormat.format(600))
    }

    @Test
    fun parsesMinutesAndSeconds() {
        assertEquals(330, PaceFormat.parse("5:30"))
        assertEquals(45, PaceFormat.parse("0:45"))
        assertEquals(600, PaceFormat.parse("10:00"))
        assertEquals(330, PaceFormat.parse(" 5:30 "))
    }

    @Test
    fun rejectsImpossibleGoalRanges() {
        assertFalse(PaceFormat.isValidGoalRange(0, 0))
        assertFalse(PaceFormat.isValidGoalRange(300, PaceFormat.MAX_GOAL_SEC_PER_KM + 1))
        assertFalse(PaceFormat.isValidGoalRange(360, 300))
        assertTrue(PaceFormat.isValidGoalRange(300, 360))
    }

    @Test
    fun rejectsInvalidInput() {
        assertNull(PaceFormat.parse("5"))
        assertNull(PaceFormat.parse("5:75"))
        assertNull(PaceFormat.parse("abc"))
        assertNull(PaceFormat.parse(""))
        assertNull(PaceFormat.parse("-1:30"))
    }

    @Test
    fun paceAlwaysInMinPerKm() {
        assertEquals("5:30", PaceFormat.paceValue(330))
        assertEquals("—", PaceFormat.paceValue(null))
        assertEquals("5:30 мин/км", PaceFormat.paceText(330))
        assertEquals("—", PaceFormat.paceText(null))
    }

    @Test
    fun speedAlwaysInKmh() {
        assertEquals("10,9", PaceFormat.speedValue(10.9f))
        assertEquals("0,0", PaceFormat.speedValue(0f))
        assertEquals("—", PaceFormat.speedValue(null))
        assertEquals("10,9 км/ч", PaceFormat.speedText(10.9f))
        assertEquals("—", PaceFormat.speedText(null))
    }

    @Test
    fun negativeValuesAreClampedToZero() {
        assertEquals("0:00", PaceFormat.format(-90))
        assertEquals("0 00", PaceFormat.spoken(-90))
    }

    @Test
    fun decimalSeparatorIsLocaleIndependent() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("5,6", PaceFormat.decimal(5.6, 1))
        assertEquals("6,81", PaceFormat.decimal(6.81, 2))
        assertEquals("5,6", PaceFormat.decimal(5.6f, 1))
        Locale.setDefault(Locale.US)
    }
}