package com.example.pulse

import com.example.pulse.workout.ElevationAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElevationTest {

    private fun statsOf(vararg altitudes: Float?) = ElevationAccumulator().apply {
        altitudes.forEach { add(it) }
    }.stats()

    @Test
    fun climbAccumulatesGain() {
        val stats = statsOf(100f, 105f, 112f, 118f, 125f)!!
        assertEquals(25.0, stats.gainM, 1e-9)
        assertEquals(0.0, stats.lossM, 1e-9)
    }

    @Test
    fun descentAccumulatesLoss() {
        val stats = statsOf(200f, 195f, 190f, 183f)!!
        assertEquals(0.0, stats.gainM, 1e-9)
        assertEquals(17.0, stats.lossM, 1e-9)
    }

    @Test
    fun uphillAndDownhillCountedSeparately() {
        val stats = statsOf(100f, 110f, 120f, 115f, 105f)!!
        assertEquals(20.0, stats.gainM, 1e-9)
        assertEquals(15.0, stats.lossM, 1e-9)
    }

    @Test
    fun smallNoiseIsIgnored() {
        val stats = statsOf(100f, 101.5f, 99f, 102f, 100.5f, 101f)!!
        assertEquals(0.0, stats.gainM, 1e-9)
        assertEquals(0.0, stats.lossM, 1e-9)
    }

    @Test
    fun largeGpsJumpIsNotCounted() {
        val stats = statsOf(100f, 210f, 108f)!!
        assertEquals(0.0, stats.gainM, 1e-9)
        assertEquals(0.0, stats.lossM, 1e-9)
    }

    @Test
    fun missingAltitudesAreSkipped() {
        val stats = statsOf(null, 100f, null, 110f, null)!!
        assertEquals(10.0, stats.gainM, 1e-9)
        assertEquals(0.0, stats.lossM, 1e-9)
        assertNull(statsOf(null, null))
    }

    @Test
    fun singleSampleHasNoElevationChange() {
        val stats = statsOf(150f)!!
        assertEquals(0.0, stats.gainM, 1e-9)
        assertEquals(0.0, stats.lossM, 1e-9)
    }
}
