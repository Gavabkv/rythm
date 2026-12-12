package com.example.pulse.glue

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.location.GpsSignalState
import com.example.pulse.location.SpeedSample
import com.example.pulse.location.SpeedTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpeedTrackerGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val samples = mutableListOf<SpeedSample>()
    private val acceptedLocations = mutableListOf<Location>()
    private val states = mutableListOf<GpsSignalState>()

    @Before
    fun grantPermissionsAndEnableGps() {
        shadowOf(context.applicationContext as android.app.Application).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = context.getSystemService(LocationManager::class.java)
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    // Базовая точка в прошлом относительно часов песочницы: время фиксов детерминировано
    // (иначе при замороженных часах Robolectric у фиксов одинаковый timestamp и dt=0).
    private val baseTimeMs: Long get() = System.currentTimeMillis() - 4_000

    private fun fix(latitude: Double, elapsedSec: Long): Location = Location(LocationManager.GPS_PROVIDER).apply {
        this.latitude = latitude
        longitude = 37.6
        accuracy = 3f
        time = baseTimeMs + elapsedSec * 1000
        elapsedRealtimeNanos = elapsedSec * 1_000_000_000L + 1_000_000L
    }

    private fun north(latitude: Double, meters: Double): Double =
        latitude + meters / (6_371_000.0 * Math.PI / 180.0)

    @Test
    fun secondStartWithoutStopDoesNotResetFilter() {
        val tracker = SpeedTracker(
            context,
            onSample = { samples.add(it) },
            onLocation = { acceptedLocations.add(it) },
            onGpsState = { states.add(it) }
        )
        tracker.start()
        var lat = 55.7
        tracker.onLocationChanged(fix(lat, 0))
        lat = north(lat, 5.0)
        tracker.onLocationChanged(fix(lat, 1))
        assertEquals(GpsSignalState.GOOD, states.last())
        assertEquals(1, acceptedLocations.size)

        // Повторный start() без stop() не должен сбрасывать фильтр в WAITING:
        // следующая точка принимается сразу, а не ждёт второй точной подряд.
        tracker.start()
        lat = north(lat, 5.0)
        tracker.onLocationChanged(fix(lat, 2))
        assertEquals(2, acceptedLocations.size)
        assertTrue("expected speed samples, got $samples", samples.isNotEmpty())
        assertTrue(samples.any { it.speedKmh > 0f })

        tracker.stop()
    }

    @Test
    fun stopIsIdempotent() {
        val tracker = SpeedTracker(context, onSample = {})
        tracker.start()
        tracker.stop()
        tracker.stop()
    }
}
