package com.example.pulse.location

data class SpeedFix(val speedMps: Float, val resetAnchor: Boolean)

// Скорость из накопленного GPS-смещения, а не из Doppler телефона: последний на
// некоторых устройствах систематически занижен. Между подтверждёнными замерами
// удерживаем последнюю скорость, чтобы посекундное интегрирование давало пройденный путь.
class DisplacementSpeedEstimator {

    private var heldMps = 0f
    private var stationary = false

    fun reset() {
        heldMps = 0f
        stationary = false
    }

    fun seed(mps: Float) {
        heldMps = if (mps.isFinite()) mps.coerceIn(0f, MAX_PLAUSIBLE_MPS) else 0f
    }

    fun estimate(dtSec: Float, distanceM: Float, accuracyM: Float?, dopplerMps: Float?): SpeedFix {
        // Неконечный/отрицательный вход не должен отравлять удерживаемую скорость:
        // NaN в heldMps возвращался бы во всех следующих замерах.
        if (!dtSec.isFinite() || dtSec < 0f || !distanceM.isFinite() || distanceM < 0f) {
            return SpeedFix(heldMps.takeIf { it.isFinite() } ?: 0f, false)
        }
        val acc = (accuracyM?.takeIf { it.isFinite() } ?: DEFAULT_ACCURACY_M).coerceAtLeast(MIN_ACCURACY_M)
        val safeDoppler = dopplerMps?.takeIf { it.isFinite() && it >= 0f }
        val gate = if (stationary) maxOf(acc, RESUME_GATE_M) else acc
        val speed: Float
        val resetAnchor: Boolean
        when {
            dtSec > MAX_BASELINE_S -> {
                speed = if (distanceM > acc) distanceM / dtSec else 0f
                stationary = speed == 0f
                resetAnchor = true
            }
            distanceM > gate && dtSec >= MIN_BASELINE_S &&
                !(stationary && safeDoppler != null && safeDoppler < DOPPLER_STOP_MPS) -> {
                speed = distanceM / dtSec
                stationary = false
                resetAnchor = true
            }
            safeDoppler != null && safeDoppler < DOPPLER_STOP_MPS &&
                distanceM <= minOf(acc, STOP_DISPLACEMENT_M) -> {
                speed = 0f
                stationary = true
                resetAnchor = true
            }
            dtSec >= STATIONARY_WINDOW_S && distanceM <= minOf(acc, STOP_DISPLACEMENT_M) -> {
                speed = 0f
                stationary = true
                resetAnchor = true
            }
            else -> {
                speed = heldMps
                resetAnchor = false
            }
        }
        val capped = speed.coerceAtMost(MAX_PLAUSIBLE_MPS)
        heldMps = capped
        return SpeedFix(capped, resetAnchor)
    }

    companion object {
        private const val MIN_BASELINE_S = 0.5f
        private const val MAX_BASELINE_S = 60f
        private const val STATIONARY_WINDOW_S = 5f
        private const val STOP_DISPLACEMENT_M = 3f
        private const val RESUME_GATE_M = 8f
        private const val DOPPLER_STOP_MPS = 0.3f
        private const val MIN_ACCURACY_M = 1f
        private const val DEFAULT_ACCURACY_M = 3f
        private const val MAX_PLAUSIBLE_MPS = 50f
    }
}