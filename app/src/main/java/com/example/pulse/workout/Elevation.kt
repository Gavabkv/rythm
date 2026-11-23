package com.example.pulse.workout

import kotlin.math.abs

/** Набор и сброс высоты за тренировку, м. */
data class ElevationStats(val gainM: Double, val lossM: Double)

/**
 * Считает перепады высоты с порогом: колебания меньше [thresholdM] игнорируются,
 * иначе шум GPS (десятки метров) превращается в «набор высоты».
 * Скачки больше [maxJumpM] считаются ошибкой датчика и не накапливаются.
 */
class ElevationAccumulator(
    private val thresholdM: Double = 3.0,
    private val maxJumpM: Double = 30.0
) {

    private var referenceM: Double? = null
    private var gainM = 0.0
    private var lossM = 0.0
    private var seen = false

    fun add(altitudeM: Float?) {
        val value = altitudeM?.takeIf { it.isFinite() }?.toDouble() ?: return
        seen = true
        val reference = referenceM
        if (reference == null) {
            referenceM = value
            return
        }
        val delta = value - reference
        if (abs(delta) > maxJumpM) {
            referenceM = value
            return
        }
        if (abs(delta) < thresholdM) return
        if (delta > 0) gainM += delta else lossM -= delta
        referenceM = value
    }

    fun stats(): ElevationStats? = if (seen) ElevationStats(gainM, lossM) else null
}
