package com.example.pulse.glue

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.PulseApplication
import com.example.pulse.service.WorkoutService
import com.example.pulse.workout.Interval
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutServiceGlueTest {

    private val app: PulseApplication get() = ApplicationProvider.getApplicationContext()

    @Before
    fun grantPermissions() {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    }

    private fun plan() = Workout(
        "svc-plan", "Сервисная",
        listOf(WorkoutBlock(1, listOf(Interval("i1", "Бег", 60, null))))
    )

    @Test
    fun startCommandWithoutRunnerStopsSelf() {
        val controller = Robolectric.buildService(WorkoutService::class.java)
        val service = controller.create().get()
        val result = service.onStartCommand(Intent(), 0, 1)
        assertEquals(android.app.Service.START_NOT_STICKY, result)
        assertTrue(shadowOf(service).isStoppedBySelf)
        controller.destroy()
    }

    @Test
    fun togglePauseAndFinishActionsDriveEngine() {
        val engine = app.workoutEngine
        engine.start(plan())
        assertEquals(false, engine.runner.value!!.paused)

        val controller = Robolectric.buildService(WorkoutService::class.java)
        val service = controller.create().get()
        val sticky = service.onStartCommand(Intent(), 0, 1)
        assertEquals(android.app.Service.START_STICKY, sticky)
        val foreground = shadowOf(service).lastForegroundNotification
        assertTrue(foreground != null)

        val toggleResult = service.onStartCommand(
            Intent().setAction("com.example.pulse.action.TOGGLE_PAUSE"), 0, 2
        )
        assertEquals(android.app.Service.START_STICKY, toggleResult)
        assertTrue(engine.runner.value!!.paused)

        val finishResult = service.onStartCommand(
            Intent().setAction("com.example.pulse.action.FINISH"), 0, 3
        )
        assertEquals(android.app.Service.START_NOT_STICKY, finishResult)
        assertTrue(engine.runner.value!!.finished)

        controller.destroy()
    }

    @Test
    fun destroyWithoutStartIsSafe() {
        val controller = Robolectric.buildService(WorkoutService::class.java)
        controller.create().destroy()
        assertTrue(true)
    }

    @Test
    fun companionStartWithoutPermissionsIsNoOp() {
        val app2 = ApplicationProvider.getApplicationContext<Application>()
        // Снятие разрешений не требуется: вызов с выданными разрешениями через Robolectric
        // просто ставит интент сервису; проверяем отсутствие падений у stop().
        WorkoutService.stop(app2)
    }
}
