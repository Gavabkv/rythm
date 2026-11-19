package com.example.pulse.workout

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Журнал тренировки на диске: переживает убийство процесса.
 * Все методы выполняют IO синхронно — вызывать из одного фонового потока.
 */
class RecordingJournal(private val dir: File) {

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
        File(dir, "samples.jsonl").writeText("")
    }

    fun append(sample: RecordedSample) {
        if (!dir.isDirectory) return
        FileOutputStream(File(dir, "samples.jsonl"), true).use { out ->
            out.write((encodeSample(sample).toString() + "\n").toByteArray(Charsets.UTF_8))
        }
    }

    fun delete() {
        dir.deleteRecursively()
    }

    companion object {
        /** Превращает осиротевшие журналы (процесс убит во время тренировки) в сохранённые записи. */
        fun recoverAll(store: WorkoutRecordingStore, skip: File? = null): Int {
            val pending = store.pendingDir
            val dirs = pending.listFiles { f -> f.isDirectory } ?: return 0
            var recovered = 0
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
                        store.save(
                            workoutName = meta.getString("workout"),
                            startedAt = startedAt,
                            finishedAt = (samples.last().timestampMs ?: (startedAt + samples.last().elapsedMs)) + periodMs,
                            periodMs = periodMs,
                            samples = samples
                        )
                        recovered++
                    }
                }.onSuccess { dir.deleteRecursively() }
            }
            return recovered
        }
    }
}