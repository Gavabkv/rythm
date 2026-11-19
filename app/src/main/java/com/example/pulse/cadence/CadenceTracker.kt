package com.example.pulse.cadence

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CadenceTracker(
    context: Context,
    private val periodMs: () -> Long = { 1000L },
    private val onCadence: (Int) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val detector = StepDetector()
    private val stepTimes = ArrayDeque<Long>()
    private var ticker: Job? = null
    private var startedAt = 0L

    val isAvailable: Boolean
        get() = accelerometer != null

    fun start(scope: CoroutineScope) {
        if (accelerometer == null || ticker != null) return
        stepTimes.clear()
        startedAt = SystemClock.elapsedRealtime()
        sensorManager.registerListener(this, accelerometer, SENSOR_PERIOD_US, MAX_REPORT_LATENCY_US)
        ticker = scope.launch {
            while (isActive) {
                delay(periodMs())
                val now = SystemClock.elapsedRealtime()
                while (stepTimes.isNotEmpty() && now - stepTimes.first() > WINDOW_MS) {
                    stepTimes.removeFirst()
                }
                val lastStep = stepTimes.lastOrNull() ?: 0L
                val elapsed = (now - startedAt).coerceAtMost(WINDOW_MS)
                val cadence = when {
                    now - lastStep > IDLE_MS -> 0
                    elapsed < 1000 -> 0
                    else -> (stepTimes.size * 60_000L / elapsed).toInt()
                }
                onCadence(cadence)
            }
        }
    }

    fun stop() {
        ticker?.cancel()
        ticker = null
        sensorManager.unregisterListener(this)
        stepTimes.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        // Время события (elapsedRealtime), а не получения: при батчинге пачка
        // приходит разом, и wall-clock исказил бы интервалы между шагами.
        val now = event.timestamp / 1_000_000
        if (detector.onSample(now, event.values[0], event.values[1], event.values[2])) {
            stepTimes.addLast(now)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val SENSOR_PERIOD_US = 20_000
        private const val MAX_REPORT_LATENCY_US = 1_000_000
        private const val WINDOW_MS = 10_000L
        private const val IDLE_MS = 3_000L
    }
}