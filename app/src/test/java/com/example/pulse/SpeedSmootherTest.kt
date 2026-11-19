package com.example.pulse

import com.example.pulse.location.SpeedSmoother
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedSmootherTest {

    @Test
    fun instantPassThrough() {
        val smoother = SpeedSmoother { 0 }
        assertEquals(10f, smoother.offer(1000, 10f), 0.001f)
        assertEquals(12f, smoother.offer(2000, 12f), 0.001f)
    }

    @Test
    fun averagesOverWindow() {
        val smoother = SpeedSmoother { 10 }
        smoother.offer(0, 10f)
        smoother.offer(5000, 12f)
        assertEquals(12f, smoother.offer(10_000, 14f), 0.001f)
    }

    @Test
    fun prunesSamplesOlderThanWindow() {
        val smoother = SpeedSmoother { 10 }
        smoother.offer(0, 10f)
        assertEquals(14f, smoother.offer(11_000, 14f), 0.001f)
        assertEquals(12f, smoother.offer(12_000, 10f), 0.001f)
    }

    @Test
    fun resetClearsHistory() {
        val smoother = SpeedSmoother { 10 }
        smoother.offer(0, 10f)
        smoother.reset()
        assertEquals(14f, smoother.offer(1000, 14f), 0.001f)
    }

    @Test
    fun switchingToInstantClearsHistory() {
        var window = 10
        val smoother = SpeedSmoother { window }
        smoother.offer(0, 10f)
        window = 0
        assertEquals(14f, smoother.offer(1000, 14f), 0.001f)
        window = 10
        assertEquals(10f, smoother.offer(2000, 10f), 0.001f)
    }

    @Test
    fun dampsGpsSpike() {
        val smoother = SpeedSmoother { 10 }
        smoother.offer(0, 12f)
        smoother.offer(1000, 12f)
        val smoothed = smoother.offer(2000, 30f)
        assertEquals(18f, smoothed, 0.001f)
    }
}