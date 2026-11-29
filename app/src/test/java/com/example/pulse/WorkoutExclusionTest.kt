package com.example.pulse

import com.example.pulse.workout.Interval
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.canToggleExclusion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TODO#1: блоки разминки/заминки (`excludedFromStats`) и правила иконки «не учитывать». */
class WorkoutExclusionTest {

    private fun interval(name: String) = Interval(name, name, 60, null)
    private fun block(repeat: Int, name: String, excluded: Boolean = false) =
        WorkoutBlock(repeat, listOf(interval(name)), excluded)

    // ---------- модель ----------

    @Test
    fun excludedDefaultsFalse() {
        assertFalse(WorkoutBlock(1, listOf(interval("x"))).excludedFromStats)
    }

    @Test
    fun isExcludedFromStatsUsesBlockOfIntervalWithRepeats() {
        val w = Workout(
            "id", "T",
            listOf(
                block(1, "Разминка", excluded = true),
                block(3, "Работа"),
                block(1, "Заминка", excluded = true)
            )
        )
        // flattened: [Разминка][Работа x3][Заминка]
        assertTrue(w.isExcludedFromStats(0))
        assertFalse(w.isExcludedFromStats(1))
        assertFalse(w.isExcludedFromStats(2))
        assertFalse(w.isExcludedFromStats(3))
        assertTrue(w.isExcludedFromStats(4))
        // повторы блока наследуют пометку
        val repeated = Workout("id", "T", listOf(block(3, "X", excluded = true)))
        assertTrue(repeated.isExcludedFromStats(0))
        assertTrue(repeated.isExcludedFromStats(1))
        assertTrue(repeated.isExcludedFromStats(2))
        assertNull(w.blockOf(99))
    }

    // ---------- иконка «не учитывать» ----------

    @Test
    fun noIconForSingleBlock() {
        assertFalse(canToggleExclusion(listOf(false), 0))
        assertFalse(canToggleExclusion(listOf(true), 0))
    }

    @Test
    fun twoBlocksBothThenOne() {
        // при двух — у обоих; после пометки одного у второго исчезает
        assertTrue(canToggleExclusion(listOf(false, false), 0))
        assertTrue(canToggleExclusion(listOf(false, false), 1))
        assertTrue(canToggleExclusion(listOf(true, false), 0))   // снять пометку
        assertFalse(canToggleExclusion(listOf(true, false), 1))  // не останется учитываемых
        assertTrue(canToggleExclusion(listOf(false, true), 1))
        assertFalse(canToggleExclusion(listOf(false, true), 0))
    }

    @Test
    fun onlyLeadingAndTrailingNotMiddle() {
        // n=4: первый и последний ещё не исключённые
        assertTrue(canToggleExclusion(listOf(false, false, false, false), 0))
        assertTrue(canToggleExclusion(listOf(false, false, false, false), 3))
        assertFalse(canToggleExclusion(listOf(false, false, false, false), 1))
        assertFalse(canToggleExclusion(listOf(false, false, false, false), 2))
        // пометили первый — иконка у второго; последний/предпоследний
        assertTrue(canToggleExclusion(listOf(true, false, false, false), 1))
        assertTrue(canToggleExclusion(listOf(true, false, false, false), 3))
        assertTrue(canToggleExclusion(listOf(true, false, false, false), 0)) // снять
        assertFalse(canToggleExclusion(listOf(true, false, false, false), 2))
        assertTrue(canToggleExclusion(listOf(false, false, false, true), 2))
        // можно доисключить край до одного учитываемого
        assertTrue(canToggleExclusion(listOf(true, false, false, true), 1))
        assertTrue(canToggleExclusion(listOf(true, false, false, true), 2))
        // выделенный оставшийся учитываемый нельзя исключить (не останется ни одного)
        assertFalse(canToggleExclusion(listOf(true, true, false, true), 2))
    }

    @Test
    fun cannotExcludeEverything() {
        // всё исключить нельзя: должен остаться хотя бы один учитываемый блок
        assertFalse(canToggleExclusion(listOf(true, false), 1))
        assertFalse(canToggleExclusion(listOf(true, true, false), 2))
        assertFalse(canToggleExclusion(listOf(true, false, true), 1))
        // а исключить при наличии ещё одного учитываемого — можно
        assertTrue(canToggleExclusion(listOf(true, false, false), 1))
    }
}
