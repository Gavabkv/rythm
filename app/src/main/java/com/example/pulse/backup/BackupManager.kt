package com.example.pulse.backup

import com.example.pulse.settings.AppSettings
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.WorkoutRepository
import java.io.InputStream
import java.io.OutputStream

/**
 * Резервная копия всех данных приложения. Методы синхронные — вызывать на IO-потоке.
 * Восстановление: планы и настройки заменяются, записи истории добавляются к существующим.
 */
class BackupManager(
    private val settings: AppSettings,
    private val repository: WorkoutRepository,
    private val store: WorkoutRecordingStore
) {

    data class RestoreResult(val ok: Boolean, val recordingsAdded: Int, val error: String? = null)

    fun writeTo(out: OutputStream) {
        val recordings = store.exportFiles().map { file ->
            BackupRecording(file.name, file.readText())
        }
        BackupFormat.write(out, settings.exportJson(), repository.exportJson(), recordings)
    }

    fun readFrom(input: InputStream): RestoreResult {
        val content = runCatching { BackupFormat.read(input) }.getOrNull()
            ?: return RestoreResult(false, 0, "Файл не является резервной копией Ритм")
        if (!repository.validateJson(content.workouts)) {
            return RestoreResult(false, 0, "Планы тренировок в копии повреждены — ничего не изменено")
        }
        if (content.settings?.let { !settings.validateJson(it) } == true) {
            return RestoreResult(false, 0, "Настройки в копии повреждены — ничего не изменено")
        }
        if (content.recordings.any { !store.validateImport(it.name, it.text) }) {
            return RestoreResult(false, 0, "Записи истории в копии повреждены — ничего не изменено")
        }
        return try {
            val added = store.importFiles(content.recordings.map { it.name to it.text }) {
                check(repository.importJson(content.workouts) {
                    content.settings?.let { settings.importJson(it) }
                }) { "Не удалось сохранить восстановленные данные" }
            }
            RestoreResult(true, added)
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