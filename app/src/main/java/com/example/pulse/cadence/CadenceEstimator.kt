package com.example.pulse.cadence

import kotlin.math.roundToInt

/**
 * Каденс (шаги в минуту) по реальному интервалу между шагами.
 *
 * Как считается:
 *  - берём интервалы между последними [maxSteps] шагами в окне [spanMs];
 *  - оцениваем **полный страйд** как медиану СУММ пар подряд идущих интервалов
 *    (`intervals[i] + intervals[i+1]`, один цикл = два шага);
 *  - `cadence = 120000 / stride`.
 *
 * Почему это корректно без «фиксов»:
 *  - отдельные интервалы между шагами «гуляют»: детектор срабатывает на разных
 *    фазах шага, и соседние интервалы чередуются короткий-длинный; сумма пары
 *    подряд идущих интервалов — полный цикл — стабильна;
 *  - медиана не даёт одному пропущенному или задвоенному шагу сдвинуть показание;
 *  - **отсев коротких интервалов по текущей медиане не применяется.**
 *    Раньше самоссылающийся фильтр (`MIN_INTERVAL_RATIO` + счётчик отброшенных)
 *    мог «защёлкнуться»: он повышал медиану, потом отбрасывал всё больше шагов,
 *    повышал медиану ещё сильнее, и каденс падал вдвое (~C/2). Пропуски и
 *    задвоения уже гасит медиана пар + дебаунс `StepDetector.minStepIntervalMs`.
 *
 * Дубль-защита самого детектора (минимальный интервал между шагами) остаётся в
 * [StepDetector]; здесь шаги принимаются как есть и оценка робастная.
 *
 * После паузы дольше [idleMs] история сбрасывается, чтобы не тянуть старый
 * интервал в новое показание.
 */
class CadenceEstimator(
    private val idleMs: Long = IDLE_MS,
    private val spanMs: Long = SPAN_MS,
    private val maxSteps: Int = MAX_STEPS
) {

    private val steps = ArrayDeque<Long>()

    fun addStep(timestampMs: Long) {
        val last = steps.lastOrNull()
        // После остановки не тянем старый интервал в новое показание.
        if (last != null && timestampMs - last > idleMs) steps.clear()
        steps.addLast(timestampMs)
        while (steps.size > maxSteps) steps.removeFirst()
        while (steps.size > 2 && steps.last() - steps.first() > spanMs) steps.removeFirst()
    }

    fun cadence(nowMs: Long): Int {
        val last = steps.lastOrNull() ?: return 0
        if (nowMs - last > idleMs || steps.size < 2) return 0
        val stride = medianStrideMs() ?: return 0
        if (stride <= 0.0) return 0
        return (120_000.0 / stride).roundToInt().coerceIn(0, MAX_CADENCE)
    }

    /** Медиана полного страйда (пара шагов), мс. Один интервал дополняется до страйда. */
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
    }

    companion object {
        private const val IDLE_MS = 3_000L
        private const val SPAN_MS = 8_000L
        private const val MAX_STEPS = 10
        private const val MAX_CADENCE = 250
    }
}
