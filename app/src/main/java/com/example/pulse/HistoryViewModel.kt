package com.example.pulse

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulse.settings.AppSettings
import com.example.pulse.workout.ExportNaming
import com.example.pulse.workout.FitExport
import com.example.pulse.workout.GpxExport
import com.example.pulse.workout.SavedRecording
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.WorkoutStatsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Элемент списка истории: только метаданные и сводка, сэмплы в память не тянем. */
data class HistoryEntry(
    val file: File,
    val workoutName: String,
    val startedAt: Long,
    val finishedAt: Long,
    val periodMs: Long,
    val sampleCount: Int,
    val hasGps: Boolean,
    val hasAccel: Boolean,
    val stats: WorkoutStatsSnapshot
)

class HistoryViewModel(application: Application) : AndroidViewModel(application) {

    private val store = WorkoutRecordingStore(application)
    private val settings = AppSettings(application)

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private var refreshJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        // Отменяем предыдущий запуск: параллельные summaries() могут завершиться
        // не по порядку, и старая выборка перезапишет новую.
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _entries.value = withContext(Dispatchers.IO) {
                store.summaries().map { s ->
                    HistoryEntry(
                        file = s.file,
                        workoutName = s.workoutName,
                        startedAt = s.startedAt,
                        finishedAt = s.finishedAt,
                        periodMs = s.periodMs,
                        sampleCount = s.sampleCount,
                        hasGps = s.hasGps,
                        hasAccel = s.hasAccel,
                        stats = s.stats
                    )
                }
            }
            _loaded.value = true
        }
    }

    suspend fun loadRecording(entry: HistoryEntry): SavedRecording? =
        withContext(Dispatchers.IO) { store.load(entry.file) }

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteRecording(entry.file) }
            // Обновление запускаем только после удаления: иначе список может
            // вернуть удалённую запись из параллельного summaries().
            refresh()
        }
    }

    fun exportGpx(entry: HistoryEntry, onReady: (Intent?) -> Unit) {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                val recording = store.load(entry.file) ?: return@withContext null
                val gpx = GpxExport.toGpx(recording, settings.gpxExportOptions(), settings.localizedString(com.example.pulse.R.string.app_name)) ?: return@withContext null
                runCatching {
                    share(entry, "gpx", "application/gpx+xml") { it.writeText(gpx) }
                }.getOrNull()
            }
            _exporting.value = false
            onReady(intent)
        }
    }

    fun exportFit(entry: HistoryEntry, onReady: (Intent?) -> Unit) {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                val recording = store.load(entry.file) ?: return@withContext null
                val fit = FitExport.toFit(recording) ?: return@withContext null
                runCatching {
                    share(entry, "fit", "application/vnd.ant.fit") { it.writeBytes(fit) }
                }.getOrNull()
            }
            _exporting.value = false
            onReady(intent)
        }
    }

    fun exportAccel(entry: HistoryEntry, onReady: (Intent?) -> Unit) {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                val source = store.accelFile(entry.file)
                if (!source.isFile) return@withContext null
                runCatching {
                    share(entry, "accel.csv", "text/csv") { target ->
                        source.copyTo(target, overwrite = true)
                    }
                }.getOrNull()
            }
            _exporting.value = false
            onReady(intent)
        }
    }

    private fun share(entry: HistoryEntry, extension: String, mime: String, write: (File) -> Unit): Intent {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        pruneExports(dir)
        val file = File(dir, ExportNaming.fileName(
                entry.workoutName, entry.startedAt, extension,
                settings.localizedString(com.example.pulse.R.string.ui_trenirovka)
            ))
        write(file)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun pruneExports(dir: File) {
        val cutoff = System.currentTimeMillis() - EXPORT_TTL_MS
        dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    companion object {
        private const val EXPORT_TTL_MS = 24 * 60 * 60 * 1000L
    }
}