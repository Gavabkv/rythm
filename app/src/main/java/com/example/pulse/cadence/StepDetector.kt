package com.example.pulse.cadence

import kotlin.math.sqrt

class StepDetector(
    private val minStepIntervalMs: Long = 250L,
    private val minAmplitude: Float = 1.0f
) {

    private var filtered = Float.NaN
    private var windowMax = Float.NEGATIVE_INFINITY
    private var windowMin = Float.POSITIVE_INFINITY
    private var aboveThreshold = false
    private var lastStepTime = 0L
    private var lastResetTime = 0L
    private var lastSampleTime = Long.MIN_VALUE

    fun onSample(timestampMs: Long, x: Float, y: Float, z: Float): Boolean {
        val magnitude = sqrt(x * x + y * y + z * z)
        if (!magnitude.isFinite()) {
            filtered = Float.NaN
            windowMax = Float.NEGATIVE_INFINITY
            windowMin = Float.POSITIVE_INFINITY
            aboveThreshold = false
            lastSampleTime = timestampMs
            return false
        }
        val dt = if (lastSampleTime == Long.MIN_VALUE) {
            NOMINAL_PERIOD_MS
        } else {
            (timestampMs - lastSampleTime).coerceIn(1L, 500L)
        }
        lastSampleTime = timestampMs
        val alpha = dt.toFloat() / (dt + TAU_MS)
        filtered = if (filtered.isNaN()) magnitude else filtered + alpha * (magnitude - filtered)

        if (timestampMs - lastStepTime > RESET_INTERVAL_MS &&
            timestampMs - lastResetTime > RESET_INTERVAL_MS
        ) {
            windowMax = filtered
            windowMin = filtered
            lastResetTime = timestampMs
        }
        if (filtered > windowMax) windowMax = filtered
        if (filtered < windowMin) windowMin = filtered

        val threshold = (windowMax + windowMin) / 2f
        val amplitude = windowMax - windowMin

        var step = false
        if (!aboveThreshold && filtered > threshold &&
            amplitude >= minAmplitude &&
            timestampMs - lastStepTime >= minStepIntervalMs
        ) {
            step = true
            lastStepTime = timestampMs
            windowMax = filtered
            windowMin = filtered
        }
        aboveThreshold = filtered > threshold
        return step
    }

    companion object {
        private const val TAU_MS = 60L
        private const val NOMINAL_PERIOD_MS = 20L
        private const val RESET_INTERVAL_MS = 2000L
    }
}