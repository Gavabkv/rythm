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
    private val onCadence: (Int) -> Unit,
    private val onRawSample: (Long, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    private val filterEnabled: () -> Boolean = { true }
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val detector = StepDetector()
    private val estimator = CadenceEstimator(filterEnabled = filterEnabled)
    private val lock = Any()
    private var ticker: Job? = null

    val isAvailable: Boolean
        get() = accelerometer != null

    fun start(scope: CoroutineScope) {
        if (accelerometer == null || ticker != null) return
        synchronized(lock) { estimator.reset() }
        sensorManager.registerListener(this, accelerometer, SENSOR_PERIOD_US, MAX_REPORT_LATENCY_US)
        ticker = scope.launch {
            while (isActive) {
                delay(periodMs())
                val cadence = synchronized(lock) { estimator.cadence(SystemClock.elapsedRealtime()) }
                onCadence(cadence)
            }
        }
    }

    fun stop() {
        ticker?.cancel()
        ticker = null
        sensorManager.unregisterListener(this)
        synchronized(lock) { estimator.reset() }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        // Время события (elapsedRealtime), а не получения: при батчинге пачка
        // приходит разом, и wall-clock исказил бы интервалы между шагами.
        val now = event.timestamp / 1_000_000
        if (detector.onSample(now, event.values[0], event.values[1], event.values[2])) {
            synchronized(lock) { estimator.addStep(now) }
        }
        onRawSample(now, event.values[0], event.values[1], event.values[2])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val SENSOR_PERIOD_US = 20_000
        private const val MAX_REPORT_LATENCY_US = 1_000_000
    }
}
