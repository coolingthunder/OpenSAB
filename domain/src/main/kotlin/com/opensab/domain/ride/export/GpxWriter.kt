package com.opensab.domain.ride.export

import com.opensab.domain.ride.metrics.Stop

/** GPX 1.1: one `trk`, one `trkseg` per segment. A field the receiver did not report is not written. */
object GpxWriter {

    fun write(name: String, startMillis: Long, track: ExportableTrack, waypoints: List<Stop> = emptyList()): String =
        buildString {
            val title = escape(name)
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"OpenSAB\" xmlns=\"http://www.topografix.com/GPX/1/1\" ")
            append("xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v2\">\n")
            append("  <metadata>\n")
            append("    <name>").append(title).append("</name>\n")
            append("    <time>").append(ExportFormat.time(startMillis)).append("</time>\n")
            append("  </metadata>\n")
            for (stop in waypoints) {
                append("  <wpt lat=\"").append(ExportFormat.coordinate(stop.latitude))
                append("\" lon=\"").append(ExportFormat.coordinate(stop.longitude)).append("\">\n")
                append("    <time>").append(ExportFormat.time(stop.startMillis)).append("</time>\n")
                append("    <name>Stop</name>\n")
                append("  </wpt>\n")
            }
            append("  <trk>\n")
            append("    <name>").append(title).append("</name>\n")
            for (segment in track.segments) {
                append("    <trkseg>\n")
                for (fix in segment) {
                    append("      <trkpt lat=\"").append(ExportFormat.coordinate(fix.latitude))
                    append("\" lon=\"").append(ExportFormat.coordinate(fix.longitude)).append("\">\n")
                    fix.altitudeMeters?.let { append("        <ele>").append(ExportFormat.twoDecimals(it)).append("</ele>\n") }
                    append("        <time>").append(ExportFormat.time(fix.timeMillis)).append("</time>\n")
                    if (fix.speedMps != null || fix.bearingDegrees != null) {
                        append("        <extensions><gpxtpx:TrackPointExtension>")
                        fix.speedMps?.let { append("<gpxtpx:speed>").append(ExportFormat.twoDecimals(it)).append("</gpxtpx:speed>") }
                        fix.bearingDegrees?.let { append("<gpxtpx:course>").append(ExportFormat.twoDecimals(it)).append("</gpxtpx:course>") }
                        append("</gpxtpx:TrackPointExtension></extensions>\n")
                    }
                    append("      </trkpt>\n")
                }
                append("    </trkseg>\n")
            }
            append("  </trk>\n")
            append("</gpx>\n")
        }

    internal fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (c.code >= 0x20 || c == '\t' || c == '\n') append(c)
            }
        }
    }
}
