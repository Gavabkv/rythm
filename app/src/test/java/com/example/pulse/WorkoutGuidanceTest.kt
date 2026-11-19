package com.example.pulse

import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.WorkoutGuidance
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutGuidanceTest {

    private val hrGoal = Goal.HeartRate(130, 150)
    private val paceGoal = Goal.Pace(300, 360)
    private val speedGoal = Goal.Speed(8f, 10f)

    @Test
    fun heartRateBelowTargetSuggestsSpeedUp() {
        val guidance = WorkoutGuidance.forGoal(hrGoal, bpm = 120, paceSecPerKm = null)
        assertEquals(GuidanceKind.TOO_SLOW, guidance.kind)
    }

    @Test
    fun heartRateAboveTargetSuggestsSlowDown() {
        val guidance = WorkoutGuidance.forGoal(hrGoal, bpm = 160, paceSecPerKm = null)
        assertEquals(GuidanceKind.TOO_FAST, guidance.kind)
    }

    @Test
    fun heartRateInZone() {
        assertEquals(GuidanceKind.IN_ZONE, WorkoutGuidance.forGoal(hrGoal, 130, null).kind)
        assertEquals(GuidanceKind.IN_ZONE, WorkoutGuidance.forGoal(hrGoal, 150, null).kind)
    }

    @Test
    fun heartRateWithoutData() {
        assertEquals(GuidanceKind.NO_DATA, WorkoutGuidance.forGoal(hrGoal, null, null).kind)
    }

    @Test
    fun slowerPaceSuggestsSpeedUp() {
        val guidance = WorkoutGuidance.forGoal(paceGoal, bpm = null, paceSecPerKm = 400)
        assertEquals(GuidanceKind.TOO_SLOW, guidance.kind)
    }

    @Test
    fun fasterPaceSuggestsSlowDown() {
        val guidance = WorkoutGuidance.forGoal(paceGoal, bpm = null, paceSecPerKm = 280)
        assertEquals(GuidanceKind.TOO_FAST, guidance.kind)
    }

    @Test
    fun paceInZone() {
        assertEquals(GuidanceKind.IN_ZONE, WorkoutGuidance.forGoal(paceGoal, null, 330).kind)
    }

    @Test
    fun paceWithoutGps() {
        assertEquals(GuidanceKind.NO_DATA, WorkoutGuidance.forGoal(paceGoal, null, null).kind)
    }

    @Test
    fun noGoalIsInfo() {
        assertEquals(GuidanceKind.INFO, WorkoutGuidance.forGoal(null, 100, 300).kind)
    }

    @Test
    fun slowerSpeedSuggestsSpeedUp() {
        val guidance = WorkoutGuidance.forGoal(speedGoal, bpm = null, paceSecPerKm = null, speedKmh = 6.5f)
        assertEquals(GuidanceKind.TOO_SLOW, guidance.kind)
    }

    @Test
    fun fasterSpeedSuggestsSlowDown() {
        val guidance = WorkoutGuidance.forGoal(speedGoal, bpm = null, paceSecPerKm = null, speedKmh = 12f)
        assertEquals(GuidanceKind.TOO_FAST, guidance.kind)
    }

    @Test
    fun speedInZone() {
        assertEquals(GuidanceKind.IN_ZONE, WorkoutGuidance.forGoal(speedGoal, null, null, 8f).kind)
        assertEquals(GuidanceKind.IN_ZONE, WorkoutGuidance.forGoal(speedGoal, null, null, 10f).kind)
    }

    @Test
    fun speedWithoutGps() {
        assertEquals(GuidanceKind.NO_DATA, WorkoutGuidance.forGoal(speedGoal, null, null, null).kind)
    }
}