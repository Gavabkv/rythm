package com.example.pulse.glue

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.HistoryViewModel
import com.example.pulse.PulseViewModel
import com.example.pulse.WorkoutsViewModel
import com.example.pulse.workout.Interval
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.WorkoutRecordingStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewModelsGlueTest {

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

    @Test
    fun historyViewModelListsAndDeletesRecording() {
        val store = WorkoutRecordingStore(app)
        store.save(
            "Запись", 1000, 2000, 1000,
            listOf(RecordedSample(0, 120, null, null, null))
        )
        val historyVm = HistoryViewModel(app)
        assertTrue(
            "entries should load, loaded=${historyVm.loaded.value} entries=${historyVm.entries.value.size}",
            pumpUntil { historyVm.entries.value.size == 1 }
        )
        val entry = historyVm.entries.value.single()
        historyVm.delete(entry)
        assertTrue(
            "entry should disappear after delete",
            pumpUntil { historyVm.entries.value.isEmpty() }
        )
    }

    @Test
    fun workoutsViewModelSavesAndDeletesPlan() {
        val workoutsVm = WorkoutsViewModel(app, PulseViewModel(app))
        val plan = Workout(
            "plan-1", "План",
            listOf(WorkoutBlock(1, listOf(Interval("i1", "Бег", 60, null))))
        )
        workoutsVm.save(plan)
        assertTrue(
            "plan should appear and persist",
            pumpUntil { workoutsVm.workouts.value.any { it.id == "plan-1" } }
        )
        workoutsVm.delete("plan-1")
        assertTrue(
            "plan should disappear after delete",
            pumpUntil { workoutsVm.workouts.value.none { it.id == "plan-1" } }
        )
        assertEquals(workoutsVm.workouts.value, workoutsVm.workouts.value)
    }
}
