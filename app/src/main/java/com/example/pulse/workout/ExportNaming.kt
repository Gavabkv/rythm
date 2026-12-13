package com.example.pulse.workout

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportNaming {

    private const val FALLBACK = "Тренировка"
    private val illegal = Regex("[\\\\/:*?\"<>|]")

    fun displayName(workoutName: String, fallbackName: String = FALLBACK): String = workoutName
        .filter { it.code >= 0x20 && it.code != 0x7F }
        .trim()
        .replace(Regex("\\s+"), " ")
        .ifBlank { fallbackName }

    fun title(workoutName: String, fallbackName: String = FALLBACK): String = displayName(workoutName, fallbackName)
        .replace(illegal, "_")
        .trim()

    fun fileName(
        workoutName: String,
        startedAt: Long,
        extension: String,
        fallbackName: String = FALLBACK
    ): String {
        val stamp = SimpleDateFormat("dd.MM.yyyy HH-mm", Locale.getDefault()).format(Date(startedAt))
        return "${title(workoutName, fallbackName)} $stamp.$extension"
    }

    fun trackName(workoutName: String, startedAt: Long, fallbackName: String = FALLBACK): String {
        val stamp = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(startedAt))
        return "${displayName(workoutName, fallbackName)} — $stamp"
    }

    /** Имя файла плана тренировки при передаче: «Интервалы.json». */
    fun planFileName(workoutName: String, fallbackName: String = FALLBACK): String =
        "${title(workoutName, fallbackName)}.json"
}
