package com.example.pulse

import android.app.Application
import androidx.lifecycle.AndroidViewModel

data class SeriesPoint(val timestampMs: Long, val value: Float)

/** Положение карты монитора, чтобы масштаб и сдвиг не сбрасывались при смене вкладки. */
data class MapCameraState(
    val zoom: Double,
    val latitude: Double,
    val longitude: Double,
    val follow: Boolean
)

/** Тонкая обёртка над [PulseEngine]: вся логика живёт в скоупе приложения. */
class PulseViewModel(app: Application) : AndroidViewModel(app) {

    private val engine = (app as PulseApplication).pulseEngine

    /** Камеру карты хранит ViewModel: экран монитора пересоздаётся при смене вкладки. */
    var mapCamera: MapCameraState? = null

    val settings get() = engine.settings
    val devices get() = engine.devices
    val scanning get() = engine.scanning
    val connection get() = engine.connection
    val demoMode get() = engine.demoMode
    val bpm get() = engine.bpm
    val cadence get() = engine.cadence
    val cadence10s get() = engine.cadence10s
    val speed get() = engine.speed
    val location get() = engine.location
    val gpsEnabled get() = engine.gpsEnabled
    val ambientTemp get() = engine.ambientTemp
    val hrPoints get() = engine.hrPoints
    val cadencePoints get() = engine.cadencePoints
    val speedPoints get() = engine.speedPoints

    fun setMonitorVisible(visible: Boolean) = engine.setMonitorVisible(visible)

    fun setRunnerVisible(visible: Boolean) = engine.setRunnerVisible(visible)

    fun setWorkoutActive(active: Boolean) = engine.setWorkoutActive(active)

    fun startScan() = engine.startScan()

    fun stopScan() = engine.stopScan()

    fun connect(address: String) = engine.connect(address)

    fun disconnect() = engine.disconnect()

    fun tryAutoConnect() = engine.tryAutoConnect()

    fun startDemo() = engine.startDemo()

    fun exitDemo() = engine.exitDemo()

    companion object {
        const val WINDOW_MS = PulseEngine.WINDOW_MS
    }
}