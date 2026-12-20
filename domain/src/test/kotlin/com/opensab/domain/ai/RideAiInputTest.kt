package com.opensab.domain.ai

import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.metrics.AltitudeSource
import com.opensab.domain.ride.metrics.CurveStats
import com.opensab.domain.ride.metrics.ElevationStats
import com.opensab.domain.settings.RideDistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RideAiInputTest {

    @Test
    fun projectsMetricsAndNeverIncludesEncodedGpsPreview() {
        val secretPolyline = "SECRET_ENCODED_GPS_POLYLINE_42_8"
        val summary = RideSummary(
            summaryVersion = 1,
            startMillis = 1_700_000_000_000L,
            endMillis = 1_700_003_600_000L,
            distanceMeters = 52_340.0,
            durationMillis = 3_600_000L,
            movingMillis = 3_000_000L,
            averageMovingSpeedMps = 17.5,
            maxSpeedMps = 28.0,
            elevation = ElevationStats(AltitudeSource.GNSS, gainMeters = 620.4, lossMeters = 610.2, maxMeters = 510.6),
            curves = CurveStats(left = 40, right = 44, curvinessDegreesPerKm = 240.2),
            maxLeanLeftDegrees = 32.4,
            maxLeanRightDegrees = 35.6,
            preview = secretPolyline,
        )

        val input = RideAiInput.from(summary, "Honda CB650R", RideDistanceUnit.KILOMETERS, RideAiInput.TimeOfDay.MORNING)
        val prompt = AiPrompts.rideSummary(input, "es")

        assertEquals(52.3, input.distanceValue, 0.01)
        assertEquals("km", input.distanceUnitLabel)
        assertEquals(50, input.movingMinutes)
        assertEquals(63, input.averageSpeedValue)
        assertEquals(101, input.maxSpeedValue)
        assertEquals(620, input.climbMeters)
        assertEquals(84, input.curveCount)
        assertEquals(32, input.maxLeanLeftDegrees)
        assertEquals(36, input.maxLeanRightDegrees)
        assertFalse("GPS preview polyline must never leak into AI prompt", prompt.contains(secretPolyline))
    }
}
