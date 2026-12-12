package com.example.pulse.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GpsSignalFilterTest {

    /** Широта, смещённая на [meters] на север. */
    private fun north(latitude: Double, meters: Double): Double =
        latitude + meters / (6_371_000.0 * PI / 180.0)

    private fun filter(config: GpsQualityConfig = GpsQualityConfig()) =
        GpsSignalFilter { config }

    /** Две точные точки подряд открывают запись. */
    private fun GpsSignalFilter.start(latitude: Double = 55.7, longitude: Double = 37.6) =
        apply {
            onFix(latitude, longitude, 5f, 0)
            onFix(latitude, longitude, 5f, 1_000)
        }

    @Test
    fun waitsUntilAccuracyIsGoodEnough() {
        val filter = filter()

        val poor = filter.onFix(55.7, 37.6, accuracyM = 40f, timestampMs = 1_000)
        assertFalse(poor.accepted)
        assertEquals(GpsSignalState.WAITING, poor.state)

        val firstGood = filter.onFix(55.7, 37.6, accuracyM = 10f, timestampMs = 2_000)
        assertFalse(firstGood.accepted)
        assertEquals(GpsSignalState.WAITING, firstGood.state)

        val good = filter.onFix(55.7, 37.6, accuracyM = 10f, timestampMs = 3_000)
        assertTrue(good.accepted)
        assertTrue(good.restart)
        assertEquals(GpsSignalState.GOOD, good.state)
    }

    @Test
    fun acceptsNormalMotionWithoutRestart() {
        val filter = filter()
        filter.start()

        val first = filter.onFix(north(55.7, 5.0), 37.6, 5f, 2_000)
        val second = filter.onFix(north(55.7, 10.0), 37.6, 5f, 3_000)

        assertTrue(first.accepted)
        assertFalse(first.restart)
        assertTrue(second.accepted)
        assertFalse(second.restart)
    }

    @Test
    fun rejectsImpreciseFixWhileMoving() {
        val filter = filter()
        filter.start()

        val poor = filter.onFix(north(55.7, 5.0), 37.6, 40f, 2_000)
        val good = filter.onFix(north(55.7, 10.0), 37.6, 5f, 3_000)

        assertFalse(poor.accepted)
        assertTrue(good.accepted)
        assertFalse(good.restart)
    }

    @Test
    fun teleportIsHeldUntilReturnToNormalPlace() {
        val filter = filter()
        filter.start()
        filter.onFix(north(55.7, 5.0), 37.6, 5f, 2_000)

        val jump = filter.onFix(north(55.7, 500.0), 37.6, 5f, 3_000)
        assertFalse(jump.accepted)
        assertEquals(GpsSignalState.HOLD, jump.state)

        val stillSpoofed = filter.onFix(north(55.7, 520.0), 37.6, 5f, 4_000)
        assertFalse(stillSpoofed.accepted)
        assertEquals(GpsSignalState.HOLD, stillSpoofed.state)

        val back = filter.onFix(north(55.7, 12.0), 37.6, 5f, 5_000)
        assertTrue(back.accepted)
        assertTrue(back.restart)
        assertEquals(GpsSignalState.GOOD, back.state)
    }

    @Test
    fun recoveredSignalOpensNewSegment() {
        val filter = filter()
        filter.start()
        filter.onFix(north(55.7, 5.0), 37.6, 5f, 2_000)

        val recovered = filter.onFix(north(55.7, 1_000.0), 37.6, 5f, 21_000)

        assertTrue(recovered.accepted)
        assertTrue(recovered.restart)
    }

    @Test
    fun frozenReceiverJumpIsRecoveryNotSpoofing() {
        val filter = filter()
        filter.start()
        for (i in 1..16) {
            val same = filter.onFix(55.7, 37.6, 5f, 1_000L + i * 1_000L)
            assertTrue(same.accepted)
        }

        val jumped = filter.onFix(north(55.7, 1_000.0), 37.6, 5f, 18_000)

        assertTrue(jumped.accepted)
        assertTrue(jumped.restart)
        assertEquals(GpsSignalState.GOOD, jumped.state)
    }

    @Test
    fun longSilenceWithoutFixIsRecovery() {
        val filter = filter()
        filter.start()

        val recovered = filter.onFix(north(55.7, 3_000.0), 37.6, 5f, 61_000)

        assertTrue(recovered.accepted)
        assertTrue(recovered.restart)
    }

    @Test
    fun disabledFilterAcceptsEverything() {
        val filter = filter(GpsQualityConfig(enabled = false))

        val first = filter.onFix(55.7, 37.6, 120f, 1_000)
        val jump = filter.onFix(north(55.7, 5_000.0), 37.6, 120f, 2_000)

        assertTrue(first.accepted)
        assertTrue(jump.accepted)
        assertFalse(jump.restart)
    }

    @Test
    fun jumpLimitGrowsWithCurrentSpeed() {
        val filter = filter()
        filter.start()
        // Разгоняем среднюю до 20 м/с (72 км/ч): лимит скачка вырастет до 120 км/ч.
        var lat = 55.7
        for (i in 1..10) {
            lat = north(lat, 20.0)
            assertTrue(filter.onFix(lat, 37.6, 5f, 1_000L + i * 1_000L).accepted)
        }
        // 30 м за секунду — 108 км/ч, это ещё правдоподобно.
        val normal = filter.onFix(north(lat, 30.0), 37.6, 5f, 12_000)
        assertTrue(normal.accepted)
    }

    @Test
    fun holdEscapesAfterTimeoutAndConsecutiveFarFixes() {
        val filter = filter()
        filter.start()

        val teleport = filter.onFix(north(55.7, 1_000.0), 37.6, 5f, 2_000)
        assertFalse(teleport.accepted)
        assertEquals(GpsSignalState.HOLD, teleport.state)

        // Вдали от точки удержания, но до таймаута потери сигнала (15 с) ещё HOLD.
        val early = filter.onFix(north(55.7, 1_100.0), 37.6, 5f, 3_000)
        assertFalse(early.accepted)
        assertEquals(GpsSignalState.HOLD, early.state)

        // После таймаута серия точных фиксов открывает новый участок.
        var escaped: GpsDecision? = null
        for (i in 0 until 5) {
            val decision = filter.onFix(north(55.7, 1_100.0 + i * 5.0), 37.6, 5f, 17_000L + i * 1_000L)
            if (decision.accepted) {
                escaped = decision
                break
            }
        }
        assertTrue(escaped!!.accepted)
        assertTrue(escaped.restart)
        assertEquals(GpsSignalState.GOOD, escaped.state)
    }

    @Test
    fun missingAccuracyIsTreatedAsUsable() {
        val filter = filter()
        filter.onFix(55.7, 37.6, null, 1_000)
        val decision = filter.onFix(55.7, 37.6, null, 2_000)
        assertTrue(decision.accepted)
    }
}
