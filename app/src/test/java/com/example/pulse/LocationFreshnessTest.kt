package com.example.pulse

import com.example.pulse.location.LocationFix
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFreshnessTest {
    @Test
    fun acceptsOnlyRecentCoordinates() {
        val fix = LocationFix(55.7, 37.6, 10000)
        assertTrue(fix.isFresh(10000))
        assertTrue(fix.isFresh(15000))
        assertFalse(fix.isFresh(15001))
    }

    @Test
    fun rejectsCoordinatesFromFutureOrWithoutCaptureTime() {
        assertFalse(LocationFix(55.7, 37.6, 10000).isFresh(9999))
        assertFalse(LocationFix(55.7, 37.6).isFresh(10000))
    }
}
