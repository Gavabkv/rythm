package com.example.pulse.glue

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.PulseEngine
import com.example.pulse.RecordingState
import com.example.pulse.WorkoutEngine
import com.example.pulse.workout.Interval
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.WorkoutRecordingStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutEngineGlueTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun pumpUntil(timeoutMs: Long = 8_000, cond: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return true
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return cond()
    }

    private fun workout(id: String) = Workout(
        id, "Тестовая",
        listOf(
            WorkoutBlock(
                1,
                listOf(
                    Interval("i1", "Разминка", 60, null),
                    Interval("i2", "Бег", 60, null)
                )
            )
        )
    )

    @Test
    fun startPauseAdvanceFinishSaveFlow() {
        val engine = WorkoutEngine(app, PulseEngine(app))
        val plan = workout("w1")
        engine.start(plan)
        val startedAt = engine.runner.value!!.startedAt
        assertEquals(0, engine.runner.value!!.index)
        assertTrue(
            "journal meta should appear",
            pumpUntil { File(File(app.filesDir, "recordings/pending"), startedAt.toString() + "/meta.json").isFile }
        )

        engine.togglePause()
        assertTrue(engine.runner.value!!.paused)
        engine.togglePause()
        assertEquals(false, engine.runner.value!!.paused)

        engine.advance()
        assertEquals(1, engine.runner.value!!.index)

        engine.finish()
        assertTrue(
            "recording should reach Prompt or Saved, was ${engine.recording.value}",
            pumpUntil { engine.recording.value is RecordingState.Prompt || engine.recording.value is RecordingState.Saved }
        )
        if (engine.recording.value is RecordingState.Prompt) {
            engine.saveRecording()
        }
        assertTrue(
            "recording should be Saved, was ${engine.recording.value}",
            pumpUntil { engine.recording.value is RecordingState.Saved }
        )
        assertTrue(
            "saved file should be listed in history",
            pumpUntil { WorkoutRecordingStore(app).summaries().isNotEmpty() }
        )
        engine.exit()
        assertEquals(null, engine.runner.value)
    }

    @Test
    fun discardFlowDeletesJournal() {
        val engine = WorkoutEngine(app, PulseEngine(app))
        engine.start(workout("w2"))
        val startedAt = engine.runner.value!!.startedAt
        val journalDir = File(File(app.filesDir, "recordings/pending"), startedAt.toString())
        assertTrue(pumpUntil { File(journalDir, "meta.json").isFile })

        engine.finish()
        assertTrue(pumpUntil { engine.recording.value is RecordingState.Prompt })
        engine.discardRecording()
        assertEquals(RecordingState.Discarded, engine.recording.value)
        assertTrue(pumpUntil(4_000) { !journalDir.exists() })
        assertNotNull(engine.runner.value)
    }
}
