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
        // TPX хранит каденс бега как есть — шаги/мин, без деления пополам.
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
    fun pauseByWallClockSplitsSegments() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, null, null, timestampMs = 60_000),
            RecordedSample(1000, 130, 55.7001, 37.6001, null, null, timestampMs = 61_000),
            // Пауза 5 минут: elapsedMs почти не вырос, а wall-clock — вырос.
            RecordedSample(2000, 130, 55.7002, 37.6002, null, null, timestampMs = 361_000)
        )
        val gpx = GpxExport.toGpx(recording(samples))!!
        assertEquals(2, Regex("<trkseg>").findAll(gpx).count())
    }

    @Test
    fun invalidPointsAndValuesAreDropped() {
        val samples = listOf(
            RecordedSample(0, 150, 999.0, 37.6, Float.POSITIVE_INFINITY, -3, tempC = Float.NaN, altitudeM = Float.NaN),
            RecordedSample(1000, 150, 55.7, 37.6, 10f, 160, timestampMs = 1000)
        )
        val gpx = GpxExport.toGpx(recording(samples))!!
        assertFalse(gpx.contains("999"))
        assertFalse(gpx.contains("Infinity"))
        assertFalse(gpx.contains("NaN"))
        assertEquals(1, Regex("<trkpt ").findAll(gpx).count())
    }

    @Test
    fun controlCharactersAreStrippedFromName() {
        val named = SavedRecording(File("test.json"), "Бег\u0001X", 0L, 1000L, 1000L,
            listOf(RecordedSample(0, 120, 55.7, 37.6, null, null)))
        val gpx = GpxExport.toGpx(named)!!
        assertFalse(gpx.contains('\u0001'))
    }

    @Test
    fun producesWellFormedXmlParseableByRealParser() {
        val samples = listOf(
            RecordedSample(0, 120, 55.7, 37.6, 10f, 160, timestampMs = 60_000, tempC = 18.5f, altitudeM = 100f),
            RecordedSample(1000, 130, 55.7001, 37.6001, 11f, 162, timestampMs = 61_000)
        )
        val gpx = GpxExport.toGpx(recording(samples))!!
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(java.io.ByteArrayInputStream(gpx.toByteArray(Charsets.UTF_8)))
        assertEquals("gpx", doc.documentElement.tagName)
        assertEquals(1, doc.getElementsByTagName("trkseg").length)
        assertEquals(2, doc.getElementsByTagName("trkpt").length)
        // Экранированное имя трека парсер отдаёт обратно как исходный текст.
        val name = doc.getElementsByTagName("name").item(0).textContent
        assertTrue(name.contains("& <"))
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
        // Скорость в TPX — в м/с: 12.5 км/ч = 3.47 м/с.
        assertTrue(gpx.contains("<gpxtpx:spd>3.47</gpxtpx:spd>"))
        assertFalse(gpx.contains("<speed>"))
        // Порядок полей TPX v1: atemp, hr, cad, spd.
        val atempIx = gpx.indexOf("<gpxtpx:atemp>")
        val hrIx = gpx.indexOf("<gpxtpx:hr>")
        val cadIx = gpx.indexOf("<gpxtpx:cad>")
        val spdIx = gpx.indexOf("<gpxtpx:spd>")
        assertTrue(atempIx in 0 until hrIx && hrIx < cadIx && cadIx < spdIx)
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
        assertFalse(gpx.contains("<gpxtpx:spd>"))
        assertFalse(gpx.contains("<ele>"))
    }
}