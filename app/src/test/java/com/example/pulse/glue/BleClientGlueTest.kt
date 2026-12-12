package com.example.pulse.glue

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.pulse.ble.BleHeartRateClient
import com.example.pulse.ble.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BleClientGlueTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun scanWithoutPermissionStaysIdleAndStopIsSafe() {
        val client = BleHeartRateClient(context)
        assertEquals(ConnectionState.Disconnected, client.connection.value)
        assertFalse(client.scanning.value)
        // Без BLUETOOTH_SCAN/CONNECT старт скана обязан молча отказать.
        client.startScan()
        assertFalse(client.scanning.value)
        client.stopScan()
        assertFalse(client.scanning.value)
    }

    @Test
    fun disconnectWithoutConnectionIsSafe() {
        val client = BleHeartRateClient(context)
        client.disconnect()
        assertEquals(ConnectionState.Disconnected, client.connection.value)
    }
}
