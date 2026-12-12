package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.cadence.CadenceTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Glue-обёртка над сенсорами: без акселерометра трекер обязан быть недоступен,
 * start() — no-op, stop() — безопасен. Сама детекция шагов/каденса покрыта
 * чистыми тестами StepDetector/CadenceEstimator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CadenceTrackerGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun withoutAccelerometerStartIsNoOpAndStopIsSafe() {
        val deliveries = mutableListOf<Int>()
        val tracker = CadenceTracker(context, onCadence = { deliveries.add(it) })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            assertFalse(tracker.isAvailable)
            tracker.start(scope)
            tracker.stop()
            tracker.stop()
            assertTrue(deliveries.isEmpty())
        } finally {
            scope.cancel()
        }
    }
}
