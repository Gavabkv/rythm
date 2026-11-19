package com.example.pulse

import com.example.pulse.cadence.CadenceSmoother
import org.junit.Assert.assertEquals
import org.junit.Test

class CadenceSmootherTest {

    @Test
    fun instantPassThrough() {
        val smoother = CadenceSmoother { 0 }
        assertEquals(170, smoother.offer(1000, 170))
        assertEquals(180, smoother.offer(2000, 180))
    }

    @Test
    fun averagesOverWindow() {
        val smoother = CadenceSmoother { 10 }
        smoother.offer(0, 100)
        smoother.offer(5000, 150)
        assertEquals(150, smoother.offer(10_000, 200))
    }

    @Test
    fun prunesSamplesOlderThanWindow() {
        val smoother = CadenceSmoother { 10 }
        smoother.offer(0, 100)
        assertEquals(200, smoother.offer(11_000, 200))
        assertEquals(150, smoother.offer(12_000, 100))
    }

    @Test
    fun resetClearsHistory() {
        val smoother = CadenceSmoother { 10 }
        smoother.offer(0, 100)
        smoother.reset()
        assertEquals(200, smoother.offer(1000, 200))
    }

    @Test
    fun switchingToInstantClearsHistory() {
        var window = 10
        val smoother = CadenceSmoother { window }
        smoother.offer(0, 100)
        window = 0
        assertEquals(200, smoother.offer(1000, 200))
        window = 10
        assertEquals(100, smoother.offer(2000, 100))
    }
}