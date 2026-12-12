package com.example.pulse

import android.content.ContextWrapper
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.RecordingJournal
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.atomicWrite
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingJournalTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(write: (File, String) -> Unit = ::atomicWrite): WorkoutRecordingStore {
        val context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = tmp.root
        }
        return WorkoutRecordingStore(context, write)
    }

    @Test
    fun reopenDoesNotTruncateSamplesAndSyncFlushes() {
        val journalDir = File(File(tmp.root, "pending"), "4000")
        val journal = RecordingJournal(journalDir)
        journal.open("Тест", 4000, 1000)
        // Больше порога периодического синка — путь с fd.sync() на JVM.
        repeat(7) { i ->
            journal.append(RecordedSample(i * 1000L, 120, null, null, null, timestampMs = 4000L + i * 1000))
        }
        journal.sync()
        // Повторное открытие (восстановление после ошибки записи) не затирает журнал.
        journal.open("Тест", 4000, 1000)
        journal.append(RecordedSample(7000, 121, null, null, null, timestampMs = 11000))

        val lines = File(journalDir, "samples.jsonl").readText().lines().filter { it.isNotBlank() }
        assertEquals(8, lines.size)
    }

    @Test
    fun moveAccelWithoutSourceIsNoOp() {
        val journalDir = File(File(tmp.root, "pending"), "5000")
        val journal = RecordingJournal(journalDir)
        journal.open("Тест", 5000, 1000)
        val target = File(tmp.root, "out.accel.csv")
        journal.moveAccelTo(target)
        assertFalse(target.exists())
        // Пустой файл акселерометра тоже не переносим.
        File(journalDir, RecordingJournal.ACCEL_NAME).writeText("")
        journal.moveAccelTo(target)
        assertFalse(target.exists())
    }

    @Test
    fun recoversOrphanedJournal() {
        val store = store()
        val journalDir = File(store.pendingDir, "1000")
        val journal = RecordingJournal(journalDir)
        journal.open("Интервалы", 1000, 500)
        journal.append(RecordedSample(0, 120, null, null, null, 160, timestampMs = 1000))
        journal.append(RecordedSample(500, 130, null, null, null, null, timestampMs = 1500))

        assertEquals(1, RecordingJournal.recoverAll(store).size)

        val summaries = store.summaries()
        assertEquals(1, summaries.size)
        assertEquals("Интервалы", summaries[0].workoutName)
        assertEquals(1000, summaries[0].startedAt)
        assertEquals(2000, summaries[0].finishedAt)
        val saved = store.load(summaries[0].file)!!
        assertEquals(2, saved.samples.size)
        assertEquals(1000L, saved.samples[0].timestampMs)
        assertFalse(journalDir.exists())
    }

    @Test
    fun skipsActiveJournalAndRemovesEmptyOnes() {
        val store = store()
        val activeDir = File(store.pendingDir, "2000")
        RecordingJournal(activeDir).apply {
            open("Активная", 2000, 1000)
            append(RecordedSample(0, 120, null, null, null))
        }
        val emptyDir = File(store.pendingDir, "3000")
        RecordingJournal(emptyDir).open("Пустая", 3000, 1000)

        assertEquals(0, RecordingJournal.recoverAll(store, skip = activeDir).size)
        assertTrue(activeDir.isDirectory)
        assertFalse(emptyDir.exists())
        assertEquals(0, store.summaries().size)
    }

    @Test
    fun toleratesCorruptedLines() {
        val store = store()
        val dir = File(store.pendingDir, "4000")
        val journal = RecordingJournal(dir)
        journal.open("Битая", 4000, 1000)
        journal.append(RecordedSample(0, 120, null, null, null))
        File(dir, "samples.jsonl").appendText("{broken json\n")
        journal.append(RecordedSample(1000, 130, null, null, null))

        assertEquals(1, RecordingJournal.recoverAll(store).size)
        val saved = store.load(store.summaries()[0].file)!!
        assertEquals(2, saved.samples.size)
        assertEquals(130, saved.samples[1].hr)
    }

    @Test
    fun failedRecoveryKeepsJournalForRetry() {
        val failing = store { _, _ -> throw IOException("disk full") }
        val dir = File(failing.pendingDir, "5000")
        RecordingJournal(dir).apply {
            open("Сохранить позже", 5000, 1000)
            append(RecordedSample(1000, 140, null, null, 10f, timestampMs = 6000))
        }
        assertEquals(0, RecordingJournal.recoverAll(failing).size)
        assertTrue(File(dir, "meta.json").isFile)
        assertTrue(File(dir, "samples.jsonl").isFile)
        assertEquals(1, RecordingJournal.recoverAll(store()).size)
        assertFalse(dir.exists())
        assertEquals(1, store().exportFiles().size)
    }

    @Test
    fun unreadableMetadataDoesNotDestroySamples() {
        val store = store()
        val dir = File(store.pendingDir, "6000")
        RecordingJournal(dir).apply {
            open("Журнал", 6000, 1000)
            append(RecordedSample(0, 140, null, null, null))
        }
        File(dir, "meta.json").writeText("{broken")
        assertEquals(0, RecordingJournal.recoverAll(store).size)
        assertTrue(File(dir, "samples.jsonl").isFile)
    }

    @Test
    fun recoveryUsesAbsoluteTimeAfterPause() {
        val store = store()
        val dir = File(store.pendingDir, "10000")
        RecordingJournal(dir).apply {
            open("С паузой", 10000, 1000)
            append(RecordedSample(2000, 140, null, null, null, timestampMs = 72000))
        }
        assertEquals(1, RecordingJournal.recoverAll(store).size)
        assertEquals(73000L, store().summaries().single().finishedAt)
    }

    @Test
    fun accelLogWritesHeaderOnlyOnce() {
        val dir = File(tmp.root, "accel")
        val journal = RecordingJournal(dir)
        journal.open("Бег", 1000, 1000)
        journal.appendAccel("1000,10,-20,30\n")
        journal.appendAccel("1020,11,-21,31\n")
        assertEquals(
            "t_ms,x_milli,y_milli,z_milli\n1000,10,-20,30\n1020,11,-21,31\n",
            File(dir, RecordingJournal.ACCEL_NAME).readText()
        )
    }

    @Test
    fun summaryRefreshesAccelPresenceAfterCacheHit() {
        val store = store()
        val recording = store.save(
            workoutName = "С логом позже",
            startedAt = 16000,
            finishedAt = 17000,
            periodMs = 1000,
            samples = listOf(RecordedSample(0, 120, null, null, null, timestampMs = 16000))
        )

        assertFalse(store.summaries().single().hasAccel)
        store.accelFile(recording).writeText("t_ms,x_milli,y_milli,z_milli\\n")

        assertTrue(store.summaries().single().hasAccel)
    }

    @Test
    fun recoveryMovesAccelNextToRecording() {
        val store = store()
        val dir = File(store.pendingDir, "17000")
        RecordingJournal(dir).apply {
            open("С логом", 17000, 1000)
            append(RecordedSample(0, 140, null, null, null, timestampMs = 17000))
            appendAccel("17000,10,-20,30\n")
        }
        assertEquals(1, RecordingJournal.recoverAll(store).size)
        val summary = store.summaries().single()
        assertTrue(summary.hasAccel)
        assertEquals(
            "t_ms,x_milli,y_milli,z_milli\n17000,10,-20,30\n",
            store.accelFile(summary.file).readText()
        )
        assertFalse(dir.exists())
    }
}