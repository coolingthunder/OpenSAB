package com.opensab.domain.ride.export

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.T0
import com.opensab.domain.ride.east
import com.opensab.domain.ride.fixAt
import com.opensab.domain.settings.PrivateZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Golden vector G9. */
class PrivacyTrimmerTest {

    private val origin = LatLon(42.5, -8.8)
    private val fixes = (0..10).map { fixAt(it.toLong() * 10, east(origin, it * 120.0)) }

    private fun indices(track: ExportableTrack) =
        track.segments.map { segment -> segment.map { fixes.indexOf(it) } }

    @Test
    fun trimmingThreeHundredMetresKeepsIndicesThreeToSeven() {
        val track = PrivacyTrimmer.trim(listOf(fixes), trimMeters = 300, zones = emptyList())

        assertEquals(listOf(listOf(3, 4, 5, 6, 7)), indices(track))
    }

    @Test
    fun aPrivateZoneSplitsTheSegmentInTwo() {
        val zone = PrivateZone(fixes[5].latitude, fixes[5].longitude, radiusMeters = 100)

        val track = PrivacyTrimmer.trim(listOf(fixes), trimMeters = 300, zones = listOf(zone))

        assertEquals(listOf(listOf(3, 4), listOf(6, 7)), indices(track))
    }

    @Test
    fun theDefaultSettingsExportAllElevenFixes() {
        val track = PrivacyTrimmer.trim(listOf(fixes), trimMeters = 0, zones = emptyList())

        assertEquals(listOf((0..10).toList()), indices(track))
    }

    @Test
    fun eachSegmentIsTrimmedAtItsOwnEnds() {
        val track = PrivacyTrimmer.trim(listOf(fixes, fixes), trimMeters = 300, zones = emptyList())

        assertEquals(listOf(listOf(3, 4, 5, 6, 7), listOf(3, 4, 5, 6, 7)), indices(track))
    }

    @Test
    fun aSegmentLeftEmptyIsDropped() {
        val short = fixes.take(2)

        assertEquals(emptyList<List<Int>>(), indices(PrivacyTrimmer.trim(listOf(short), 300, emptyList())))
        assertEquals(T0, fixes.first().timeMillis)
    }

    /** Out and back past the start: the fixes near it are dropped and the line does not cross them. */
    @Test
    fun comingBackPastTheStartSplitsTheSegmentInsteadOfJoiningAcrossIt() {
        val outAndBack = (0..10).map { fixAt(it.toLong() * 10, east(origin, it * 120.0)) } +
            (1..20).map { fixAt(100L + it * 10, east(origin, 1_200.0 - it * 120.0)) }

        val track = PrivacyTrimmer.trim(listOf(outAndBack), trimMeters = 300, zones = emptyList())

        for (piece in track.segments) {
            piece.zipWithNext().forEach { (a, b) ->
                assertTrue(com.opensab.domain.geo.GeoMath.haversineMeters(a.position, b.position) < 200.0)
            }
        }
    }
}
