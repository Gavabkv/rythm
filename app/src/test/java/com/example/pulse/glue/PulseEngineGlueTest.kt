package com.example.pulse.glue

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.PulseEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PulseEngineGlueTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun monitoringToggleWithoutHardwareIsSafeAndClearsCadence() {
        val engine = PulseEngine(app)
        engine.setMonitorVisible(true)
        engine.setMonitorVisible(false)
        assertNull(engine.cadence.value)
        assertNull(engine.cadence10s.value)
        assertNull(engine.bpm.value)
        assertFalse(engine.demoMode.value)
    }

    @Test
    fun disconnectAndExitDemoWithoutDeviceAreSafe() {
        val engine = PulseEngine(app)
        engine.disconnect()
        engine.exitDemo()
        engine.tryAutoConnect()
        assertFalse(engine.demoMode.value)
        assertNull(engine.bpm.value)
    }
}
