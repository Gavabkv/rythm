package com.example.pulse

import com.example.pulse.workout.GpxExport
import com.example.pulse.workout.GpxExportOptions
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.SavedRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GpxExportTest {

    private fun recording(samples: List<RecordedSample>) =
        SavedRecording(File("test.json"), "Тест & <бег>", 0L, 10_000L, 1000L, samples)

    @Test
    fun nullWithoutGpsPoints() {
        assertNull(GpxExport.toGpx(recording(listOf(RecordedSample(0, 120, null, null, 10f, 160)))))
        assertNull(GpxExport.toGpx(recording(emptyList())))
    }

    @Test
    fun exportsTrackWithTimeHrAndCadence() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, 10f, 160),
            RecordedSample(1000, 130, 55.7001, 37.6001, 11f, null),
            RecordedSample(2000, 140, null, null, 12f, 170)
        )
        val gpx = GpxExport.toGpx(recording(samples))!!
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("<name>Тест &amp; &lt;бег&gt; — "))
        assertTrue(gpx.contains("<trkpt lat=\"55.7\" lon=\"37.6\">"))
        assertTrue(gpx.contains("<time>1970-01-01T00:00:00Z</time>"))
        assertTrue(gpx.contains("<time>1970-01-01T00:00:01Z</time>"))
        assertTrue(gpx.contains("<gpxtpx:hr>120</gpxtpx:hr>"))
        assertTrue(gpx.contains("<gpxtpx:cad>160</gpxtpx:cad>"))
        assertEquals(2, Regex("<trkpt ").findAll(gpx).count())
    }

    @Test
    fun wallClockTimestampsSurvivePauses() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, null, null, timestampMs = 60_000),
            RecordedSample(1000, 130, 55.7001, 37.6001, null, null, timestampMs = 120_000)
        )
        val gpx = GpxExport.toGpx(recording(samples))!!
        assertTrue(gpx.contains("<time>1970-01-01T00:01:00Z</time>"))
        assertTrue(gpx.contains("<time>1970-01-01T00:02:00Z</time>"))
        assertFalse(gpx.contains("<time>1970-01-01T00:00:01Z</time>"))
    }

    @Test
    fun pointWithoutSensorsHasNoExtensions() {
        val gpx = GpxExport.toGpx(
            recording(listOf(RecordedSample(0, null, 55.7, 37.6, null, null)))
        )!!
        assertFalse(gpx.contains("<extensions>"))
    }

    @Test
    fun exportsEveryAvailableSensorParameter() {
        val sample = RecordedSample(
            elapsedMs = 0, hr = 150, latitude = 55.7, longitude = 37.6,
            speedKmh = 12.5f, cadence = 170, timestampMs = 60_000,
            tempC = 21.5f, altitudeM = 123.4f
        )
        val gpx = GpxExport.toGpx(recording(listOf(sample)))!!
        assertTrue(gpx.contains("<ele>123.4</ele>"))
        assertTrue(gpx.contains("<gpxtpx:hr>150</gpxtpx:hr>"))
        assertTrue(gpx.contains("<gpxtpx:cad>170</gpxtpx:cad>"))
        assertTrue(gpx.contains("<gpxtpx:atemp>21.5</gpxtpx:atemp>"))
        assertTrue(gpx.contains("<speed>12.5</speed>"))
    }

    @Test
    fun disabledOptionsRemoveAllOptionalParameters() {
        val sample = RecordedSample(
            elapsedMs = 0, hr = 150, latitude = 55.7, longitude = 37.6,
            speedKmh = 12.5f, cadence = 170, timestampMs = 60_000,
            tempC = 21.5f, altitudeM = 123.4f
        )
        val gpx = GpxExport.toGpx(
            recording(listOf(sample)),
            GpxExportOptions(
                hr = false, cadence = false, temperature = false, altitude = false, speed = false
            )
        )!!
        assertFalse(gpx.contains("<ele>"))
        assertFalse(gpx.contains("<extensions>"))
        assertTrue(gpx.contains("<time>1970-01-01T00:01:00Z</time>"))
    }

    @Test
    fun keepsOnlySelectedParameters() {
        val sample = RecordedSample(
            elapsedMs = 0, hr = 150, latitude = 55.7, longitude = 37.6,
            speedKmh = 12.5f, cadence = 170, timestampMs = 60_000,
            tempC = 21.5f, altitudeM = 123.4f
        )
        val gpx = GpxExport.toGpx(
            recording(listOf(sample)),
            GpxExportOptions(
                hr = true, cadence = false, temperature = false, altitude = false, speed = false
            )
        )!!
        assertTrue(gpx.contains("<gpxtpx:hr>150</gpxtpx:hr>"))
        assertFalse(gpx.contains("<gpxtpx:cad>"))
        assertFalse(gpx.contains("<gpxtpx:atemp>"))
        assertFalse(gpx.contains("<speed>"))
        assertFalse(gpx.contains("<ele>"))
    }
}