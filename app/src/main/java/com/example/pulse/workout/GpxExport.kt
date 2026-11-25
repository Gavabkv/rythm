package com.example.pulse.workout

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Какие показатели добавлять в GPX помимо маршрута и времени. */
data class GpxExportOptions(
    val hr: Boolean = true,
    val cadence: Boolean = true,
    val temperature: Boolean = true,
    val altitude: Boolean = true,
    val speed: Boolean = true
)

object GpxExport {

    fun toGpx(recording: SavedRecording, options: GpxExportOptions = GpxExportOptions()): String? {
        val segments = trackSegments(recording.samples)
        if (segments.isEmpty()) return null
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<gpx version=\"1.1\" creator=\"Ритм\" xmlns=\"http://www.topografix.com/GPX/1/1\" " +
                "xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\">\n"
        )
        sb.append("  <trk>\n    <name>")
            .append(escape(ExportNaming.trackName(recording.workoutName, recording.startedAt)))
            .append("</name>\n")
        for (segment in segments) {
            sb.append("    <trkseg>\n")
            for (sample in segment) {
                sb.append("      <trkpt lat=\"").append(sample.latitude)
                    .append("\" lon=\"").append(sample.longitude).append("\">\n")
                val altitude = sample.altitudeM?.takeIf { options.altitude }
                altitude?.let { sb.append("        <ele>").append(it).append("</ele>\n") }
                sb.append("        <time>")
                    .append(format.format(Date(sample.timestampMs ?: (recording.startedAt + sample.elapsedMs))))
                    .append("</time>\n")
                val hr = sample.hr?.takeIf { options.hr }
                val cadence = sample.cadence?.takeIf { options.cadence }
                val temperature = sample.tempC?.takeIf { options.temperature }
                val speed = sample.speedKmh?.takeIf { options.speed }
                if (hr != null || cadence != null || temperature != null || speed != null) {
                    sb.append("        <extensions>")
                    if (hr != null || cadence != null || temperature != null) {
                        sb.append("<gpxtpx:TrackPointExtension>")
                        hr?.let { sb.append("<gpxtpx:hr>").append(it).append("</gpxtpx:hr>") }
                        cadence?.let { sb.append("<gpxtpx:cad>").append(it).append("</gpxtpx:cad>") }
                        temperature?.let { sb.append("<gpxtpx:atemp>").append(it).append("</gpxtpx:atemp>") }
                        sb.append("</gpxtpx:TrackPointExtension>")
                    }
                    speed?.let { sb.append("<speed>").append(it).append("</speed>") }
                    sb.append("</extensions>\n")
                }
                sb.append("      </trkpt>\n")
            }
            sb.append("    </trkseg>\n")
        }
        sb.append("  </trk>\n</gpx>\n")
        return sb.toString()
    }

    /** Разрывы сигнала и паузы разделяем на отдельные участки, без прямых через них. */
    private fun trackSegments(samples: List<RecordedSample>): List<List<RecordedSample>> {
        val segments = ArrayList<List<RecordedSample>>()
        var current = ArrayList<RecordedSample>()
        var prevElapsedMs: Long? = null
        for (sample in samples) {
            val prev = prevElapsedMs
            prevElapsedMs = sample.elapsedMs
            if (sample.latitude == null || sample.longitude == null) {
                if (current.isNotEmpty()) segments.add(current)
                current = ArrayList()
                continue
            }
            if (prev != null && sample.elapsedMs - prev > TRACK_GAP_MS && current.isNotEmpty()) {
                segments.add(current)
                current = ArrayList()
            }
            current.add(sample)
        }
        if (current.isNotEmpty()) segments.add(current)
        return segments
    }

    private const val TRACK_GAP_MS = 10_000L

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
