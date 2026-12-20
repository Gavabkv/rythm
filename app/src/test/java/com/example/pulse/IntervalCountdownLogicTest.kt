package com.example.pulse

import com.example.pulse.workout.CountdownPhrases
import com.example.pulse.workout.IntervalCountdownLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntervalCountdownLogicTest {

    @Test
    fun announcesThirtySecondsForShortInterval() {
        val logic = IntervalCountdownLogic()
        assertNull(logic.onTick(0, 0, 45))
        assertNull(logic.onTick(14_000, 0, 45))
        assertEquals("До конца интервала 30 секунд", logic.onTick(15_000, 0, 45))
        assertNull(logic.onTick(20_000, 0, 45))
    }

    @Test
    fun skipsStepsNotShorterThanInterval() {
        val logic = IntervalCountdownLogic()
        assertNull(logic.onTick(0, 0, 60))
        assertEquals("До конца интервала 30 секунд", logic.onTick(30_000, 0, 60))
    }

    @Test
    fun announcesEachStepOnce() {
        val logic = IntervalCountdownLogic()
        val duration = 3700
        assertEquals("До конца интервала 1 час", logic.onTick(100_000, 0, duration))
        assertNull(logic.onTick(101_000, 0, duration))
        assertEquals("До конца интервала 30 минут", logic.onTick(1_900_000, 0, duration))
        assertEquals("До конца интервала 10 минут", logic.onTick(3_100_000, 0, duration))
        assertEquals("До конца интервала 5 минут", logic.onTick(3_400_000, 0, duration))
        assertEquals("До конца интервала 2 минуты", logic.onTick(3_580_000, 0, duration))
        assertEquals("До конца интервала 1 минута", logic.onTick(3_640_000, 0, duration))
        assertEquals("До конца интервала 30 секунд", logic.onTick(3_670_000, 0, duration))
        assertEquals("пятнадцать", logic.onTick(3_685_000, 0, duration))
        assertEquals("десять", logic.onTick(3_690_000, 0, duration))
        assertEquals("пять", logic.onTick(3_695_000, 0, duration))
        assertEquals("четыре", logic.onTick(3_696_000, 0, duration))
        assertEquals("три", logic.onTick(3_697_000, 0, duration))
        assertEquals("два", logic.onTick(3_698_000, 0, duration))
        assertEquals("один", logic.onTick(3_699_000, 0, duration))
        assertNull(logic.onTick(3_700_000, 0, duration))
    }

    @Test
    fun nullDurationNeverAnnounces() {
        val logic = IntervalCountdownLogic()
        assertNull(logic.onTick(0, 0, null))
        assertNull(logic.onTick(10_000, 0, null))
    }

    @Test
    fun resetAllowsNewInterval() {
        val logic = IntervalCountdownLogic()
        assertEquals("До конца интервала 30 секунд", logic.onTick(15_000, 0, 45))
        logic.reset()
        assertEquals("До конца интервала 30 секунд", logic.onTick(15_000, 0, 45))
    }

    @Test
    fun bigJumpAnnouncesNearestStepOnly() {
        // Большой прыжок: на первом тике объявляется ближайший порог (30 с), а не все
        // пройденные сразу; меньшие пороги остаются на следующие тики подряд.
        val logic = IntervalCountdownLogic()
        assertEquals("До конца интервала 30 секунд", logic.onTick(3_680_000, 0, 3700))
        assertEquals("До конца интервала 1 минута", logic.onTick(3_681_000, 0, 3700))
    }

    @Test
    fun announcesBareCountdownSequence() {
        val logic = IntervalCountdownLogic()
        assertEquals("До конца интервала 30 секунд", logic.onTick(30_000, 0, 60))
        assertEquals("пятнадцать", logic.onTick(45_000, 0, 60))
        assertEquals("десять", logic.onTick(50_000, 0, 60))
        assertEquals("пять", logic.onTick(55_000, 0, 60))
        assertEquals("четыре", logic.onTick(56_000, 0, 60))
        assertEquals("три", logic.onTick(57_000, 0, 60))
        assertEquals("два", logic.onTick(58_000, 0, 60))
        assertEquals("один", logic.onTick(59_000, 0, 60))
        assertNull(logic.onTick(60_000, 0, 60))
    }

    @Test
    fun thirtySecondsAppendsNextIntervalName() {
        val logic = IntervalCountdownLogic()
        assertEquals(
            "До конца интервала 30 секунд. Следующий интервал Темповый отрезок",
            logic.onTick(15_000, 0, 45, "Темповый отрезок")
        )
    }

    @Test
    fun thirtySecondsAppendsRepeatPosition() {
        val logic = IntervalCountdownLogic()
        assertEquals(
            "До конца интервала 30 секунд. Следующий интервал Быстро — третий из пяти",
            logic.onTick(15_000, 0, 45, "Быстро", "третий из пяти")
        )
    }

    @Test
    fun thirtySecondsAppendsLastOnFinalRepeat() {
        val logic = IntervalCountdownLogic()
        assertEquals(
            "До конца интервала 30 секунд. Следующий интервал Быстро — последний",
            logic.onTick(15_000, 0, 45, "Быстро", "последний")
        )
    }

    @Test
    fun repeatPositionWithoutNextIntervalNameIgnored() {
        val logic = IntervalCountdownLogic()
        assertEquals(
            "До конца интервала 30 секунд",
            logic.onTick(15_000, 0, 45, null, "третий из пяти")
        )
    }

    @Test
    fun thirtySecondsWithoutNextIntervalUnchanged() {
        val logic = IntervalCountdownLogic()
        assertEquals("До конца интервала 30 секунд", logic.onTick(15_000, 0, 45, null))
    }

    @Test
    fun customPhrasesAreUsed() {
        val phrases = CountdownPhrases(
            labels = listOf("1 hour", "30 minutes", "10 minutes", "5 minutes", "2 minutes", "1 minute", "30 seconds", "fifteen", "ten", "five", "four", "three", "two", "one"),
            remainingTemplate = "Left: %1\$s",
            nextIntervalTemplate = "Next: %1\$s%2\$s",
            repeatSuffixTemplate = " (%1\$s)"
        )
        val logic = IntervalCountdownLogic { phrases }
        assertEquals("Left: 30 seconds. Next: Fast", logic.onTick(15_000, 0, 45, "Fast"))
        assertEquals("Left: 30 seconds. Next: Fast (2 of 5)", IntervalCountdownLogic { phrases }.onTick(15_000, 0, 45, "Fast", "2 of 5"))
    }

    @Test
    fun bigJumpLeavesSmallerStepsForLaterTicks() {
        // Первый тик глубоко в интервале: объявляется ближайший порог (30 с), а не все сразу.
        val logic = IntervalCountdownLogic()
        assertEquals(
            "До конца интервала 30 секунд. Следующий интервал Следующий",
            logic.onTick(3_670_000, 0, 3700, "Следующий")
        )
        assertEquals("пятнадцать", logic.onTick(3_685_000, 0, 3700))
        assertEquals("десять", logic.onTick(3_690_000, 0, 3700))
    }

    @Test
    fun veryShortIntervalSkipsFifteenStep() {
        val logic = IntervalCountdownLogic()
        assertNull(logic.onTick(0, 0, 10))
        assertEquals("пять", logic.onTick(5_000, 0, 10))
    }
}