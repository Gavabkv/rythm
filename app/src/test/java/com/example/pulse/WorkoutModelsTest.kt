package com.example.pulse

import com.example.pulse.workout.Goal
import com.example.pulse.workout.Interval
import com.example.pulse.workout.describe
import com.example.pulse.workout.durationDescription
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
    fun repeatAnnouncementOnlyOnFirstIntervalOfRepeatedBlock() {
        val workout = Workout(
            "id",
            "Тест",
            listOf(
                WorkoutBlock(1, listOf(interval("Разминка"))),
                WorkoutBlock(5, listOf(interval("Быстро"), interval("Медленно"))),
                WorkoutBlock(1, listOf(interval("Заминка")))
            )
        )
        // не повторяемый блок / заминка
        assertNull(workout.repeatAnnouncement(0))
        assertNull(workout.repeatAnnouncement(workout.intervals.size - 1))
        // X = первый интервал блока с repeat>1
        assertEquals("первый из пяти", workout.repeatAnnouncement(1))
        assertEquals("второй из пяти", workout.repeatAnnouncement(3))
        assertEquals("третий из пяти", workout.repeatAnnouncement(5))
        assertEquals("последний", workout.repeatAnnouncement(9))
        // внутри цикла (не первый интервал блока) позиция не дублируется
        assertNull(workout.repeatAnnouncement(2))
        assertNull(workout.repeatAnnouncement(4))
        assertNull(workout.repeatAnnouncement(10))
    }

    @Test
    fun repeatAnnouncementSingleIntervalBlock() {
        val workout = Workout("id", "Тест", listOf(WorkoutBlock(3, listOf(interval("Отрезок")))))
        assertEquals("первый из трёх", workout.repeatAnnouncement(0))
        assertEquals("второй из трёх", workout.repeatAnnouncement(1))
        assertEquals("последний", workout.repeatAnnouncement(2))
        assertNull(workout.repeatAnnouncement(3))
    }

    @Test
    fun repeatAnnouncementAcceptsCustomFormatter() {
        val workout = Workout("id", "T", listOf(WorkoutBlock(5, listOf(interval("A")))))
        assertEquals(
            "2 of 5",
            workout.repeatAnnouncement(1, formatRepeat = { cycle, total -> "$cycle of $total" }, lastWord = "last")
        )
        assertEquals(
            "last",
            workout.repeatAnnouncement(4, formatRepeat = { cycle, total -> "$cycle of $total" }, lastWord = "last")
        )
    }

    @Test
    fun goalsSurviveExpansion() {
        val fast = Interval("f", "Быстро", 30, Goal.Speed(14f, 16f))
        val workout = Workout("id", "Тест", listOf(WorkoutBlock(2, listOf(fast))))
        assertEquals(listOf(fast, fast), workout.intervals)
    }

    @Test
    fun goalDescribeFormatsAllKinds() {
        assertEquals("Пульс 120–140 уд/мин", Goal.HeartRate(120, 140).describe())
        assertEquals("Пульс 120–140", Goal.HeartRate(120, 140).describe(withUnits = false))
        assertEquals("Темп 5:00–6:00 /км", Goal.Pace(300, 360).describe())
        assertEquals("Скорость 8,0–10,0 км/ч", Goal.Speed(8f, 10f).describe())
        assertEquals("Скорость 8,0–10,0", Goal.Speed(8f, 10f).describe(withUnits = false))
    }

    @Test
    fun intervalDurationDescriptionBothKinds() {
        assertEquals("Длительность 1:30", Interval("i", "Бег", 90, null).durationDescription())
        assertEquals("До нажатия кнопки", Interval("i", "Бег", null, null).durationDescription())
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