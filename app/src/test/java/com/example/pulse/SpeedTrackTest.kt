package com.example.pulse

import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.speedTrackPalette
import com.example.pulse.workout.speedTrackSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTrackTest {

    private fun sample(i: Int, speed: Float?, lat: Double? = 55.7 + i * 0.0001) =
        RecordedSample(i * 1000L, null, lat, if (lat == null) null else 37.6, speed)

    @Test
    fun needsAtLeastTwoFixes() {
        assertTrue(speedTrackSegments(emptyList(), 0).segments.isEmpty())
        val single = speedTrackSegments(listOf(sample(0, 10f)), 0)
        assertTrue(single.segments.isEmpty())
        assertNull(single.minSpeedKmh)
        assertNull(single.maxSpeedKmh)
    }

    @Test
    fun colorChangesAtBinBoundaryAndSegmentsSharePoint() {
        val samples = listOf(sample(0, 5f), sample(1, 5f), sample(2, 15f), sample(3, 15f))
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(2, track.segments.size)
        val slow = track.segments[0]
        val fast = track.segments[1]
        assertEquals(3, slow.points.size)
        assertEquals(2, fast.points.size)
        assertEquals(slow.points.last(), fast.points.first())
        assertEquals(speedTrackPalette().first(), slow.colorArgb)
        assertEquals(speedTrackPalette().last(), fast.colorArgb)
        assertEquals(5f, track.minSpeedKmh!!, 1e-4f)
        assertEquals(15f, track.maxSpeedKmh!!, 1e-4f)
    }

    @Test
    fun uniformSpeedGivesSingleMidPaletteColor() {
        val samples = (0..3).map { sample(it, 10f) }
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(1, track.segments.size)
        assertEquals(4, track.segments.single().points.size)
        assertEquals(speedTrackPalette()[speedTrackPalette().size / 2], track.segments.single().colorArgb)
        assertNull(track.minSpeedKmh)
        assertNull(track.maxSpeedKmh)
    }

    @Test
    fun withoutSpeedsUsesFallbackColorAndAlpha() {
        val samples = listOf(sample(0, null), sample(1, null), sample(2, null))
        val track = speedTrackSegments(samples, fallbackColorArgb = 0xFF123456.toInt(), alpha = 128)
        assertEquals(1, track.segments.size)
        assertEquals(3, track.segments.single().points.size)
        assertEquals(0x80123456.toInt(), track.segments.single().colorArgb)
        assertNull(track.minSpeedKmh)
    }

    @Test
    fun nullSpeedKeepsColorOfPreviousFix() {
        val samples = listOf(sample(0, 5f), sample(1, null), sample(2, 30f))
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertNotNull(track.minSpeedKmh)
        assertEquals(1, track.segments.size)
        val points = track.segments.single().points
        assertEquals(3, points.size)
        assertEquals(samples[2].latitude!!, points.last().latitude, 1e-12)
    }

    @Test
    fun breaksTrackAtMissingCoordinates() {
        val samples = listOf(
            sample(0, 10f), sample(1, 10f),
            sample(2, 10f, lat = null),
            sample(3, 10f), sample(4, 10f)
        )
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(2, track.segments.size)
        assertEquals(2, track.segments[0].points.size)
        assertEquals(2, track.segments[1].points.size)
    }

    @Test
    fun nanSpeedDoesNotCrashAndFallsBackToKnownColor() {
        val samples = listOf(
            sample(0, 5f), sample(1, Float.NaN),
            sample(2, Float.POSITIVE_INFINITY), sample(3, 15f)
        )
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(1, track.segments.size)
    }

    @Test
    fun wallClockPauseBreaksTrack() {
        val samples = listOf(
            RecordedSample(0, null, 55.7, 37.6, 10f, timestampMs = 0),
            RecordedSample(1000, null, 55.7001, 37.6, 10f, timestampMs = 1000),
            RecordedSample(2000, null, 55.7002, 37.6, 10f, timestampMs = 301_000),
            RecordedSample(3000, null, 55.7003, 37.6, 10f, timestampMs = 302_000)
        )
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(2, track.segments.size)
    }

    @Test
    fun breaksTrackAtLongPause() {
        val samples = listOf(
            sample(0, 10f), sample(1, 10f),
            RecordedSample(20_000L, null, 55.701, 37.6, 10f),
            RecordedSample(21_000L, null, 55.7011, 37.6, 10f)
        )
        val track = speedTrackSegments(samples, fallbackColorArgb = 0)
        assertEquals(2, track.segments.size)
        assertEquals(2, track.segments[0].points.size)
        assertEquals(2, track.segments[1].points.size)
    }
}
