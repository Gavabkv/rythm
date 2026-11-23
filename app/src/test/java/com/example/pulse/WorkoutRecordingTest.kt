package com.example.pulse

import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.decodeRecording
import com.example.pulse.workout.encodeRecording
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorkoutRecordingTest {

    @Test
    fun encodesMetadataAndSamples() {
        val json = JSONObject(
            encodeRecording(
                workoutName = "Интервалы",
                startedAt = 1000,
                finishedAt = 61_000,
                periodMs = 500,
                samples = listOf(
                    RecordedSample(0, 120, 55.7, 37.6, 6.3f, 170),
                    RecordedSample(500, null, null, null, null)
                )
            )
        )
        assertEquals("Интервалы", json.getString("workout"))
        assertEquals(1000, json.getLong("startedAt"))
        assertEquals(61_000, json.getLong("finishedAt"))
        assertEquals(500, json.getLong("periodMs"))

        val samples = json.getJSONArray("samples")
        assertEquals(2, samples.length())
        val first = samples.getJSONObject(0)
        assertEquals(0, first.getLong("t"))
        assertEquals(120, first.getInt("hr"))
        assertEquals(55.7, first.getDouble("lat"), 1e-9)
        assertEquals(37.6, first.getDouble("lon"), 1e-9)
        assertEquals(6.3, first.getDouble("speedKmh"), 1e-6)
        assertEquals(170, first.getInt("cadence"))

        val second = samples.getJSONObject(1)
        assertEquals(500, second.getLong("t"))
        assertFalse(second.has("hr"))
        assertFalse(second.has("lat"))
        assertFalse(second.has("lon"))
        assertFalse(second.has("speedKmh"))
        assertFalse(second.has("cadence"))
    }

    @Test
    fun decodesEncodedRecording() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, 6.3f, 170),
            RecordedSample(500, null, null, null, null, null)
        )
        val text = encodeRecording("Интервалы", 1000, 61_000, 500, samples)
        val decoded = decodeRecording(File("workout_test.json"), text)
        assertEquals("Интервалы", decoded.workoutName)
        assertEquals(1000, decoded.startedAt)
        assertEquals(61_000, decoded.finishedAt)
        assertEquals(500, decoded.periodMs)
        assertEquals(samples, decoded.samples)
    }

    @Test
    fun roundTripsWallClockTimestamps() {
        val samples = listOf(
            RecordedSample(0, 120, null, null, null, null, timestampMs = 1_700_000_000_000),
            RecordedSample(1000, null, null, null, null, null)
        )
        val text = encodeRecording("Пауза", 0, 2000, 1000, samples)
        assertTrue(JSONObject(text).getJSONArray("samples").getJSONObject(0).has("ts"))
        val decoded = decodeRecording(File("ts.json"), text)
        assertEquals(samples, decoded.samples)
        assertNull(decoded.samples[1].timestampMs)
    }

    @Test
    fun roundTripsAmbientTemperature() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, 6.3f, 170, tempC = 18.5f),
            RecordedSample(1000, null, null, null, null)
        )
        val text = encodeRecording("Температура", 0, 1000, 1000, samples)
        assertTrue(JSONObject(text).getJSONArray("samples").getJSONObject(0).has("tempC"))
        val decoded = decodeRecording(File("temp.json"), text)
        assertEquals(18.5f, decoded.samples[0].tempC!!, 1e-6f)
        assertNull(decoded.samples[1].tempC)
        assertEquals(samples, decoded.samples)
    }

    @Test
    fun roundTripsAltitude() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, null, null, altitudeM = 156.5f),
            RecordedSample(1000, null, null, null, null)
        )
        val text = encodeRecording("Высота", 0, 1000, 1000, samples)
        assertTrue(JSONObject(text).getJSONArray("samples").getJSONObject(0).has("altM"))
        val decoded = decodeRecording(File("alt.json"), text)
        assertEquals(156.5f, decoded.samples[0].altitudeM!!, 1e-6f)
        assertNull(decoded.samples[1].altitudeM)
        assertEquals(samples, decoded.samples)
    }

    @Test
    fun decodesLegacyRecordingWithoutCadence() {
        val text = """
            {"workout":"Старая","startedAt":0,"finishedAt":1000,"periodMs":1000,
             "samples":[{"t":0,"hr":120},{"t":1000}]}
        """.trimIndent()
        val decoded = decodeRecording(File("legacy.json"), text)
        assertEquals(2, decoded.samples.size)
        assertEquals(120, decoded.samples[0].hr)
        assertEquals(null, decoded.samples[0].cadence)
        assertEquals(null, decoded.samples[0].altitudeM)
        assertEquals(null, decoded.samples[1].hr)
    }
}