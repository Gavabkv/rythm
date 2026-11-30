package com.example.pulse

import com.example.pulse.workout.CadenceMetronomeLogic
import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TODO: выдержка после коррекции метронома. После каждой коррекции новая цель удерживается,
 * следующая коррекция не раньше чем через 30 с; цель — метроном без рыскания.
 */
class CadenceMetronomeHoldTest {

    private val logic = CadenceMetronomeLogic()
    private val goal = Goal.HeartRate(130, 150) // `kind` задаём явно для ясности

    private fun tick(
        nowMs: Long,
        kind: GuidanceKind = GuidanceKind.TOO_SLOW,
        cadence: Int,
        stepPercent: Int = 5
    ): Int? = logic.onTick(nowMs, kind, cadence, null, null, goal, stepPercent)

    // стартовая активация: одна минута вне цели, затем первая коррекция
    private fun activate(cadence: Int = 160, kind: GuidanceKind = GuidanceKind.TOO_SLOW) {
        tick(0, kind, cadence)
        tick(60_001, kind, cadence)
    }

    @Test
    fun nextCorrectionNotEarlierThanThirtySecondsAfterEach() {
        activate() // коррекция @60001
        val held = tick(61_000, GuidanceKind.TOO_SLOW, 160)
        assertEquals(tick(60_001, GuidanceKind.TOO_SLOW, 160), held) // не раньше 30 с
    }

    @Test
    fun stableFasterThanMetronomeDoesNotChangeTargetUntilRhythmOrDirection() {
        activate(160) // target=168
        // стабильно быстрее метронома (cadence > target+3), вне цели -> цель не менять, ждать
        assertEquals(168, tick(90_001, GuidanceKind.TOO_SLOW, 175))
        assertEquals(168, tick(100_000, GuidanceKind.TOO_SLOW, 175))
    }

    @Test
    fun inRhythmThirtySecondsButOutsideGoalCorrectsAgain() {
        activate(160) // target=168, коррекция @60001
        // вошёл в ритм (±3 от target) и продержал 30 с, но всё ещё вне цели (kind!=IN_ZONE)
        assertEquals(168, tick(90_000, GuidanceKind.TOO_SLOW, 168))
        val next = tick(90_001, GuidanceKind.TOO_SLOW, 168)
        assertNotEquals(168, next) // корректировать снова
    }

    @Test
    fun slowerThanMetronomeAndOutsideCorrectsAfterThirtySeconds() {
        activate(160) // target=168
        // медленнее метронома (cadence < target-3) и вне цели: снова через 30 с
        val held = tick(61_000, GuidanceKind.TOO_SLOW, 150)
        assertEquals(168, held)
        val next = tick(90_001, GuidanceKind.TOO_SLOW, 150)
        assertNotEquals(168, next)
    }

    @Test
    fun crossingGoalDirectionFlipCorrectsImmediatelyWithoutHold() {
        activate(160, GuidanceKind.TOO_SLOW) // target=168, kind=TOO_SLOW
        // смена направления (TOO_SLOW -> TOO_FAST) сразу, без выдержки
        val next = tick(61_000, GuidanceKind.TOO_FAST, 180)
        assertNotEquals(168, next)
    }

    @Test
    fun insuranceAfterSixtySecondsFasterThanMetronomeAndOutsideCorrects() {
        activate(160) // target=168, коррекция @60001
        // стабильно быстрее метронома + вне цели; не дожидаемся входа в ритм
        // за 30 с не корректируем из-за «ждём в ритм», но через 60 с — страховка
        tick(61_000, GuidanceKind.TOO_SLOW, 175)
        val at90 = tick(90_000, GuidanceKind.TOO_SLOW, 175)
        assertEquals(168, at90) // 30 с уже прошло, но быстрее метронома -> ждём/страховка...
        // через 60 с от «быстрее метронома» — новая коррекция от свежего каденса
        val insured = tick(121_000, GuidanceKind.TOO_SLOW, 175)
        assertNotEquals(168, insured)
    }

    @Test
    fun stepRemainsCapped() {
        activate(160) // target=168
        // шаг изменения темпа ограничен ±maxStepPercent (factor clamp), не больше
        val next = tick(90_001, GuidanceKind.TOO_FAST, 400, stepPercent = 5)!!
        assertTrue("шаг ограничен ±5%", next <= kotlin.math.round(400 * 0.95f) + 1 && next >= kotlin.math.round(400 * 0.95f) - 1)
    }
}
