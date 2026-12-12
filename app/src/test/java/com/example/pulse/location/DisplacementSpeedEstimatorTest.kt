package com.example.pulse.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplacementSpeedEstimatorTest {

    private class Harness(private val accuracy: Float, private val doppler: Float?) {
        val estimator = DisplacementSpeedEstimator()
        private var anchorT = 0
        private var anchorPos = 0.0
        private var haveAnchor = false
        var emitted = 0f
            private set
        var distance = 0.0
            private set

        fun fix(t: Int, pos: Double, dopplerOverride: Float? = doppler) {
            distance += emitted.toDouble()
            if (!haveAnchor) {
                anchorT = t
                anchorPos = pos
                haveAnchor = true
                val d = dopplerOverride
                if (d != null && d > 0f) {
                    estimator.seed(d)
                    emitted = d
                }
                return
            }
            val dt = (t - anchorT).toFloat()
            val disp = (pos - anchorPos).toFloat()
            val fix = estimator.estimate(dt, disp, accuracy, dopplerOverride)
            if (fix.resetAnchor) {
                anchorT = t
                anchorPos = pos
            }
            emitted = fix.speedMps
        }
    }

    @Test
    fun steadyRunIgnoresBiasedDoppler() {
        // Doppler занижен на 15%, но дистанция должна считаться по смещению.
        val h = Harness(accuracy = 5f, doppler = 1.45f)
        var pos = 0.0
        for (t in 1..600) {
            pos += 1.7
            h.fix(t, pos)
        }
        assertTrue("distance=${h.distance}", h.distance in 990.0..1050.0)
    }

    @Test
    fun steadyRunWithoutDoppler() {
        val h = Harness(accuracy = 5f, doppler = null)
        var pos = 0.0
        for (t in 1..600) {
            pos += 1.7
            h.fix(t, pos)
        }
        assertTrue("distance=${h.distance}", h.distance in 990.0..1050.0)
    }

    @Test
    fun poorAccuracyStillTracks() {
        val h = Harness(accuracy = 10f, doppler = null)
        var pos = 0.0
        for (t in 1..600) {
            pos += 1.7
            h.fix(t, pos)
        }
        assertTrue("distance=${h.distance}", h.distance in 940.0..1100.0)
    }

    @Test
    fun stationaryDecaysToZero() {
        val h = Harness(accuracy = 5f, doppler = 0f)
        var pos = 0.0
        for (t in 1..10) {
            pos += 1.7
            h.fix(t, pos, dopplerOverride = 1.7f)
        }
        val beforeStop = h.distance
        for (t in 11..70) {
            h.fix(t, pos, dopplerOverride = 0f)
        }
        assertEquals(0f, h.emitted, 0.001f)
        assertTrue("phantom=${h.distance - beforeStop}", h.distance - beforeStop < 15.0)
    }

    @Test
    fun stationaryWithoutDopplerDecaysToZero() {
        val h = Harness(accuracy = 5f, doppler = null)
        var pos = 0.0
        for (t in 1..10) {
            pos += 1.7
            h.fix(t, pos)
        }
        for (t in 11..70) {
            h.fix(t, pos)
        }
        assertEquals(0f, h.emitted, 0.001f)
    }

    @Test
    fun longBaselineYieldsAverageSpeed() {
        val est = DisplacementSpeedEstimator()
        val fix = est.estimate(dtSec = 70f, distanceM = 120f, accuracyM = 5f, dopplerMps = null)
        assertTrue(fix.resetAnchor)
        assertEquals(120f / 70f, fix.speedMps, 0.01f)
    }

    @Test
    fun longBaselineWithoutDisplacementIsStationary() {
        val est = DisplacementSpeedEstimator()
        val fix = est.estimate(dtSec = 70f, distanceM = 2f, accuracyM = 5f, dopplerMps = null)
        assertTrue(fix.resetAnchor)
        assertEquals(0f, fix.speedMps, 0.001f)
    }

    @Test
    fun holdsLastSpeedBetweenBaselines() {
        val est = DisplacementSpeedEstimator()
        val first = est.estimate(dtSec = 3f, distanceM = 5.1f, accuracyM = 5f, dopplerMps = null)
        assertTrue(first.resetAnchor)
        assertEquals(1.7f, first.speedMps, 0.01f)
        val held = est.estimate(dtSec = 1f, distanceM = 1.7f, accuracyM = 5f, dopplerMps = null)
        assertTrue(!held.resetAnchor)
        assertEquals(1.7f, held.speedMps, 0.01f)
    }

    @Test
    fun nonFiniteInputsHoldLastSpeedInsteadOfPoisoning() {
        val est = DisplacementSpeedEstimator()
        est.seed(2f)
        // NaN-сид не должен отравить удерживаемую скорость.
        est.seed(Float.NaN)
        val afterBadSeed = est.estimate(dtSec = 1f, distanceM = 0f, accuracyM = 5f, dopplerMps = null)
        assertEquals(0f, afterBadSeed.speedMps, 0.001f)

        est.seed(2f)
        val nanDt = est.estimate(dtSec = Float.NaN, distanceM = 5f, accuracyM = 5f, dopplerMps = null)
        assertEquals(2f, nanDt.speedMps, 0.001f)
        assertTrue(!nanDt.resetAnchor)
        val nanDist = est.estimate(dtSec = 1f, distanceM = Float.NaN, accuracyM = 5f, dopplerMps = null)
        assertEquals(2f, nanDist.speedMps, 0.001f)
        val negDt = est.estimate(dtSec = -1f, distanceM = 5f, accuracyM = Float.NaN, dopplerMps = Float.NaN)
        assertEquals(2f, negDt.speedMps, 0.001f)
        val zeroDt = est.estimate(dtSec = 0f, distanceM = 5f, accuracyM = 5f, dopplerMps = null)
        assertEquals(2f, zeroDt.speedMps, 0.001f)
    }

    @Test
    fun speedIsCappedAtPlausibleMaximum() {
        val est = DisplacementSpeedEstimator()
        val fix = est.estimate(dtSec = 1f, distanceM = 200f, accuracyM = 5f, dopplerMps = null)
        assertEquals(50f, fix.speedMps, 0.001f)
    }
}