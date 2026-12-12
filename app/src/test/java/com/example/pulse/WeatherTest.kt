package com.example.pulse

import com.example.pulse.weather.OpenMeteo
import com.example.pulse.weather.WeatherClient
import com.example.pulse.weather.WeatherPolicy
import com.example.pulse.weather.isPlausibleAirTemperature
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {

    @Test
    fun clientReturnsTemperatureFromFakeTransport() = runBlocking {
        val client = WeatherClient(httpGet = { """{"current":{"temperature_2m":21.5}}""" })
        assertEquals(21.5f, client.currentTemperature(55.7, 37.6)!!, 1e-4f)
    }

    @Test
    fun clientReturnsNullOnTransportFailureAndGarbage() = runBlocking {
        val failing = WeatherClient(httpGet = { throw java.io.IOException("HTTP 500") })
        assertNull(failing.currentTemperature(55.7, 37.6))
        val garbage = WeatherClient(httpGet = { "not json" })
        assertNull(garbage.currentTemperature(55.7, 37.6))
        val implausible = WeatherClient(httpGet = { """{"current":{"temperature_2m":-1000}}""" })
        assertNull(implausible.currentTemperature(55.7, 37.6))
    }

    @Test
    fun urlUsesDotDecimalsAndCurrentTemperature() {
        assertEquals(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=55.7558&longitude=37.6178&current=temperature_2m",
            OpenMeteo.currentTemperatureUrl(55.7558, 37.6178)
        )
    }

    @Test
    fun parsesCurrentTemperature() {
        val json = """{"current":{"time":"2026-11-24T09:00","temperature_2m":18.4}}"""
        assertEquals(18.4f, OpenMeteo.parseCurrentTemperature(json)!!, 1e-4f)
    }

    @Test
    fun ignoresMissingOrImplausibleValues() {
        assertNull(OpenMeteo.parseCurrentTemperature("""{"current":{"time":"x"}}"""))
        assertNull(OpenMeteo.parseCurrentTemperature("""{"latitude":55.7}"""))
        assertNull(OpenMeteo.parseCurrentTemperature("""{"current":{"temperature_2m":120.0}}"""))
        assertNull(OpenMeteo.parseCurrentTemperature("not json"))
    }

    @Test
    fun waitsForAccurateFix() {
        assertFalse(WeatherPolicy.canRequest(1_000, 0, 120f, false, false))
        assertFalse(WeatherPolicy.canRequest(1_000, 0, null, false, false))
        assertTrue(WeatherPolicy.canRequest(1_000, 0, 25f, false, false))
    }

    @Test
    fun respectsRetryDelay() {
        assertFalse(WeatherPolicy.canRequest(1_000, 2_000, 10f, false, false))
        assertTrue(WeatherPolicy.canRequest(2_000, 2_000, 10f, false, false))
    }

    @Test
    fun rejectsEmulatorSensorStub() {
        assertFalse(isPlausibleAirTemperature(-1.0000000150474662E33f))
        assertFalse(isPlausibleAirTemperature(null))
        assertFalse(isPlausibleAirTemperature(85f))
        assertTrue(isPlausibleAirTemperature(18.5f))
        assertTrue(isPlausibleAirTemperature(-20f))
    }

    @Test
    fun sensorAndDemoModeHavePriority() {
        assertFalse(WeatherPolicy.canRequest(10_000, 0, 10f, sensorFresh = true, demoMode = false))
        assertFalse(WeatherPolicy.canRequest(10_000, 0, 10f, sensorFresh = false, demoMode = true))
    }
}
