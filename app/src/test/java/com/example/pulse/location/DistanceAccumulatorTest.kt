package com.example.pulse.location

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI

class DistanceAccumulatorTest {

    /** Широта, смещённая на [meters] на север. */
    private fun north(latitude: Double, meters: Double): Double =
        latitude + meters / (6_371_000.0 * PI / 180.0)

    @Test
    fun straightLineSumsDisplacements() {
        val acc = DistanceAccumulator()
        var lat = 55.7
        acc.onFix(lat, 37.6, null, 0)
        for (i in 1..10) {
            lat = north(lat, 5.0)
            acc.onFix(lat, 37.6, null, i * 1000L)
        }
        assertEquals(50.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun repeatedFixOfSamePointIsNotCountedTwice() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, 3f, 0)
        assertEquals(0.0, acc.onFix(55.7, 37.6, 3f, 1000), 1e-9)
        assertEquals(0.0, acc.onFix(55.7, 37.6, 3f, 2000), 1e-9)
        acc.onFix(north(55.7, 10.0), 37.6, 3f, 3000)
        assertEquals(10.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun stationaryJitterStaysBelowGate() {
        val acc = DistanceAccumulator()
        // Приёмник с точностью 8 м: порог 4 м, а дрожание координат — около 2.5 м.
        acc.onFix(55.7, 37.6, 8f, 0)
        for (i in 1..120) {
            val dLat = if (i % 2 == 0) 0.00001 else -0.00001
            acc.onFix(55.7 + dLat, 37.6 + dLat, 8f, i * 1000L)
        }
        assertEquals(0.0, acc.totalMeters, 1e-9)
    }

    @Test
    fun slowDriftOnTheSpotIsNotDistance() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        // 4 м за 30 с — это 0.13 м/с, дрейф приёмника, а не бег.
        acc.onFix(north(55.7, 4.0), 37.6, null, 30_000)
        assertEquals(0.0, acc.totalMeters, 1e-9)
        // Якорь перенесён, поэтому дальше считаются только реальные метры.
        acc.onFix(north(55.7, 14.0), 37.6, null, 32_000)
        assertEquals(10.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun improbableJumpIsRejected() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        // 100 м за секунду — сбой приёмника.
        assertEquals(0.0, acc.onFix(north(55.7, 100.0), 37.6, null, 1000), 1e-9)
        assertEquals(0.0, acc.totalMeters, 1e-9)
        // Выброс не должен становиться вечным якорем: дальнейшее движение считается.
        acc.onFix(north(55.7, 105.0), 37.6, null, 2000)
        assertEquals(5.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun longGapIsNotCountedAsDistance() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        acc.onFix(north(55.7, 30.0), 37.6, null, 5000)
        // 20 с тишины: где был человек — неизвестно, прямую не считаем.
        assertEquals(0.0, acc.onFix(north(55.7, 500.0), 37.6, null, 25_000), 1e-9)
        assertEquals(30.0, acc.totalMeters, 1e-6)
        acc.onFix(north(55.7, 510.0), 37.6, null, 27_000)
        assertEquals(40.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun poorAccuracyStartsNewSegment() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, 3f, 0)
        assertEquals(0.0, acc.onFix(north(55.7, 200.0), 37.6, 80f, 20_000), 1e-9)
        assertEquals(0.0, acc.totalMeters, 1e-9)
        assertEquals(0.0, acc.onFix(north(55.7, 205.0), 37.6, 3f, 21_000), 1e-9)
        acc.onFix(north(55.7, 215.0), 37.6, 3f, 23_000)
        assertEquals(10.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun veryPoorAccuracyIsIgnored() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, 80f, 0)
        assertEquals(0.0, acc.onFix(north(55.7, 20.0), 37.6, 80f, 5000), 1e-9)
        assertEquals(0.0, acc.totalMeters, 1e-9)
    }

    @Test
    fun poorAccuracyRaisesTheGate() {
        val acc = DistanceAccumulator()
        // Точность 8 м: порог 4 м, шаг 3 м — шум.
        acc.onFix(55.7, 37.6, 8f, 0)
        assertEquals(0.0, acc.onFix(north(55.7, 3.0), 37.6, 8f, 1000), 1e-9)
        // А 6 м от якоря уже уверенное движение.
        acc.onFix(north(55.7, 6.0), 37.6, 8f, 2000)
        assertEquals(6.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun markBreakSkipsPauseGap() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        acc.onFix(north(55.7, 50.0), 37.6, null, 5000)
        // Пауза: за это время человек ушёл на 200 м, но это не путь тренировки.
        acc.markBreak()
        acc.onFix(north(55.7, 250.0), 37.6, null, 65_000)
        assertEquals(50.0, acc.totalMeters, 1e-6)
        acc.onFix(north(55.7, 300.0), 37.6, null, 70_000)
        assertEquals(100.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun resetClearsTotal() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        acc.onFix(north(55.7, 30.0), 37.6, null, 5000)
        assertEquals(30.0, acc.totalMeters, 1e-6)
        acc.reset()
        assertEquals(0.0, acc.totalMeters, 1e-9)
        acc.onFix(north(55.7, 100.0), 37.6, null, 60_000)
        assertEquals(0.0, acc.totalMeters, 1e-9)
        acc.onFix(north(55.7, 110.0), 37.6, null, 62_000)
        assertEquals(10.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun outOfRangeAndNonFiniteCoordinatesAreIgnored() {
        val acc = DistanceAccumulator()
        acc.onFix(55.7, 37.6, null, 0)
        assertEquals(0.0, acc.onFix(999.0, 37.6, null, 1000), 1e-9)
        assertEquals(0.0, acc.onFix(55.7, Double.NaN, null, 2000), 1e-9)
        assertEquals(0.0, acc.onFix(Double.POSITIVE_INFINITY, 37.6, null, 3000), 1e-9)
        // Якорь остался на месте: следующее валидное смещение считается от него.
        assertEquals(10.0, acc.onFix(north(55.7, 10.0), 37.6, null, 4000), 1e-6)
        assertEquals(10.0, acc.totalMeters, 1e-6)
    }

    @Test
    fun haversineMatchesKnownDistance() {
        // 0.001° по меридиану — это 111.19 м.
        assertEquals(111.19, DistanceAccumulator.haversineMeters(55.7, 37.6, 55.701, 37.6), 0.01)
    }
}
