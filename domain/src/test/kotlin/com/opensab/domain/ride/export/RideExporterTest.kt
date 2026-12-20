package com.opensab.domain.ride.export

import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.store.CloseKind
import com.opensab.domain.ride.store.LoadedRide
import com.opensab.domain.ride.store.LoadedSegment
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.ride.store.SegmentDocument
import com.opensab.domain.settings.RideSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

class RideExporterTest {

    private val start = 1_781_429_400_000L

    private fun ride(id: String, title: String?, offsetHours: Long): LoadedRide {
        val t = start + offsetHours * 3_600_000L
        val fixes = (0..10).map { Fix(timeMillis = t + it * 10_000L, latitude = 42.5, longitude = -8.8 + it * 0.0015) }
        val summary = RideSummary(
            summaryVersion = 1,
            startMillis = t,
            endMillis = t + 100_000,
            distanceMeters = 1_230.0,
            durationMillis = 100_000,
            movingMillis = 90_000,
        )
        return LoadedRide(
            RideDocument(id = id, title = title, vehicleName = "CB650R", segmentIds = listOf("s-$id"), summary = summary),
            listOf(LoadedSegment(SegmentDocument("s-$id", startMillis = t, endMillis = t + 100_000, closeKind = CloseKind.SESSION_CLOSED), fixes, emptyList())),
        )
    }

    private fun entries(bytes: ByteArray): Map<String, String> {
        val out = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                out[entry.name] = zip.readBytes().decodeToString()
            }
        }
        return out
    }

    @Test
    fun theLogZipCarriesOneGpxPerRideAndOneSummaryLinePerRide() {
        val sink = ByteArrayOutputStream()

        RideExporter.writeLogZip(listOf(ride("a", "Costa", 0), ride("b", null, 30)), RideSettings(), ZoneOffset.UTC, sink)

        val files = entries(sink.toByteArray())
        assertEquals(3, files.size)
        assertEquals(2, files.keys.count { it.endsWith(".gpx") })
        val csv = files.getValue("rides.csv").trimEnd().lines()
        assertEquals(RideExporter.SUMMARY_HEADER, csv[0])
        assertEquals(3, csv.size)
        assertTrue(csv[1].contains(",Costa,"))
    }

    @Test
    fun theTrimSettingAppliesToTheZipToo() {
        val sink = ByteArrayOutputStream()

        RideExporter.writeLogZip(listOf(ride("a", "Costa", 0)), RideSettings(exportTrimMeters = 400), ZoneOffset.UTC, sink)

        val gpx = entries(sink.toByteArray()).values.first { it.startsWith("<?xml") }
        assertFalse(gpx.contains("lon=\"-8.8000000\""))
    }

    @Test
    fun fileNamesAreSafeAndCarryTheDate() {
        assertEquals("2026-06-14 Costa a Illa.gpx", RideExporter.fileName(ride("a", "Costa/a Illa", 0), "gpx", RideSettings(), ZoneOffset.UTC))
        assertEquals("2026-06-14 09-30.gpx", RideExporter.fileName(ride("a", null, 0), "gpx", RideSettings(), ZoneOffset.UTC))
    }

    /** Twelve fixes 123 m apart: trimming 400 m drops the first four, so the export starts 40 s later. */
    private val trimmedSettings = RideSettings(exportTrimMeters = 400)

    @Test
    fun theGpxOfATrimmedRideStartsAtItsFirstExportedFix() {
        val gpx = RideExporter.write(ride("a", "Costa", 0), RideExportFormat.GPX, trimmedSettings, ZoneOffset.UTC)

        assertTrue(gpx.contains("<time>2026-06-14T09:30:40.000Z</time>\n  </metadata>"))
    }

    @Test
    fun theUntitledNameOfATrimmedRideCarriesItsFirstExportedMinute() {
        val untitled = ride("a", null, 0)

        assertEquals("2026-06-14 09-30.gpx", RideExporter.fileName(untitled, "gpx", RideSettings(), ZoneOffset.UTC))
        assertFalse(RideExporter.write(untitled, RideExportFormat.GPX, trimmedSettings, ZoneOffset.UTC).contains("<time>2026-06-14T09:30:00.000Z</time>\n  </metadata>"))
    }

    @Test
    fun theGeoJsonDistanceIsThatOfTheTrimmedTrack() {
        val geoJson = RideExporter.write(ride("a", "Costa", 0), RideExportFormat.GEOJSON, trimmedSettings, ZoneOffset.UTC)

        assertFalse(geoJson.contains("1230"))
        assertTrue(geoJson.contains("\"distanceMeters\":"))
    }

    @Test
    fun theZipSummaryLineCarriesTheTrimmedStartAndDistance() {
        val sink = ByteArrayOutputStream()

        RideExporter.writeLogZip(listOf(ride("a", "Costa", 0)), trimmedSettings, ZoneOffset.UTC, sink)

        val line = entries(sink.toByteArray()).getValue("rides.csv").trimEnd().lines()[1]
        assertTrue(line, line.contains(",2026-06-14T09:30:40.000Z,"))
        assertFalse(line, line.contains(",1230.00,"))
    }

    @Test
    fun aStopOnTheExportedTrackIsWrittenAsAWaypoint() {
        val t = start
        val fixes = (0..30).map { i ->
            val moving = i < 5 || i > 25
            Fix(timeMillis = t + i * 10_000L, latitude = 42.5, longitude = -8.8 + (if (i <= 5) i else if (i > 25) i - 20 else 5) * 0.0015, speedMps = if (moving) 10.0 else 0.0)
        }
        val loaded = LoadedRide(
            RideDocument(id = "s", title = "Stop", segmentIds = listOf("s1")),
            listOf(LoadedSegment(SegmentDocument("s1", startMillis = t, endMillis = fixes.last().timeMillis, closeKind = CloseKind.SESSION_CLOSED), fixes, emptyList())),
        )

        assertTrue(RideExporter.write(loaded, RideExportFormat.GPX, RideSettings(), ZoneOffset.UTC).contains("<wpt "))
    }
}
