package com.example.pulse

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.pulse.backup.BackupManager
import com.example.pulse.backup.BackupScope
import com.example.pulse.workout.ExportNaming
import com.example.pulse.workout.Workout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

data class RunnerState(
    val workout: Workout,
    val index: Int,
    val intervalStartedAt: Long,
    val startedAt: Long,
    val finished: Boolean,
    val finishedAt: Long? = null,
    val paused: Boolean = false,
    val autoPaused: Boolean = false,
    val pausedMs: Long = 0L,
    val pausedAt: Long? = null
)

sealed interface RecordingState {
    data object Idle : RecordingState
    data class Prompt(val samples: Int) : RecordingState
    data object Saved : RecordingState
    data object Discarded : RecordingState
}

/** Тонкая обёртка над [WorkoutEngine]: вся логика живёт в скоупе приложения. */
class WorkoutsViewModel(
    app: Application,
    pulse: PulseViewModel
) : AndroidViewModel(app) {

    private val engine = (app as PulseApplication).workoutEngine

    val workouts get() = engine.workouts
    val runner get() = engine.runner
    val now get() = engine.now
    val stats get() = engine.stats
    val track get() = engine.track
    val recording get() = engine.recording
    val saving get() = engine.saving
    val recordingError get() = engine.recordingError
    val plansSaveError get() = engine.plansSaveError
    val zoneTimes get() = engine.zoneTimes
    val recoveredRecordings get() = engine.recoveredRecordings
    val ttsStatus get() = engine.ttsStatus

    fun save(workout: Workout) {
        viewModelScope.launch {
            engine.save(workout)
            engine.awaitPersisted()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            engine.delete(id)
            engine.awaitPersisted()
        }
    }

    fun start(workout: Workout) = engine.start(workout)

    fun togglePause() = engine.togglePause()

    fun saveRecording() = engine.saveRecording()

    fun discardRecording() = engine.discardRecording()

    fun advance() = engine.advance()

    fun finish() = engine.finish()

    fun exit() = engine.exit()

    fun dismissRecoveredRecordings() = engine.dismissRecoveredRecordings()

    private var exportPlanBusy = false

    /** Готовит файл с планом тренировки для системного диалога «Поделиться». */
    fun exportPlan(workout: Workout, onReady: (Intent?) -> Unit) {
        if (exportPlanBusy) return
        exportPlanBusy = true
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                    val cutoff = System.currentTimeMillis() - EXPORT_TTL_MS
                    dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
                    val file = File(dir, ExportNaming.planFileName(workout.name, engine.settings.localizedString(com.example.pulse.R.string.ui_trenirovka)))
                    file.writeText(engine.exportWorkoutJson(workout))
                    val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, file.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }.getOrNull()
            }
            exportPlanBusy = false
            onReady(intent)
        }
    }

    /** Добавляет планы из файла; null — файл не распознан. */
    fun importWorkout(input: InputStream, onDone: (List<String>?) -> Unit) {
        viewModelScope.launch {
            val names = withContext(Dispatchers.IO) {
                runCatching {
                    // Читаем не больше лимита: огромный файл не должен попасть в память целиком.
                    val text = input.use { stream ->
                        val buffer = ByteArray(IMPORT_MAX_BYTES + 1)
                        var read = 0
                        while (read < buffer.size) {
                            val count = stream.read(buffer, read, buffer.size - read)
                            if (count < 0) break
                            read += count
                        }
                        if (read > IMPORT_MAX_BYTES) null else String(buffer, 0, read, Charsets.UTF_8)
                    }
                    text?.let {
                        val names = engine.importWorkoutsJson(it)
                        engine.awaitPersisted()
                        names
                    }
                }.getOrNull()
            }
            onDone(names)
        }
    }

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    fun createBackup(
        out: OutputStream,
        scope: BackupScope = BackupScope.ALL,
        onDone: (Boolean) -> Unit
    ) {
        if (_backupBusy.value) {
            // Не оставляем открытый стрим вызывающему: иначе утечка FD и пустой файл в SAF.
            runCatching { out.close() }
            onDone(false)
            return
        }
        _backupBusy.value = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { out.use { engine.createBackup(it, scope) } }.isSuccess
            }
            _backupBusy.value = false
            onDone(ok)
        }
    }

    fun restoreBackup(input: InputStream, onDone: (BackupManager.RestoreResult) -> Unit) {
        if (_backupBusy.value) {
            runCatching { input.close() }
            onDone(BackupManager.RestoreResult(false, 0, engine.settings.localizedString(com.example.pulse.R.string.vm_operation_busy)))
            return
        }
        _backupBusy.value = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { input.use { engine.restoreBackup(it) } }
                    .getOrElse { BackupManager.RestoreResult(false, 0, engine.settings.localizedString(com.example.pulse.R.string.vm_restore_corrupt)) }
            }
            _backupBusy.value = false
            onDone(result)
        }
    }

    companion object {
        const val SPEED_MAX_AGE_MS = WorkoutEngine.SPEED_MAX_AGE_MS
        private const val IMPORT_MAX_BYTES = 1_000_000
        private const val EXPORT_TTL_MS = 24 * 60 * 60 * 1000L

        fun factory(app: Application, pulse: PulseViewModel): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WorkoutsViewModel(app, pulse) as T
            }
    }
}