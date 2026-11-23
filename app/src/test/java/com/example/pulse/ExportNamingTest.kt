package com.example.pulse

import com.example.pulse.workout.ExportNaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportNamingTest {

    @Test
    fun fileNameHasReadableDateInsteadOfTimestamp() {
        val name = ExportNaming.fileName("Запись", 0L, "gpx")
        assertTrue(name, Regex("^Запись \\d{2}\\.\\d{2}\\.\\d{4} \\d{2}-\\d{2}\\.gpx$").matches(name))
    }

    @Test
    fun fileNameSanitizesForbiddenCharacters() {
        assertEquals("a_b_c__", ExportNaming.title("a/b:c*?"))
        assertEquals("Интервалы 5х400", ExportNaming.title("  Интервалы   5х400  "))
    }

    @Test
    fun blankNameFallsBackToTraining() {
        assertTrue(ExportNaming.fileName("   ", 0L, "gpx").startsWith("Тренировка "))
    }

    @Test
    fun trackNameIncludesWorkoutNameAndDate() {
        val name = ExportNaming.trackName("Интервалы", 0L)
        assertTrue(name, Regex("^Интервалы — \\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}$").matches(name))
    }

    @Test
    fun planFileNameIsReadableAndSafe() {
        assertEquals("Интервалы 8х400.json", ExportNaming.planFileName("  Интервалы   8х400 "))
        assertEquals("a_b_.json", ExportNaming.planFileName("a/b:"))
    }
}
