package com.example.pulse.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

data class SpeedSample(
    val timestampMs: Long,
    val speedKmh: Float,
    val paceSecPerKm: Int?
)

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long = 0L,
    /** Заявленная точность приёмника, м. Нужна счётчику пути для отсева шума. */
    val accuracyM: Float? = null,
    /** Точка открывает новый участок трека: линию через разрыв не рисуем. */
    val startsSegment: Boolean = false
) {
    fun isFresh(nowMs: Long): Boolean = nowMs - timestampMs in 0..MAX_AGE_MS

    companion object {
        const val MAX_AGE_MS = 5_000L
    }
}

class SpeedTracker(
    context: Context,
    private val minTimeMs: () -> Long = { 1000L },
    private val gpsConfig: () -> GpsQualityConfig = { GpsQualityConfig() },
    private val onSample: (SpeedSample) -> Unit,
    private val onLocation: (Location) -> Unit = {},
    private val onGpsState: (GpsSignalState) -> Unit = {}
) : LocationListener {

    private val appContext = context.applicationContext
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var lastLocation: Location? = null
    private var started = false
    private val estimator = DisplacementSpeedEstimator()
    private val filter = GpsSignalFilter(gpsConfig)

    val isAvailable: Boolean
        get() = locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)

    fun start() {
        // Повторный старт без stop() не должен сбрасывать estimator/filter:
        // мониторинг пересчитывается при каждом изменении флагов видимости.
        if (started) return
        if (!isAvailable) return
        if (!runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
                .getOrDefault(false)
        ) return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        lastLocation = null
        estimator.reset()
        filter.reset()
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, minTimeMs(), 0f, this, Looper.getMainLooper()
            )
            started = true
        } catch (e: SecurityException) {
            // Разрешение отозвали между проверкой и запросом.
        }
    }

    fun stop() {
        started = false
        try {
            locationManager.removeUpdates(this)
        } catch (_: SecurityException) {
            lastLocation = null
        }
        lastLocation = null
        estimator.reset()
        filter.reset()
    }

    override fun onLocationChanged(location: Location) {
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        if (!LocationFix(
                location.latitude,
                location.longitude,
                location.time,
                accuracy
            ).isFresh(System.currentTimeMillis())
        ) return
        val decision = filter.onFix(location.latitude, location.longitude, accuracy, location.time)
        onGpsState(decision.state)
        if (!decision.accepted) {
            if (decision.state == GpsSignalState.HOLD) {
                // Последняя нормальная точка больше не является базой для скорости.
                lastLocation = null
                estimator.reset()
            }
            return
        }
        onLocation(location)
        if (decision.restart || lastLocation == null) {
            // Стартовый фикс и возврат сигнала только задают новую базу.
            // Скорость появится со следующего перемещения, без броска на старте.
            lastLocation = location
            estimator.reset()
            return
        }
        val anchor = lastLocation ?: return
        val dtSec = elapsedSec(anchor, location)
        val distance = anchor.distanceTo(location)
        val doppler = if (location.hasSpeed()) location.speed else null
        val fix = estimator.estimate(dtSec, distance, accuracy, doppler)
        if (fix.resetAnchor) lastLocation = location
        emit(fix.speedMps, location.time)
    }

    private fun elapsedSec(anchor: Location, location: Location): Float {
        val a = anchor.elapsedRealtimeNanos
        val b = location.elapsedRealtimeNanos
        return if (a > 0 && b > a) (b - a) / 1_000_000_000f else (location.time - anchor.time) / 1000f
    }

    private fun emit(speedMps: Float, timestampMs: Long) {
        val kmh = if (speedMps < STATIONARY_MPS) 0f else speedMps * 3.6f
        val pace = if (speedMps >= STATIONARY_MPS) (1000f / speedMps).roundToInt() else null
        onSample(SpeedSample(timestampMs, kmh, pace))
    }

    companion object {
        const val STATIONARY_KMH = 1.8f
        private const val STATIONARY_MPS = 0.5f
    }
}