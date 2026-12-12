package com.example.pulse.workout

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Журнал тренировки на диске: переживает убийство процесса.
 * Все методы выполняют IO синхронно — вызывать из одного фонового потока.
 */
data class RecoveredRecording(val workoutName: String, val startedAt: Long)

class RecordingJournal(private val dir: File) {

    private var appendsSinceSync = 0
    private var accelAppendsSinceSync = 0

    fun open(workoutName: String, startedAt: Long, periodMs: Long) {
        dir.mkdirs()
        atomicWrite(
            File(dir, "meta.json"),
            JSONObject()
                .put("workout", workoutName)
                .put("startedAt", startedAt)
                .put("periodMs", periodMs)
                .toString()
        )
        // Не затираем существующий журнал: open может вызываться повторно
        // при ошибке записи посреди тренировки.
        val samplesFile = File(dir, "samples.jsonl")
        if (!samplesFile.exists()) samplesFile.writeText("")
    }

    fun append(sample: RecordedSample) {
        if (!dir.isDirectory) return
        FileOutputStream(File(dir, "samples.jsonl"), true).use { out ->
            out.write((encodeSample(sample).toString() + "\n").toByteArray(Charsets.UTF_8))
            appendsSinceSync++
            if (appendsSinceSync >= SYNC_EVERY_APPENDS) {
                out.fd.sync()
                appendsSinceSync = 0
            }
        }
    }

    /** Принудительный сброс журнала на диск: вызывать на паузе и при финише. */
    fun sync() {
        appendsSinceSync = 0
        accelAppendsSinceSync = 0
        val samplesFile = File(dir, "samples.jsonl")
        if (samplesFile.isFile) FileOutputStream(samplesFile, true).use { it.fd.sync() }
        val accelFile = File(dir, ACCEL_NAME)
        if (accelFile.isFile) FileOutputStream(accelFile, true).use { it.fd.sync() }
    }

    /** Пишет пачку строк акселерометра; заголовок добавляется при создании файла. */
    fun appendAccel(lines: String) {
        if (!dir.isDirectory) return
        val file = File(dir, ACCEL_NAME)
        FileOutputStream(file, true).use { out ->
            if (file.length() == 0L) out.write(ACCEL_HEADER.toByteArray(Charsets.UTF_8))
            out.write(lines.toByteArray(Charsets.UTF_8))
            accelAppendsSinceSync++
            if (accelAppendsSinceSync >= SYNC_EVERY_ACCEL) {
                out.fd.sync()
                accelAppendsSinceSync = 0
            }
        }
    }

    /** Переносит накопленный акселерометр рядом с сохранённой записью. */
    fun moveAccelTo(target: File) {
        val source = File(dir, ACCEL_NAME)
        if (!source.isFile || source.length() == 0L) return
        target.delete()
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
    }

    fun delete() {
        dir.deleteRecursively()
    }

    companion object {
        const val ACCEL_NAME = "accel.csv"
        private const val ACCEL_HEADER = "t_ms,x_milli,y_milli,z_milli\n"
        /** Синкаем журнал на диск не реже, чем каждые N дописываний. */
        private const val SYNC_EVERY_APPENDS = 5
        private const val SYNC_EVERY_ACCEL = 20

        /** Превращает осиротевшие журналы (процесс убит во время тренировки) в сохранённые записи. */
        fun recoverAll(store: WorkoutRecordingStore, skip: File? = null): List<RecoveredRecording> {
            val pending = store.pendingDir
            val dirs = pending.listFiles { f -> f.isDirectory } ?: return emptyList()
            val recovered = mutableListOf<RecoveredRecording>()
            for (dir in dirs) {
                if (dir == skip) continue
                runCatching {
                    val meta = JSONObject(File(dir, "meta.json").readText())
                    val samples = ArrayList<RecordedSample>()
                    val lines = File(dir, "samples.jsonl")
                    if (lines.isFile) {
                        lines.forEachLine { line ->
                            if (line.isNotBlank()) {
                                runCatching { samples.add(decodeSample(JSONObject(line))) }
                            }
                        }
                    }
                    if (samples.isNotEmpty()) {
                        val startedAt = meta.getLong("startedAt")
                        val periodMs = meta.getLong("periodMs")
                        val saved = store.save(
                            workoutName = meta.getString("workout"),
                            startedAt = startedAt,
                            finishedAt = (samples.last().timestampMs ?: (startedAt + samples.last().elapsedMs)) + periodMs,
                            periodMs = periodMs,
                            samples = samples
                        )
                        val accel = File(dir, ACCEL_NAME)
                        if (accel.isFile) {
                            runCatching {
                                val target = store.accelFile(saved)
                                if (!accel.renameTo(target)) accel.copyTo(target, overwrite = true)
                            }
                        }
                        recovered += RecoveredRecording(meta.getString("workout"), startedAt)
                    }
                }.onSuccess { dir.deleteRecursively() }
            }
            return recovered
        }
    }
}