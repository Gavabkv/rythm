package com.example.pulse.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class RecordedDistanceTest {

    private fun north(latitude: Double, meters: Double): Double =
        latitude + meters / (6_371_000.0 * PI / 180.0)

    private fun sample(
        elapsedMs: Long,
        latitude: Double?,
        longitude: Double?
    ) = RecordedSample(elapsedMs, null, latitude, longitude, null, timestampMs = elapsedMs)

    @Test
    fun missingCoordinatesOpenNewSegment() {
        val distance = RecordedDistance()
        var total = 0.0
        val samples = listOf(
            sample(0, 55.7, 37.6),
            sample(1_000, north(55.7, 10.0), 37.6),
            sample(2_000, null, null),
            sample(3_000, null, null),
            // После глушения приёмник вернулся в другом месте: путь через
            // разрыв не начисляется.
            sample(20_000, north(55.7, 1_000.0), 37.6),
            sample(21_000, north(55.7, 1_010.0), 37.6)
        )
        for (s in samples) {
            total += distance.delta(s, s.timestampMs!!) ?: 0.0
        }
        assertEquals(20.0, total, 1e-6)
    }

    @Test
    fun withoutGpsReturnsNull() {
        val distance = RecordedDistance()
        val result = distance.delta(sample(0, null, null), 0)
        assertNull(result)
    }
}
