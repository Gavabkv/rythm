package com.example.pulse

import com.example.pulse.workout.MetronomeClickMode
import com.example.pulse.workout.metronomePeriodMs
import org.junit.Assert.assertEquals
import org.junit.Test

/** TODO: щелчок на каждый шаг / каждую ногу — режимы «шаг» / «пара шагов» / «два тембра». */
class CadenceMetronomeModeTest {

    @Test
    fun defaultStepKeepsBasePeriod() {
        // при 160 шаг/мин basePeriod = 60000/160 = 375 мс -> 160 щелчков/мин
        assertEquals(375L, metronomePeriodMs(375, MetronomeClickMode.STEP))
    }

    @Test
    fun pairIsTwiceAsRareSameLeg() {
        assertEquals(750L, metronomePeriodMs(375, MetronomeClickMode.PAIR)) // вдвое реже
        assertEquals(750L, metronomePeriodMs(375, MetronomeClickMode.PAIR)) // каждый раз на одну и ту же ногу
    }

    @Test
    fun twoTonesKeepsPerStepPeriod() {
        // каждый шаг щелчок, лишь тембр чередуется
        assertEquals(375L, metronomePeriodMs(375, MetronomeClickMode.TWO_TONES))
    }
}
