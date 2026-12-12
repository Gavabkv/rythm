package com.example.pulse.workout

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportNaming {

    private const val FALLBACK = "Тренировка"
    private val illegal = Regex("[\\\\/:*?\"<>|]")

    fun displayName(workoutName: String): String = workoutName
        .filter { it.code >= 0x20 && it.code != 0x7F }
        .trim()
        .replace(Regex("\\s+"), " ")
        .ifBlank { FALLBACK }

    fun title(workoutName: String): String = displayName(workoutName)
        .replace(illegal, "_")
        .trim()

    fun fileName(workoutName: String, startedAt: Long, extension: String): String {
        val stamp = SimpleDateFormat("dd.MM.yyyy HH-mm", Locale.getDefault()).format(Date(startedAt))
        return "${title(workoutName)} $stamp.$extension"
    }

    fun trackName(workoutName: String, startedAt: Long): String {
        val stamp = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(startedAt))
        return "${displayName(workoutName)} — $stamp"
    }

    /** Имя файла плана тренировки при передаче: «Интервалы.json». */
    fun planFileName(workoutName: String): String = "${title(workoutName)}.json"
}
