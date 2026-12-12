package com.example.pulse

import android.content.ContextWrapper
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.encodeRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WorkoutRecordingStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(): WorkoutRecordingStore {
        val context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = tmp.root
        }
        return WorkoutRecordingStore(context)
    }

    private fun text(name: String, hr: Int) =
        encodeRecording(name, 1000, 2000, 1000, listOf(RecordedSample(0, hr, null, null, null)))

    @Test
    fun importFilesWithValidationRejectsCorruptRecording() {
        val store = store()
        var thrown = false
        try {
            store.importFiles(listOf("bad.json" to "{broken"), commit = { })
        } catch (_: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
        assertEquals(0, store.summaries().size)
        // С validate=false вызывающий отвечает за проверку сам.
        val added = store.importFiles(listOf("skip.json" to text("Пропуск", 100)), commit = { }, validate = false)
        assertEquals(1, added)
    }

    @Test
    fun importAddsNewRecording() {
        val store = store()
        assertTrue(store.importFile("workout_20260101_120000_000.json", text("Из копии", 120)))
        val summaries = store.summaries()
        assertEquals(1, summaries.size)
        assertEquals("Из копии", summaries[0].workoutName)
    }

    @Test
    fun importKeepsExistingFile() {
        val store = store()
        val file = store.save("Оригинал", 1000, 2000, 1000, listOf(RecordedSample(0, 120, null, null, null)))
        assertFalse(store.importFile(file.name, text("Подмена", 99)))
        assertEquals("Оригинал", store.load(file)!!.workoutName)
        assertEquals(120, store.load(file)!!.samples[0].hr)
    }

    @Test
    fun importRejectsUnsafeNames() {
        val store = store()
        val valid = text("X", 120)
        assertFalse(store.importFile("../evil.json", valid))
        assertFalse(store.importFile("a/b.json", valid))
        assertFalse(store.importFile("..\\evil.json", valid))
        assertFalse(store.importFile("workout.json.tmp", valid))
        assertEquals(0, store.summaries().size)
    }

    @Test
    fun importRejectsInvalidContent() {
        val store = store()
        assertFalse(store.importFile("workout_x.json", "{broken"))
        assertEquals(0, store.summaries().size)
    }

    @Test
    fun exportFilesListsRecordings() {
        val store = store()
        store.save("A", 1000, 2000, 1000, listOf(RecordedSample(0, 120, null, null, null)))
        store.save("B", 2000, 3000, 1000, listOf(RecordedSample(0, 130, null, null, null)))
        assertEquals(2, store.exportFiles().size)
    }

    @Test
    fun summariesPickUpChangedFileContents() {
        val store = store()
        val file = store.save("A", 1000, 2000, 1000, listOf(RecordedSample(0, 120, null, null, null)))
        assertEquals("A", store.summaries().single().workoutName)
        file.writeText(text("Перезаписанная тренировка", 150))
        val summary = store.summaries().single()
        assertEquals("Перезаписанная тренировка", summary.workoutName)
        assertEquals(1, summary.sampleCount)
    }

    @Test
    fun concurrentSavesWithSameStartTimeKeepEveryRecording() {
        val store = store()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val tasks = (0 until 20).map { i -> Callable { store.saveEncoded(1000, text("Запись $i", 120 + i)) } }
            val files = pool.invokeAll(tasks, 10, TimeUnit.SECONDS).map { it.get() }
            assertEquals(20, files.distinct().size)
            assertEquals(20, store.exportFiles().size)
            assertEquals(20, files.map { store.load(it)!!.workoutName }.distinct().size)
            assertTrue(files.first().parentFile!!.listFiles()!!.none { it.name.endsWith(".tmp") })
        } finally {
            pool.shutdownNow()
        }
    }
}