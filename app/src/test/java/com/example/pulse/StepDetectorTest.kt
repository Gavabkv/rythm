package com.example.pulse

import com.example.pulse.cadence.StepDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class StepDetectorTest {

    private fun feedSine(
        detector: StepDetector,
        freqHz: Double,
        amplitude: Float,
        durationMs: Long,
        samplePeriodMs: Long = 20L
    ): Int {
        var steps = 0
        val start = 1_000_000L
        var t = start
        while (t < start + durationMs) {
            val seconds = (t - start) / 1000.0
            val magnitude = (9.81 + amplitude * sin(2 * PI * freqHz * seconds)).toFloat()
            if (detector.onSample(t, magnitude, 0f, 0f)) steps++
            t += samplePeriodMs
        }
        return steps
    }

    @Test
    fun stationaryProducesNoSteps() {
        val detector = StepDetector()
        var steps = 0
        for (i in 0 until 500) {
            val noise = (i % 3) * 0.01f
            if (detector.onSample(1_000_000L + i * 20L, 9.81f + noise, 0f, 0f)) steps++
        }
        assertEquals(0, steps)
    }

    @Test
    fun detectsWalkingFrequency() {
        val detector = StepDetector()
        val steps = feedSine(detector, freqHz = 2.5, amplitude = 3f, durationMs = 10_000L)
        assertTrue("expected ~25 steps, got $steps", steps in 20..28)
    }

    @Test
    fun refractoryPeriodLimitsStepRate() {
        val detector = StepDetector()
        val steps = feedSine(detector, freqHz = 10.0, amplitude = 3f, durationMs = 5_000L)
        assertTrue("expected at most 4 steps/s, got $steps in 5s", steps in 12..20)
    }
}