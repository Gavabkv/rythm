package com.example.pulse

import com.example.pulse.workout.CadenceMetronomeLogic
import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.WorkoutGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CadenceMetronomeLogicTest {

    private val paceGoal = Goal.Pace(300, 360)
    private val heartRateGoal = Goal.HeartRate(130, 150)
    private val speedGoal = Goal.Speed(10f, 12f)
    private val logic = CadenceMetronomeLogic()

    private fun tick(
        nowMs: Long,
        kind: GuidanceKind = GuidanceKind.TOO_SLOW,
        cadence: Int? = 160,
        pace: Int? = 400,
        goal: Goal? = paceGoal,
        stepPercent: Int = 5,
        speed: Float? = null
    ): Int? = logic.onTick(nowMs, kind, cadence, pace, speed, goal, stepPercent)

    private fun heartRateTick(nowMs: Long, bpm: Int?, cadence: Int? = 160): Int? {
        val kind = WorkoutGuidance.forGoal(heartRateGoal, bpm, null, null).kind
        return tick(nowMs, kind, cadence, pace = null, goal = heartRateGoal)
    }

    private fun speedTick(nowMs: Long, speed: Float?, cadence: Int? = 160): Int? {
        val kind = WorkoutGuidance.forGoal(speedGoal, null, null, speed).kind
        return tick(nowMs, kind, cadence, pace = null, goal = speedGoal, speed = speed)
    }

    private fun activate() {
        assertNull(tick(0))
        assertEquals(168, tick(60_001))
    }

    @Test
    fun inZoneNeverStartsMetronome() {
        assertNull(tick(0, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(120_000, GuidanceKind.IN_ZONE, pace = 330))
    }

    @Test
    fun tooSlowStartsOnlyAfterMoreThanOneMinute() {
        assertNull(tick(0))
        assertNull(tick(59_999))
        assertNull(tick(60_000))
        assertEquals(168, tick(60_001))
    }

    @Test
    fun tooFastStartsAfterOneMinuteWithLowerCadence() {
        assertNull(tick(0, GuidanceKind.TOO_FAST, 180, 250))
        assertNull(tick(60_000, GuidanceKind.TOO_FAST, 180, 250))
        assertEquals(171, tick(60_001, GuidanceKind.TOO_FAST, 180, 250))
    }

    @Test
    fun smallDeviationStillStartsMetronome() {
        assertNull(tick(0, pace = 365))
        assertEquals(162, tick(60_001, pace = 365))
    }

    @Test
    fun briefReturnToZoneRestartsOutsideTimer() {
        assertNull(tick(0))
        assertNull(tick(59_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(60_000))
        assertNull(tick(120_000))
        assertEquals(168, tick(120_001))
    }

    @Test
    fun directionChangeDoesNotBreakContinuousTimeOutsideZone() {
        assertNull(tick(0))
        assertNull(tick(30_000, GuidanceKind.TOO_FAST, 180, 250))
        assertEquals(171, tick(60_001, GuidanceKind.TOO_FAST, 180, 250))
    }

    @Test
    fun metronomeStaysOnUntilFullMinuteInsideZone() {
        activate()
        assertEquals(170, tick(61_000, GuidanceKind.IN_ZONE, 170, 330))
        assertEquals(170, tick(90_000, GuidanceKind.IN_ZONE, 172, 330))
        assertEquals(170, tick(120_999, GuidanceKind.IN_ZONE, 172, 330))
        assertNull(tick(121_000, GuidanceKind.IN_ZONE, 172, 330))
        assertNull(tick(180_000, GuidanceKind.IN_ZONE, 172, 330))
    }

    @Test
    fun leavingZoneRestartsInsideTimerWithoutStoppingMetronome() {
        activate()
        assertEquals(170, tick(61_000, GuidanceKind.IN_ZONE, 170, 330))
        assertEquals(168, tick(90_000))
        assertEquals(169, tick(100_000, GuidanceKind.IN_ZONE, 169, 330))
        assertEquals(169, tick(159_999, GuidanceKind.IN_ZONE, 169, 330))
        assertNull(tick(160_000, GuidanceKind.IN_ZONE, 169, 330))
    }

    @Test
    fun matchingMetronomeCadenceDoesNotTurnItOff() {
        activate()
        // выдержка 30 с после коррекции: слишком рано — цель не меняется, метроном не выключается
        assertEquals(168, tick(61_000, cadence = 168, pace = 390))
        // после 30 с — коррекция, метроном продолжает работать
        assertEquals(176, tick(90_001, cadence = 168, pace = 390))
        assertEquals(176, tick(91_000, cadence = 176, pace = 390))
    }

    @Test
    fun metronomeKeepsRunningWhileOutsideZone() {
        activate()
        assertEquals(168, tick(180_000))
        assertEquals(168, tick(600_000))
    }

    @Test
    fun nextActivationRequiresAnotherFullMinuteOutsideZone() {
        activate()
        assertNotNull(tick(61_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(121_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(122_000))
        assertNull(tick(182_000))
        assertEquals(168, tick(182_001))
    }

    @Test
    fun missingDataAndMissingGoalResetOutsideTimer() {
        val missingTicks: List<(Long) -> Int?> = listOf(
            { tick(it, cadence = null) },
            { tick(it, cadence = 0) },
            { tick(it, pace = null) },
            { tick(it, pace = 0) },
            { tick(it, goal = null) },
            { tick(it, GuidanceKind.NO_DATA) },
            { tick(it, GuidanceKind.INFO) }
        )
        for (missingTick in missingTicks) {
            logic.reset()
            assertNull(tick(0))
            assertNull(missingTick(30_000))
            assertNull(tick(60_001))
            assertNull(tick(120_001))
            assertEquals(168, tick(120_002))
        }
    }

    @Test
    fun dataLossStopsActiveMetronomeAndRequiresNewOutsideMinute() {
        activate()
        assertNull(tick(61_000, cadence = null))
        assertNull(tick(62_000))
        assertNull(tick(122_000))
        assertEquals(168, tick(122_001))
    }

    @Test
    fun dataLossInsideZoneDiscardsActiveTargetAndTimer() {
        activate()
        assertNotNull(tick(61_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(90_000, GuidanceKind.NO_DATA))
        assertNull(tick(91_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(150_000))
        assertEquals(168, tick(210_001))
    }

    @Test
    fun resetDiscardsPendingActivation() {
        assertNull(tick(0))
        assertNull(tick(59_000))
        logic.reset()
        assertNull(tick(120_000))
        assertNull(tick(180_000))
        assertEquals(168, tick(180_001))
    }

    @Test
    fun resetDiscardsActiveTargetAndInsideTimer() {
        activate()
        assertNotNull(tick(61_000, GuidanceKind.IN_ZONE, pace = 330))
        logic.reset()
        assertNull(tick(120_000, GuidanceKind.IN_ZONE, pace = 330))
        assertNull(tick(121_000))
        assertEquals(168, tick(181_001))
    }

    @Test
    fun targetRampsWithinConfiguredStep() {
        activate()
        // выдержка 30 с после коррекции: коррекция не раньше чем через 30 с
        assertEquals(168, tick(61_000, cadence = 164, pace = 385))
        val next = tick(90_001, cadence = 164, pace = 385)!!
        assertTrue(next > 168)
        assertTrue(next <= 164 * 1.05 + 1)
    }

    @Test
    fun directionFlipAdjustsImmediatelyWithinConfiguredStep() {
        activate()
        val next = tick(61_000, GuidanceKind.TOO_FAST, 175, 280)!!
        assertTrue(next >= 175 * 0.95 - 1)
        assertTrue(next < 175)
    }

    @Test
    fun respectsSmallerMaximumStep() {
        assertNull(tick(0, stepPercent = 3))
        assertEquals(165, tick(60_001, stepPercent = 3))
    }

    @Test
    fun lowHeartRateStartsHigherCadenceAfterMinuteWithoutGps() {
        assertNull(heartRateTick(0, 120))
        assertNull(heartRateTick(59_999, 120))
        assertNull(heartRateTick(60_000, 120))
        assertEquals(168, heartRateTick(60_001, 120))
    }

    @Test
    fun highHeartRateStartsLowerCadenceAfterMinuteWithoutGps() {
        assertNull(heartRateTick(0, 160))
        assertNull(heartRateTick(60_000, 160))
        assertEquals(152, heartRateTick(60_001, 160))
    }

    @Test
    fun heartRateWithinGoalIncludingBoundariesDoesNotStartMetronome() {
        assertNull(heartRateTick(0, 130))
        assertNull(heartRateTick(60_001, 150))
        assertNull(heartRateTick(120_001, 140))
    }

    @Test
    fun lowHeartRateKeepsRhythmForThirtySecondsBeforeIncreasingAgain() {
        assertNull(heartRateTick(0, 120))
        assertEquals(168, heartRateTick(60_001, 120))
        assertEquals(168, heartRateTick(61_000, 120, 168))
        assertEquals(168, heartRateTick(90_000, 129, 168))
        assertEquals(176, heartRateTick(90_001, 129, 168))
        assertEquals(176, heartRateTick(91_000, 129, 176))
    }

    @Test
    fun highHeartRateKeepsRhythmForThirtySecondsBeforeReducingAgain() {
        assertNull(heartRateTick(0, 160, 180))
        assertEquals(171, heartRateTick(60_001, 160, 180))
        assertEquals(171, heartRateTick(90_000, 160, 171))
        assertEquals(162, heartRateTick(90_001, 160, 171))
    }

    @Test
    fun heartRateCrossingToOppositeSideChangesDirectionImmediately() {
        assertNull(heartRateTick(0, 120))
        assertEquals(168, heartRateTick(60_001, 120))
        assertEquals(160, heartRateTick(61_000, 155, 168))
        assertEquals(168, heartRateTick(62_000, 125, 160))
    }

    @Test
    fun heartRateMetronomeStopsAfterContinuousMinuteInGoal() {
        assertNull(heartRateTick(0, 120))
        assertEquals(168, heartRateTick(60_001, 120))
        assertEquals(168, heartRateTick(61_000, 130, 168))
        assertEquals(168, heartRateTick(120_999, 150, 170))
        assertNull(heartRateTick(121_000, 140, 170))
    }

    @Test
    fun heartRateEnteringGoalRestartsPendingActivation() {
        assertNull(heartRateTick(0, 120))
        assertNull(heartRateTick(59_000, 140))
        assertNull(heartRateTick(60_000, 160))
        assertNull(heartRateTick(120_000, 160))
        assertEquals(152, heartRateTick(120_001, 160))
    }

    @Test
    fun heartRateLeavingGoalResetsInsideTimerAndCorrectsImmediately() {
        assertNull(heartRateTick(0, 120))
        assertEquals(168, heartRateTick(60_001, 120))
        assertEquals(168, heartRateTick(61_000, 140, 168))
        assertEquals(176, heartRateTick(62_000, 120, 168))
        assertEquals(170, heartRateTick(70_000, 140, 170))
        assertEquals(170, heartRateTick(129_999, 140, 170))
        assertNull(heartRateTick(130_000, 140, 170))
    }

    @Test
    fun missingHeartRateOrCadenceStopsMetronomeAndResetsTimers() {
        val missingTicks: List<(Long) -> Int?> = listOf(
            { heartRateTick(it, null) },
            { heartRateTick(it, 120, null) },
            { heartRateTick(it, 120, 0) }
        )
        for (missingTick in missingTicks) {
            logic.reset()
            assertNull(heartRateTick(0, 120))
            assertEquals(168, heartRateTick(60_001, 120))
            assertNull(missingTick(61_000))
            assertNull(heartRateTick(62_000, 120))
            assertNull(heartRateTick(122_000, 120))
            assertEquals(168, heartRateTick(122_001, 120))
        }
    }

    @Test
    fun missingHeartRateDuringWaitingRequiresNewContinuousMinute() {
        assertNull(heartRateTick(0, 120))
        assertNull(heartRateTick(59_000, null))
        assertNull(heartRateTick(60_000, 120))
        assertNull(heartRateTick(120_000, 120))
        assertEquals(168, heartRateTick(120_001, 120))
    }

    @Test
    fun heartRateCorrectionsRespectConfiguredStep() {
        for (step in listOf(3, 5, 8)) {
            logic.reset()
            assertNull(tick(0, pace = null, goal = heartRateGoal, stepPercent = step))
            val raised = tick(60_001, pace = null, goal = heartRateGoal, stepPercent = step)!!
            assertTrue(raised > 160)
            assertTrue(raised <= 160 * (1 + step / 100.0) + 0.5)
            val lowered = tick(61_000, GuidanceKind.TOO_FAST, pace = null,
                goal = heartRateGoal, stepPercent = step)!!
            assertTrue(lowered < 160)
            assertTrue(lowered >= 160 * (1 - step / 100.0) - 0.5)
        }
    }

    @Test
    fun speedBelowGoalStartsHigherCadenceWithoutPaceOrHeartRate() {
        assertNull(speedTick(0, 8f))
        assertNull(speedTick(60_000, 8f))
        assertEquals(168, speedTick(60_001, 8f))
    }

    @Test
    fun speedAboveGoalStartsLowerCadence() {
        assertNull(speedTick(0, 14f, 180))
        assertNull(speedTick(60_000, 14f, 180))
        assertEquals(171, speedTick(60_001, 14f, 180))
    }

    @Test
    fun speedCorrectionUsesNearestGoalBoundary() {
        assertNull(speedTick(0, 9.9f))
        assertEquals(162, speedTick(60_001, 9.9f))
        assertEquals(159, speedTick(61_000, 12.1f))
    }

    @Test
    fun speedWithinGoalIncludingBoundariesDoesNotStartMetronome() {
        assertNull(speedTick(0, 10f))
        assertNull(speedTick(60_001, 12f))
        assertNull(speedTick(120_001, 11f))
    }

    @Test
    fun speedMetronomeStopsAfterContinuousMinuteInsideGoal() {
        assertNull(speedTick(0, 8f))
        assertEquals(168, speedTick(60_001, 8f))
        assertEquals(168, speedTick(61_000, 10f, 168))
        assertEquals(168, speedTick(120_999, 12f, 170))
        assertNull(speedTick(121_000, 11f, 170))
    }

    @Test
    fun missingOrInvalidSpeedStopsMetronomeAndRestartsWaiting() {
        for (speed in listOf(null, 0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            logic.reset()
            assertNull(speedTick(0, 8f))
            assertEquals(168, speedTick(60_001, 8f))
            assertNull(speedTick(61_000, speed))
            assertNull(speedTick(62_000, 8f))
            assertNull(speedTick(122_000, 8f))
            assertEquals(168, speedTick(122_001, 8f))
        }
    }

    @Test
    fun resetOnNewIntervalAllowsSwitchingGoalTypes() {
        assertNull(heartRateTick(0, 120))
        assertEquals(168, heartRateTick(60_001, 120))
        logic.reset()
        assertNull(speedTick(61_000, 8f))
        assertNull(speedTick(121_000, 8f))
        assertEquals(168, speedTick(121_001, 8f))
        logic.reset()
        assertNull(tick(122_000))
        assertEquals(168, tick(182_001))
        logic.reset()
        assertNull(heartRateTick(183_000, 160))
        assertEquals(152, heartRateTick(243_001, 160))
    }
}
