package com.example.pulse.cadence

import kotlin.math.roundToInt

/**
 * Каденс по медиане длительностей страйда (пара шагов).
 * Интервалы между отдельными шагами «гуляют»: детектор срабатывает на разных
 * фазах шага, и соседние интервалы чередуются короткий-длинный (у одной и той
 * же ноги и у разных ног амплитуда отличается). Медиана таких интервалов
 * прыгает между крайними значениями, а сумма пары подряд идущих интервалов —
 * полный цикл — стабильна. Медиана пар не даёт одному пропущенному или
 * задвоенному шагу сдвинуть показание.
 */
class CadenceEstimator(
    private val idleMs: Long = IDLE_MS,
    private val spanMs: Long = SPAN_MS,
    private val maxSteps: Int = MAX_STEPS,
    /** Выключаемый фильтр коротких интервалов; при false шаги принимаются как есть. */
    private val filterEnabled: () -> Boolean = { true }
) {

    private val steps = ArrayDeque<Long>()
    private var rejectedStreak = 0

    fun addStep(timestampMs: Long) {
        // После остановки не тянем старый интервал в новое показание.
        val last = steps.lastOrNull()
        if (last != null && timestampMs - last > idleMs) steps.clear()
        // Слишком короткий интервал — это, как правило, второй «подскок» внутри
        // того же шага. Медиана сдвинулась бы к нему, если такие проходят пачками.
        // Анти-защёлка: два отклонения подряд не делаем, иначе медиана раздувается
        // и фильтр начинает отсеивать нормальные шаги (каденс падает вдвое).
        val previous = steps.lastOrNull()
        if (filterEnabled() && rejectedStreak == 0 && previous != null && steps.size >= MIN_FILTER_STEPS) {
            val median = medianInterval()
            if (median != null && timestampMs - previous < median * MIN_INTERVAL_RATIO) {
                rejectedStreak++
                return
            }
        }
        rejectedStreak = 0
        steps.addLast(timestampMs)
        while (steps.size > maxSteps) steps.removeFirst()
        while (steps.size > 2 && steps.last() - steps.first() > spanMs) steps.removeFirst()
    }

    fun cadence(nowMs: Long): Int {
        val last = steps.lastOrNull() ?: return 0
        if (nowMs - last > idleMs || steps.size < 2) return 0
        val stride = medianStrideMs() ?: return 0
        return (120_000.0 / stride).roundToInt().coerceIn(0, MAX_CADENCE)
    }

    private fun medianStrideMs(): Double? {
        val intervals = intervals()
        if (intervals.isEmpty()) return null
        if (intervals.size == 1) return intervals[0] * 2.0
        val pairs = ArrayList<Long>(intervals.size - 1)
        for (index in 0 until intervals.size - 1) {
            pairs.add(intervals[index] + intervals[index + 1])
        }
        pairs.sort()
        val middle = pairs.size / 2
        return if (pairs.size % 2 == 1) {
            pairs[middle].toDouble()
        } else {
            (pairs[middle - 1] + pairs[middle]) / 2.0
        }
    }

    private fun medianInterval(): Double? {
        val intervals = intervals()
        if (intervals.isEmpty()) return null
        intervals.sort()
        val middle = intervals.size / 2
        return if (intervals.size % 2 == 1) {
            intervals[middle].toDouble()
        } else {
            (intervals[middle - 1] + intervals[middle]) / 2.0
        }
    }

    private fun intervals(): MutableList<Long> {
        val list = ArrayList<Long>(maxOf(steps.size - 1, 0))
        val iterator = steps.iterator()
        if (!iterator.hasNext()) return list
        var previous = iterator.next()
        while (iterator.hasNext()) {
            val current = iterator.next()
            list.add(current - previous)
            previous = current
        }
        return list
    }

    fun reset() {
        steps.clear()
        rejectedStreak = 0
    }

    companion object {
        private const val IDLE_MS = 3_000L
        private const val SPAN_MS = 8_000L
        private const val MAX_STEPS = 10
        private const val MAX_CADENCE = 250
        private const val MIN_FILTER_STEPS = 4
        private const val MIN_INTERVAL_RATIO = 0.55
    }
}
