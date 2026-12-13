package com.example.pulse

import com.example.pulse.workout.Goal
import com.example.pulse.workout.GuidanceKind
import com.example.pulse.workout.WorkoutGuidance
import com.example.pulse.workout.goalDeviationPercent
import com.example.pulse.workout.intervalGoalAnnouncement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutGuidanceTest {

    private val hrGoal = Goal.HeartRate(130, 150)
    private val paceGoal = Goal.Pace(300, 360)
    private val speedGoal = Goal.Speed(8f, 10f)

    @Test
    fun deviationPercentFromNearestBoundary() {
        // Пульс выше потолка 150: 152 — 1,33%, 165 — 10%.
        assertEquals(1.3333, goalDeviationPercent(hrGoal, 152, null, null)!!, 0.01)
        assertEquals(10.0, goalDeviationPercent(hrGoal, 165, null, null)!!, 0.01)
        // Ниже нижней границы 130: 120 — 7,7% от 130.
        assertEquals(7.692, goalDeviationPercent(hrGoal, 120, null, null)!!, 0.01)
        // Внутри цели — ноль, без данных — null.
        assertEquals(0.0, goalDeviationPercent(hrGoal, 140, null, null)!!, 0.01)
        assertNull(goalDeviationPercent(hrGoal, null, null, null))
        // Темп: медленнее потолка 360 на 6 сек — 1,67%.
        assertEquals(1.6667, goalDeviationPercent(paceGoal, null, 366, null)!!, 0.01)
        // Скорость: ниже нижней границы 8 на 0,4 — 5%.
        assertEquals(5.0, goalDeviationPercent(speedGoal, null, null, 7.6f)!!, 0.01)
        assertNull(goalDeviationPercent(speedGoal, null, null, Float.NaN))
    }

    @Test
    fun customPhrasesAreUsedForGuidanceAndGoalAnnouncement() {
        val phrases = com.example.pulse.workout.GuidancePhrases(hrTooFast = "too fast!")
        assertEquals(
            "too fast!",
            WorkoutGuidance.forGoal(hrGoal, 170, null, phrases = phrases).text
        )
        val goalPhrases = com.example.pulse.workout.IntervalGoalPhrases(
            currentHrTemplate = "HR %1\$d target %2\$d-%3\$d",
            fallbackHrTemplate = "HR %1\$d-%2\$d"
        )
        assertEquals(
            "HR 162 target 130-150",
            intervalGoalAnnouncement(hrGoal, 162, null, null, goalPhrases)
        )
        assertEquals(
            "HR 130-150",
            intervalGoalAnnouncement(hrGoal, null, null, null, goalPhrases)
        )
    }

    @Test
    fun intervalAnnouncementPrefixesCurrentHeartRate() {
        assertEquals(
            "Текущий пульс 162, а цель 130–150",
            intervalGoalAnnouncement(hrGoal, currentBpm = 162, currentPaceSecPerKm = null, currentSpeedKmh = null)
        )
        assertEquals(
            "Текущий пульс 120, а цель 130–150",
            intervalGoalAnnouncement(hrGoal, currentBpm = 120, currentPaceSecPerKm = null, currentSpeedKmh = null)
        )
    }

    @Test
    fun intervalAnnouncementPrefixesCurrentPaceAndSpeed() {
        assertEquals(
            "Текущий темп 6 30, а цель 5 00–6 00",
            intervalGoalAnnouncement(paceGoal, currentBpm = null, currentPaceSecPerKm = 390, currentSpeedKmh = null)
        )
        assertEquals(
            "Текущая скорость 12.5, а цель 8–10",
            intervalGoalAnnouncement(speedGoal, currentBpm = null, currentPaceSecPerKm = null, currentSpeedKmh = 12.5f)
        )
        assertEquals(
            "Текущая скорость 9, а цель 8–10",
            intervalGoalAnnouncement(speedGoal, currentBpm = null, currentPaceSecPerKm = null, currentSpeedKmh = 9f)
        )
    }

    @Test
    fun intervalAnnouncementWithoutFreshValueFallsBackToGoalOnly() {
        assertEquals(
            "Пульс 130–150",
            intervalGoalAnnouncement(hrGoal, currentBpm = null, currentPaceSecPerKm = null, currentSpeedKmh = null)
        )
        assertEquals(
            "Пульс 130–150",
            intervalGoalAnnouncement(hrGoal, currentBpm = -5, currentPaceSecPerKm = null, currentSpeedKmh = null)
        )
        assertEquals(
            "Темп 5:00–6:00",
            intervalGoalAnnouncement(paceGoal, currentBpm = null, currentPaceSecPerKm = 0, currentSpeedKmh = null)
        )
        assertEquals(
            "Скорость 8,0–10,0",
            intervalGoalAnnouncement(speedGoal, currentBpm = null, currentPaceSecPerKm = null, currentSpeedKmh = Float.NaN)
        )
    }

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