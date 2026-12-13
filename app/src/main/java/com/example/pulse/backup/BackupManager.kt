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
        } ?: return RestoreResult(false, 0, settings.localizedString(com.example.pulse.R.string.backup_err_not_ritm))
        val workouts = content.workouts
        if (workouts != null && !repository.validateJson(workouts)) {
            return RestoreResult(false, 0, settings.localizedString(com.example.pulse.R.string.backup_err_workouts_damaged))
        }
        if (content.settings?.let { !settings.validateJson(it) } == true) {
            return RestoreResult(false, 0, settings.localizedString(com.example.pulse.R.string.backup_err_settings_damaged))
        }
        if (content.recordings.any { !store.validateImport(it.name, it.text) }) {
            return RestoreResult(false, 0, settings.localizedString(com.example.pulse.R.string.backup_err_history_damaged))
        }
        return try {
            val added = store.importFiles(
                content.recordings.map { it.name to it.text },
                commit = {
                if (workouts != null) {
                    check(repository.importJson(workouts) {
                        content.settings?.let { settings.importJson(it) }
                    }) { settings.localizedString(com.example.pulse.R.string.backup_err_apply_failed) }
                } else {
                    content.settings?.let { settings.importJson(it) }
                }
                },
                validate = false
            )
            RestoreResult(true, added, scope = content.scope)
        } catch (error: Exception) {
            val message = if (error.suppressed.isEmpty()) {
                settings.localizedString(com.example.pulse.R.string.backup_err_restore_failed)
            } else {
                settings.localizedString(com.example.pulse.R.string.backup_err_restore_partial)
            }
            RestoreResult(false, 0, message)
        }
    }
}
