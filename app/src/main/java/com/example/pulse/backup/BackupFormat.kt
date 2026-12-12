package com.example.pulse.backup

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupRecording(val name: String, val text: String)

/** Что именно лежит в резервной копии. Определяется по составу файлов. */
enum class BackupScope { ALL, SETTINGS, WORKOUTS }

data class BackupContent(
    val settings: JSONObject?,
    val workouts: String?,
    val recordings: List<BackupRecording>,
    val scope: BackupScope
)

// ZIP-копия: manifest.json, settings.json, workouts.json и записи в recordings/.
// В копии только настроек нет workouts.json, в копии только тренировок — settings.json.
object BackupFormat {

    const val APP_ID = "ritm"
    const val VERSION = 1

    private const val MAX_ENTRIES = 5000

    // Содержимое копии целиком держится в памяти строками, поэтому общий лимит
    // держим с запасом под пик (bytes + String + список): 128 МБ распакованного.
    private const val MAX_TOTAL_BYTES = 128L * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 64L * 1024
    private const val MAX_SETTINGS_BYTES = 1024L * 1024
    private const val MAX_WORKOUTS_BYTES = 16L * 1024 * 1024
    private const val MAX_RECORDING_BYTES = 32L * 1024 * 1024

    fun write(
        out: OutputStream,
        settings: JSONObject?,
        workouts: String?,
        recordings: List<BackupRecording>
    ) {
        require(settings != null || workouts != null) { "Пустая резервная копия" }
        val scope = when {
            settings != null && workouts != null -> BackupScope.ALL
            settings != null -> BackupScope.SETTINGS
            else -> BackupScope.WORKOUTS
        }
        ZipOutputStream(out.buffered()).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry(
                "manifest.json",
                JSONObject()
                    .put("app", APP_ID)
                    .put("version", VERSION)
                    .put("scope", scope.name.lowercase())
                    .put("createdAt", System.currentTimeMillis())
                    .toString().toByteArray(Charsets.UTF_8)
            )
            settings?.let { entry("settings.json", it.toString().toByteArray(Charsets.UTF_8)) }
            workouts?.let { entry("workouts.json", it.toByteArray(Charsets.UTF_8)) }
            if (workouts != null) {
                for (recording in recordings) {
                    entry("recordings/${recording.name}", recording.text.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    fun read(input: InputStream): BackupContent? {
        var manifestOk = false
        var settings: JSONObject? = null
        var workouts: String? = null
        val recordings = ArrayList<BackupRecording>()
        var totalBytes = 0L
        var entryCount = 0
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entryCount > MAX_ENTRIES) return null
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (!isSafeName(name)) return null
                    val remaining = MAX_TOTAL_BYTES - totalBytes
                    val cap = when {
                        name == "manifest.json" -> MAX_MANIFEST_BYTES
                        name == "settings.json" -> MAX_SETTINGS_BYTES
                        name == "workouts.json" -> MAX_WORKOUTS_BYTES
                        name.startsWith("recordings/") -> MAX_RECORDING_BYTES
                        else -> -1L
                    }
                    if (cap < 0L) {
                        // Неизвестная запись: пропускаем без загрузки в память,
                        // но в общий бюджет по распаковке она входит.
                        val skipped = discardCapped(zip, remaining) ?: return null
                        totalBytes += skipped
                        continue
                    }
                    val bytes = readCapped(zip, minOf(cap, remaining)) ?: return null
                    totalBytes += bytes.size
                    val text = String(bytes, Charsets.UTF_8)
                    when {
                        name == "manifest.json" -> {
                            val manifest = runCatching { JSONObject(text) }.getOrNull() ?: return null
                            if (manifest.optString("app") != APP_ID) return null
                            if (manifest.optInt("version", -1) !in 1..VERSION) return null
                            manifestOk = true
                        }
                        name == "settings.json" -> {
                            settings = runCatching { JSONObject(text) }.getOrNull() ?: return null
                        }
                        name == "workouts.json" -> workouts = text
                        name.startsWith("recordings/") -> {
                            val fileName = name.removePrefix("recordings/")
                            if (fileName.endsWith(".json") && isSafeName(fileName)) {
                                recordings.add(BackupRecording(fileName, text))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Усечённый/битый ZIP (CRC, конец потока посреди записи и т.п.).
            return null
        }
        if (!manifestOk) return null
        if (settings == null && workouts == null) return null
        // Записи истории без списка планов — повреждённая копия.
        if (workouts == null && recordings.isNotEmpty()) return null
        val scope = when {
            settings != null && workouts != null -> BackupScope.ALL
            settings != null -> BackupScope.SETTINGS
            else -> BackupScope.WORKOUTS
        }
        return BackupContent(settings, workouts, recordings, scope)
    }

    /** Пропускает запись потока, считая байты, но не накапливая их в памяти. */
    private fun discardCapped(input: InputStream, limit: Long): Long? {
        val chunk = ByteArray(8192)
        var read = 0L
        while (true) {
            val n = input.read(chunk)
            if (n == -1) break
            read += n
            if (read > limit) return null
        }
        return read
    }

    private fun readCapped(input: InputStream, limit: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var read = 0L
        while (true) {
            val n = input.read(chunk)
            if (n == -1) break
            read += n
            if (read > limit) return null
            out.write(chunk, 0, n)
        }
        return out.toByteArray()
    }

    private fun isSafeName(name: String): Boolean =
        name.isNotEmpty() && !name.startsWith("/") && !name.contains("..") && !name.contains('\\')
}
