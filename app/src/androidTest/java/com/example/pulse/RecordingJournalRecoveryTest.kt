package com.example.pulse

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pulse.workout.RecordingJournal
import com.example.pulse.workout.WorkoutRecordingStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented «process-death»: незавершённый журнал на диске (`meta.json` + `samples.jsonl`),
 * как если бы процесс был убит, восстанавливается в обычную запись при следующем запуске.
 */
@RunWith(AndroidJUnit4::class)
class RecordingJournalRecoveryTest {

    @Test
    fun orphanedPendingJournalIsRecovered() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = WorkoutRecordingStore(context)

        // имитируем «остатки» после убийства процесса посреди тренировки
        val pending = File(store.pendingDir, "12345").apply { mkdirs() }
        File(pending, "meta.json").writeText("""{"workout":"Тренировка","startedAt":12345,"periodMs":1000}""")
        File(pending, "samples.jsonl").writeText(
            "{\"t\":0,\"hr\":100,\"ts\":12345}\n{\"t\":1000,\"hr\":101,\"ts\":13345}\n"
        )
        assertTrue(pending.isDirectory)

        val recovered = RecordingJournal.recoverAll(store)

        assertEquals(1, recovered.size)
        assertEquals("Тренировка", recovered.first().workoutName)
        assertEquals(12345L, recovered.first().startedAt)
        assertFalse("папка журнала удалена после восстановления", pending.exists())
        assertTrue("восстановленная запись видна", store.summaries().any { it.workoutName == "Тренировка" })
    }

    @Test
    fun emptyPendingJournalIsDiscarded() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = WorkoutRecordingStore(context)
        val pending = File(store.pendingDir, "999").apply { mkdirs() }
        File(pending, "meta.json").writeText("""{"workout":"X","startedAt":999,"periodMs":1000}""")
        File(pending, "samples.jsonl").writeText("")

        val recovered = RecordingJournal.recoverAll(store)

        assertTrue(recovered.isEmpty())
    }
}
