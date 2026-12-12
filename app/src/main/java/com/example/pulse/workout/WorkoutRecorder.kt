package com.example.pulse.workout

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordedSample(
    val elapsedMs: Long,
    val hr: Int?,
    val latitude: Double?,
    val longitude: Double?,
    val speedKmh: Float?,
    val cadence: Int? = null,
    val timestampMs: Long? = null,
    /** Температура окружающей среды с датчика телефона, °C. */
    val tempC: Float? = null,
    /** Высота: барометр, а при его отсутствии — GPS, м. */
    val altitudeM: Float? = null
)

data class SavedRecording(
    val file: File,
    val workoutName: String,
    val startedAt: Long,
    val finishedAt: Long,
    val periodMs: Long,
    val samples: List<RecordedSample>
)

data class RecordingSummary(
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

fun encodeSample(sample: RecordedSample): JSONObject {
    val obj = JSONObject().put("t", sample.elapsedMs)
    sample.hr?.let { obj.put("hr", it) }
    sample.latitude?.let { obj.put("lat", it) }
    sample.longitude?.let { obj.put("lon", it) }
    sample.speedKmh?.let { obj.put("speedKmh", it.toDouble()) }
    sample.cadence?.let { obj.put("cadence", it) }
    sample.timestampMs?.let { obj.put("ts", it) }
    sample.tempC?.let { obj.put("tempC", it.toDouble()) }
    sample.altitudeM?.let { obj.put("altM", it.toDouble()) }
    return obj
}

fun decodeSample(obj: JSONObject): RecordedSample {
    val elapsedMs = obj.getLong("t")
    require(elapsedMs >= 0) { "Invalid sample elapsedMs" }
    val hr = if (obj.has("hr")) obj.getInt("hr") else null
    require(hr == null || hr in 0..255) { "Invalid sample hr" }
    val latitude = if (obj.has("lat")) obj.getDouble("lat") else null
    require(latitude == null || (latitude.isFinite() && latitude in -90.0..90.0)) { "Invalid latitude" }
    val longitude = if (obj.has("lon")) obj.getDouble("lon") else null
    require(longitude == null || (longitude.isFinite() && longitude in -180.0..180.0)) { "Invalid longitude" }
    val speedKmh = if (obj.has("speedKmh")) obj.getDouble("speedKmh").toFloat() else null
    require(speedKmh == null || (speedKmh.isFinite() && speedKmh >= 0f)) { "Invalid speedKmh" }
    val cadence = if (obj.has("cadence")) obj.getInt("cadence") else null
    require(cadence == null || cadence in 0..400) { "Invalid cadence" }
    val timestampMs = if (obj.has("ts")) obj.getLong("ts") else null
    require(timestampMs == null || timestampMs > 0) { "Invalid timestampMs" }
    val tempC = if (obj.has("tempC")) obj.getDouble("tempC").toFloat() else null
    require(tempC == null || (tempC.isFinite() && tempC in -90f..60f)) { "Invalid tempC" }
    val altitudeM = if (obj.has("altM")) obj.getDouble("altM").toFloat() else null
    require(altitudeM == null || (altitudeM.isFinite() && altitudeM in -500f..12000f)) { "Invalid altitudeM" }
    return RecordedSample(elapsedMs, hr, latitude, longitude, speedKmh, cadence, timestampMs, tempC, altitudeM)
}

fun encodeRecording(
    workoutName: String,
    startedAt: Long,
    finishedAt: Long,
    periodMs: Long,
    samples: List<RecordedSample>
): String {
    val array = JSONArray()
    for (sample in samples) {
        array.put(encodeSample(sample))
    }
    return JSONObject()
        .put("workout", workoutName)
        .put("startedAt", startedAt)
        .put("finishedAt", finishedAt)
        .put("periodMs", periodMs)
        .put("samples", array)
        .toString()
}

fun decodeRecording(file: File, text: String): SavedRecording {
    val json = JSONObject(text)
    val array = json.getJSONArray("samples")
    val samples = ArrayList<RecordedSample>(array.length())
    for (i in 0 until array.length()) {
        samples.add(decodeSample(array.getJSONObject(i)))
    }
    val startedAt = json.getLong("startedAt")
    val finishedAt = json.getLong("finishedAt")
    val periodMs = json.getLong("periodMs")
    require(startedAt >= 0) { "Invalid startedAt" }
    require(finishedAt >= startedAt) { "Invalid finishedAt" }
    require(periodMs > 0) { "Invalid periodMs" }
    require(samples.zipWithNext().all { (a, b) -> b.elapsedMs >= a.elapsedMs }) { "Samples not monotonic" }
    return SavedRecording(
        file = file,
        workoutName = json.getString("workout"),
        startedAt = startedAt,
        finishedAt = finishedAt,
        periodMs = periodMs,
        samples = samples
    )
}

internal fun atomicWrite(file: File, text: String) {
    val tmp = File.createTempFile(file.name + ".", ".tmp", file.parentFile)
    try {
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        // Синкаем каталог, иначе само переименование может потеряться при потере питания.
        file.parentFile?.let { parent ->
            runCatching { FileOutputStream(parent).use { it.fd.sync() } }.getOrNull()
        }
    } finally {
        tmp.delete()
    }
}

class WorkoutRecordingStore(
    context: Context,
    private val writeRecording: (File, String) -> Unit = ::atomicWrite
) {

    private val dir = File(context.filesDir, "recordings")

    private data class CachedSummary(
        val length: Long,
        val modifiedAt: Long,
        val summary: RecordingSummary
    )

    /** Разбор всех записей дорогой: сводки кэшируем, пока файл не изменился. */
    private val summaryCache = HashMap<String, CachedSummary>()

    val pendingDir: File get() = File(dir, "pending")

    fun save(
        workoutName: String,
        startedAt: Long,
        finishedAt: Long,
        periodMs: Long,
        samples: List<RecordedSample>
    ): File = saveEncoded(
        startedAt,
        encodeRecording(workoutName, startedAt, finishedAt, periodMs, samples)
    )

    @Synchronized
    fun saveEncoded(startedAt: Long, text: String): File {
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(startedAt))
        var file = File(dir, "workout_$stamp.json")
        var suffix = 1
        while (file.exists()) {
            file = File(dir, "workout_${stamp}_${suffix++}.json")
        }
        writeRecording(file, text)
        return file
    }

    @Synchronized
    fun summaries(): List<RecordingSummary> {
        sweepStaleTmpFiles()
        val files = recordingFiles()
        val result = files.mapNotNull { file ->
            val cached = summaryCache[file.name]
            if (cached != null && cached.length == file.length() &&
                cached.modifiedAt == file.lastModified()
            ) {
                // accel.csv появляется после JSON, поэтому наличие проверяем
                // каждый раз, а не берём из кэша.
                return@mapNotNull cached.summary.copy(hasAccel = accelFile(file).isFile)
            }
            val recording = readOrQuarantine(file) ?: return@mapNotNull null
            val summary = RecordingSummary(
                file = file,
                workoutName = recording.workoutName,
                startedAt = recording.startedAt,
                finishedAt = recording.finishedAt,
                periodMs = recording.periodMs,
                sampleCount = recording.samples.size,
                hasGps = recording.samples.any { it.latitude != null && it.longitude != null },
                hasAccel = accelFile(file).isFile,
                stats = recordingStats(recording)
            )
            summaryCache[file.name] = CachedSummary(file.length(), file.lastModified(), summary)
            summary
        }
        val names = files.mapTo(HashSet()) { it.name }
        summaryCache.keys.retainAll(names)
        return result.sortedByDescending { it.startedAt }
    }

    fun load(file: File): SavedRecording? = readOrQuarantine(file)

    /** Рядом с записью лежит сырой лог акселерометра для диагностики каденса. */
    fun accelFile(recordingFile: File): File =
        File(recordingFile.parentFile, recordingFile.nameWithoutExtension + ".accel.csv")

    fun deleteRecording(file: File) {
        file.delete()
        accelFile(file).delete()
    }

    fun exportFiles(): List<File> = recordingFiles()

    /** Добавляет запись из резервной копии; существующие файлы не трогает. */
    fun importFile(name: String, text: String): Boolean {
        if (!name.endsWith(".json") || name.contains('/') || name.contains('\\') || name.contains("..")) {
            return false
        }
        val file = File(dir, name)
        if (file.exists()) return false
        return runCatching {
            decodeRecording(file, text)
            dir.mkdirs()
            atomicWrite(file, text)
            true
        }.getOrDefault(false)
    }

    fun validateImport(name: String, text: String): Boolean =
        name.endsWith(".json") && !name.contains('/') && !name.contains('\\') && !name.contains("..") &&
            runCatching { decodeRecording(File(dir, name), text) }.isSuccess

    @Synchronized
    fun importFiles(
        recordings: List<Pair<String, String>>,
        commit: () -> Unit,
        validate: Boolean = true
    ): Int {
        // validate=false — вызывающий уже декодировал и проверил каждую запись;
        // повторный разбор больших записей заметно дороже и не нужен.
        if (validate) {
            require(recordings.all { (name, text) -> validateImport(name, text) })
        }
        val added = mutableListOf<File>()
        try {
            dir.mkdirs()
            for ((name, text) in recordings) {
                val file = File(dir, name)
                if (file.exists()) {
                    check(file.isFile) { "Место записи занято каталогом: $name" }
                    continue
                }
                writeRecording(file, text)
                added.add(file)
            }
            commit()
            return added.size
        } catch (error: Exception) {
            for (file in added) {
                if (!file.delete()) error.addSuppressed(java.io.IOException("Не удалось отменить импорт ${file.name}"))
            }
            throw error
        }
    }

    /** Убитый посреди записи процесс оставляет .tmp-файлы; сметываем только протухшие,
     * чтобы не тронуть временный файл идущей сейчас записи. */
    private fun sweepStaleTmpFiles() {
        val cutoff = System.currentTimeMillis() - TMP_MAX_AGE_MS
        dir.listFiles { f -> f.isFile && f.name.endsWith(".tmp") }
            ?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    private companion object {
        const val TMP_MAX_AGE_MS = 60 * 60 * 1000L
    }

    private fun recordingFiles(): List<File> =
        (dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: emptyArray()).toList()

    private fun readOrQuarantine(file: File): SavedRecording? =
        runCatching { decodeRecording(file, file.readText()) }.getOrElse {
            // Битый файл не должен молча исчезать из списка — сохраняем его для разбора.
            runCatching { file.renameTo(File(file.parentFile, file.name + ".corrupted")) }
            null
        }
}