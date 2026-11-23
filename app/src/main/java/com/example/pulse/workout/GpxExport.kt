package com.example.pulse.workout

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object GpxExport {

    fun toGpx(recording: SavedRecording): String? {
        val points = recording.samples.filter { it.latitude != null && it.longitude != null }
        if (points.isEmpty()) return null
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
        sb.append("    <trkseg>\n")
        for (sample in points) {
            sb.append("      <trkpt lat=\"").append(sample.latitude)
                .append("\" lon=\"").append(sample.longitude).append("\">\n")
            sb.append("        <time>")
                .append(format.format(Date(sample.timestampMs ?: (recording.startedAt + sample.elapsedMs))))
                .append("</time>\n")
            if (sample.hr != null || sample.cadence != null) {
                sb.append("        <extensions><gpxtpx:TrackPointExtension>")
                sample.hr?.let { sb.append("<gpxtpx:hr>").append(it).append("</gpxtpx:hr>") }
                sample.cadence?.let { sb.append("<gpxtpx:cad>").append(it).append("</gpxtpx:cad>") }
                sb.append("</gpxtpx:TrackPointExtension></extensions>\n")
            }
            sb.append("      </trkpt>\n")
        }
        sb.append("    </trkseg>\n  </trk>\n</gpx>\n")
        return sb.toString()
    }

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}