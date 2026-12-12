package com.example.pulse

import com.example.pulse.workout.HrZones
import com.example.pulse.workout.RecordedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HrZonesTest {

    @Test
    fun maxHrFormula() {
        assertEquals(185, HrZones.maxHrForAge(30))
        assertEquals(206, HrZones.maxHrForAge(0))
    }

    @Test
    fun fiveZonesFromAge() {
        val zones = HrZones.fromAge(30)
        assertEquals(5, zones.size)
        assertEquals(93, zones[0].minBpm)
        assertEquals(111, zones[0].maxBpm)
        assertEquals(185, zones[4].maxBpm)
        assertEquals("Восстановительная", zones[0].name)
        assertEquals("Максимальная", zones[4].name)
    }

    @Test
    fun manualRoundTrip() {
        val zones = HrZones.fromAge(30)
        val encoded = HrZones.encodeManual(zones)
        assertEquals(zones, HrZones.parseManual(encoded))
    }

    @Test
    fun manualInvalidReturnsNull() {
        assertNull(HrZones.parseManual(null))
        assertNull(HrZones.parseManual(""))
        assertNull(HrZones.parseManual("1,2,3"))
    }

    @Test
    fun zoneNumberForHr() {
        val zones = HrZones.fromAge(30)
        assertEquals(1, HrZones.zoneNumberFor(100, zones))
        assertEquals(2, HrZones.zoneNumberFor(120, zones))
        assertEquals(5, HrZones.zoneNumberFor(200, zones))
        assertNull(HrZones.zoneNumberFor(50, zones))
    }

    @Test
    fun zoneTimesAccumulatesPerSample() {
        val zones = HrZones.fromAge(30)
        val samples = listOf(
            sample(0, 100), sample(1000, 100), sample(2000, 100),
            sample(3000, 120), sample(4000, 120)
        )
        val times = HrZones.zoneTimes(samples, zones, 1000)
        assertEquals(3L, times[0].seconds)
        assertEquals(2L, times[1].seconds)
        assertEquals(0L, times[2].seconds)
    }

    @Test
    fun zoneTimesUsesActualDeltasAndSkipsNullHr() {
        val zones = HrZones.fromAge(30)
        val samples = listOf(
            sample(0, 100),
            RecordedSample(1000, null, null, null, null),
            sample(2000, 120),
            sample(6000, 100)
        )
        val times = HrZones.zoneTimes(samples, zones, 1000)
        assertEquals(2L, times[0].seconds)
        assertEquals(4L, times[1].seconds)
    }

    @Test
    fun manualRejectsInvalidBounds() {
        assertNull(HrZones.parseManual("100,90,110,120,130,140,150,160,170,180"))
        assertNull(HrZones.parseManual("90,100,80,120,130,140,150,160,170,180"))
        assertNull(HrZones.parseManual("20,100,110,120,130,140,150,160,170,180"))
        assertNull(HrZones.parseManual("90,100,110,120,130,140,150,160,170,240"))
    }

    @Test
    fun manualRejectsNonNumericTokens() {
        assertNull(HrZones.parseManual("90,100,110,120,130,140,150,160,170,abc"))
        assertNull(HrZones.parseManual("90,100,110,120,130,140,150,160,170,180,190"))
    }

    @Test
    fun zoneTimesEmptyWithoutZones() {
        assertEquals(emptyList<Any>(), HrZones.zoneTimes(listOf(sample(0, 100)), emptyList(), 1000))
    }

    private fun sample(elapsedMs: Long, hr: Int) = RecordedSample(
        elapsedMs = elapsedMs,
        hr = hr,
        latitude = null,
        longitude = null,
        speedKmh = null
    )
}