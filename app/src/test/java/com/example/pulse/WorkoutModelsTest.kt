package com.example.pulse

import com.example.pulse.workout.Goal
import com.example.pulse.workout.Interval
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.quickRecordingWorkout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutModelsTest {

    private fun interval(name: String) = Interval(name, name, 60, null)

    @Test
    fun repeatsExpandIntervalsInOrder() {
        val workout = Workout(
            "id",
            "Тест",
            listOf(WorkoutBlock(3, listOf(interval("A"), interval("B"))))
        )
        assertEquals(listOf("A", "B", "A", "B", "A", "B"), workout.intervals.map { it.name })
    }

    @Test
    fun repeatInfoTracksCurrentRepeat() {
        val workout = Workout(
            "id",
            "Тест",
            listOf(WorkoutBlock(3, listOf(interval("A"), interval("B"))))
        )
        assertEquals(1 to 3, workout.repeatInfo(0))
        assertEquals(1 to 3, workout.repeatInfo(1))
        assertEquals(2 to 3, workout.repeatInfo(2))
        assertEquals(3 to 3, workout.repeatInfo(5))
        assertNull(workout.repeatInfo(6))
    }

    @Test
    fun repeatInfoSkipsNonRepeatingBlocks() {
        val workout = Workout(
            "id",
            "Тест",
            listOf(
                WorkoutBlock(1, listOf(interval("Разминка"))),
                WorkoutBlock(4, listOf(interval("Быстро"), interval("Медленно"))),
                WorkoutBlock(1, listOf(interval("Заминка")))
            )
        )
        assertEquals(10, workout.intervals.size)
        assertNull(workout.repeatInfo(0))
        assertEquals(1 to 4, workout.repeatInfo(1))
        assertEquals(1 to 4, workout.repeatInfo(2))
        assertEquals(4 to 4, workout.repeatInfo(8))
        assertNull(workout.repeatInfo(9))
    }

    @Test
    fun goalsSurviveExpansion() {
        val fast = Interval("f", "Быстро", 30, Goal.Speed(14f, 16f))
        val workout = Workout("id", "Тест", listOf(WorkoutBlock(2, listOf(fast))))
        assertEquals(listOf(fast, fast), workout.intervals)
    }

    @Test
    fun quickRecordingIsSingleEndlessIntervalWithoutGoal() {
        val workout = quickRecordingWorkout()
        assertEquals("Свободная запись", workout.name)
        assertEquals(1, workout.intervals.size)
        val interval = workout.intervals.single()
        assertNull(interval.durationSeconds)
        assertNull(interval.goal)
        assertNull(workout.repeatInfo(0))
    }
}