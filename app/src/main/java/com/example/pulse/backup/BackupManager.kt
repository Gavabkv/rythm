package com.example.pulse.backup

import com.example.pulse.settings.AppSettings
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.WorkoutRepository
import java.io.InputStream
import java.io.OutputStream

/**
 * Резервная копия данных приложения. Методы синхронные — вызывать на IO-потоке.
 * Копия может содержать всё, только настройки или только тренировки; при восстановлении
 * состав определяется по самой копии. Настройки и планы заменяются, записи истории добавляются.
 */
class BackupManager(
    private val settings: AppSettings,
    private val repository: WorkoutRepository,
    private val store: WorkoutRecordingStore
) {

    data class RestoreResult(
        val ok: Boolean,
        val recordingsAdded: Int,
        val error: String? = null,
        val scope: BackupScope? = null
    )

    fun writeTo(out: OutputStream, scope: BackupScope = BackupScope.ALL) {
        val withSettings = scope != BackupScope.WORKOUTS
        val withWorkouts = scope != BackupScope.SETTINGS
        val recordings = if (withWorkouts) {
            store.exportFiles().map { file -> BackupRecording(file.name, file.readText()) }
        } else {
            emptyList()
        }
        BackupFormat.write(
            out,
            if (withSettings) settings.exportJson() else null,
            if (withWorkouts) repository.exportJson() else null,
            recordings
        )
    }

    fun readFrom(input: InputStream): RestoreResult {
        val content = try {
            runCatching { BackupFormat.read(input) }.getOrNull()
        } catch (_: OutOfMemoryError) {
            // Большая/распакованная с высоким сжатием копия: честная ошибка вместо падения.
            null
        } ?: return RestoreResult(false, 0, "Файл не является резервной копией Ритм")
        val workouts = content.workouts
        if (workouts != null && !repository.validateJson(workouts)) {
            return RestoreResult(false, 0, "Планы тренировок в копии повреждены — ничего не изменено")
        }
        if (content.settings?.let { !settings.validateJson(it) } == true) {
            return RestoreResult(false, 0, "Настройки в копии повреждены — ничего не изменено")
        }
        if (content.recordings.any { !store.validateImport(it.name, it.text) }) {
            return RestoreResult(false, 0, "Записи истории в копии повреждены — ничего не изменено")
        }
        return try {
            val added = store.importFiles(
                content.recordings.map { it.name to it.text },
                commit = {
                if (workouts != null) {
                    check(repository.importJson(workouts) {
                        content.settings?.let { settings.importJson(it) }
                    }) { "Не удалось сохранить восстановленные данные" }
                } else {
                    content.settings?.let { settings.importJson(it) }
                }
                },
                validate = false
            )
            RestoreResult(true, added, scope = content.scope)
        } catch (error: Exception) {
            val message = if (error.suppressed.isEmpty()) {
                "Не удалось восстановить копию. Проверьте свободное место; изменения отменены."
            } else {
                "Восстановление прервано; не все изменения удалось отменить. Исходная копия не изменена."
            }
            RestoreResult(false, 0, message)
        }
    }
}
