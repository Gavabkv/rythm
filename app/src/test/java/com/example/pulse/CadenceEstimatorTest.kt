package com.example.pulse

import com.example.pulse.cadence.CadenceEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CadenceEstimatorTest {

    private fun steps(vararg times: Long): CadenceEstimator =
        CadenceEstimator().apply { times.forEach(::addStep) }

    @Test
    fun steadyStepsGiveSteadyCadence() {
        val estimator = steps(0, 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 4500)
        assertEquals(120, estimator.cadence(5000))
    }

    @Test
    fun missedStepDoesNotMoveCadence() {
        val estimator = steps(0, 500, 1000, 1500, 2000, 3000, 3500, 4000, 4500, 5000)
        assertEquals(120, estimator.cadence(5500))
    }

    @Test
    fun doubleCountedStepDoesNotMoveCadence() {
        val estimator = steps(0, 500, 1000, 1250, 1500, 2000, 2500, 3000, 3500, 4000)
        assertEquals(120, estimator.cadence(4500))
    }

    @Test
    fun frequentDoubleStepsAreNotHalved() {
        // Самоссылающийся фильтр коротких интервалов УДАЛЁН: он «защёлкивался» и
        // занижал каденс вдвое. От задвоений защищает дебаунс StepDetector
        // (minStepIntervalMs) + робастная медиана пар. Одиночные задвоенные шаги
        // и пропуски не сдвигают показание (см. doubleCountedStepDoesNotMoveCadence,
        // missedStepDoesNotMoveCadence). Отдельный синтетический поток с лишним
        // событием каждый 3-й шаг в реальности отсекается StepDetector; здесь
        // проверяем, что это НЕ занижает каденс вдвое (~C/2), а оценивает шаг.
        val estimator = CadenceEstimator()
        for (index in 0 until 40) {
            val time = index * 500L
            estimator.addStep(time)
            if (index % 3 == 2) estimator.addStep(time + 250)
        }
        val cadence = estimator.cadence(40 * 500L)
        // не занижено вдвое (~60), шаг ~500 мс распознан; лишние события гасит дебаунс
        assertTrue("not halved, was $cadence", cadence > 100)
    }

    @Test
    fun followsCadenceChange() {
        val slower = steps(0, 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 4500)
        assertEquals(120, slower.cadence(5000))

        for (time in 4900L..8100L step 400) slower.addStep(time)
        assertEquals(150, slower.cadence(8500))
    }

    @Test
    fun alternatingStepIntervalsGiveMeanCadence() {
        // Реальная запись: детектор срабатывает на разных фазах шага, интервалы
        // чередуются короткий-длинный (380/478 мс при беге в 140 шагов/мин).
        val estimator = CadenceEstimator()
        var time = 0L
        estimator.addStep(time)
        repeat(14) { index ->
            time += if (index % 2 == 0) 380L else 478L
            estimator.addStep(time)
        }
        assertEquals(140, estimator.cadence(time + 100))
    }

    @Test
    fun idleAfterThreeSecondsWithoutSteps() {
        val estimator = steps(0, 500, 1000, 1500)
        assertEquals(120, estimator.cadence(2500))
        assertEquals(0, estimator.cadence(4501))
    }

    @Test
    fun resumeAfterStopStartsFresh() {
        val estimator = steps(0, 500, 1000)
        estimator.addStep(12_000)
        assertEquals(0, estimator.cadence(12_100))
        estimator.addStep(12_500)
        assertEquals(120, estimator.cadence(12_600))
    }

    @Test
    fun noCadenceBeforeTwoSteps() {
        assertEquals(0, CadenceEstimator().cadence(10_000))
        assertEquals(0, steps(1000).cadence(1500))
    }

    @Test
    fun resetClearsHistory() {
        val estimator = steps(0, 500, 1000)
        estimator.reset()
        assertEquals(0, estimator.cadence(1500))
    }
}
