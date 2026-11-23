package com.example.pulse.cadence

import kotlin.math.roundToInt

/**
 * Каденс по медиане интервалов между последними шагами.
 * Медиана не даёт одному пропущенному или задвоенному шагу сдвинуть всё показание,
 * в отличие от подсчёта шагов в скользящем окне времени.
 */
class CadenceEstimator(
    private val idleMs: Long = IDLE_MS,
    private val spanMs: Long = SPAN_MS,
    private val maxSteps: Int = MAX_STEPS
) {

    private val steps = ArrayDeque<Long>()

    fun addStep(timestampMs: Long) {
        // После остановки не тянем старый интервал в новое показание.
        val last = steps.lastOrNull()
        if (last != null && timestampMs - last > idleMs) steps.clear()
        // Слишком короткий интервал — это, как правило, второй «подскок» внутри
        // того же шага. Медиана сдвинулась бы к нему, если такие проходят пачками.
        if (last != null && steps.size >= MIN_FILTER_STEPS) {
            val median = medianInterval()
            if (median != null && timestampMs - last < median * MIN_INTERVAL_RATIO) return
        }
        steps.addLast(timestampMs)
        while (steps.size > maxSteps) steps.removeFirst()
        while (steps.size > 2 && steps.last() - steps.first() > spanMs) steps.removeFirst()
    }

    fun cadence(nowMs: Long): Int {
        val last = steps.lastOrNull() ?: return 0
        if (nowMs - last > idleMs || steps.size < 2) return 0
        val median = medianInterval() ?: return 0
        return (60_000.0 / median).roundToInt().coerceIn(0, MAX_CADENCE)
    }

    private fun medianInterval(): Double? {
        if (steps.size < 2) return null
        val intervals = ArrayList<Long>(steps.size - 1)
        val iterator = steps.iterator()
        var previous = iterator.next()
        while (iterator.hasNext()) {
            val current = iterator.next()
            intervals.add(current - previous)
            previous = current
        }
        intervals.sort()
        val middle = intervals.size / 2
        return if (intervals.size % 2 == 1) {
            intervals[middle].toDouble()
        } else {
            (intervals[middle - 1] + intervals[middle]) / 2.0
        }
    }

    fun reset() {
        steps.clear()
    }

    companion object {
        private const val IDLE_MS = 3_000L
        private const val SPAN_MS = 8_000L
        private const val MAX_STEPS = 10
        private const val MAX_CADENCE = 250
        private const val MIN_FILTER_STEPS = 4
        private const val MIN_INTERVAL_RATIO = 0.6
    }
}
