package com.opensab.app.ui.rides

import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.metrics.AltitudeSource
import com.opensab.domain.ride.metrics.CurveStats
import com.opensab.domain.ride.metrics.ElevationStats
import com.opensab.domain.ride.store.RideDocument
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class RideStatsPresentationTest {

    private fun ride(
        id: String,
        start: String,
        km: Double,
        vehicle: String = "CB650R",
        gain: Double? = null,
        maxSpeed: Double? = null,
        lean: Double? = null,
        curviness: Double = 0.0,
    ): RideDocument {
        val t = Instant.parse(start).toEpochMilli()
        return RideDocument(
            id = id,
            vehicleName = vehicle,
            summary = RideSummary(
                1, t, t + 3_600_000, km * 1_000, 3_600_000, 3_000_000,
                maxSpeedMps = maxSpeed,
                elevation = ElevationStats(AltitudeSource.GNSS, gainMeters = gain),
                curves = CurveStats(0, 0, curviness),
                maxLeanLeftDegrees = lean,
            ),
        )
    }

    private val rides = listOf(
        ride("long", "2026-06-01T10:00:00Z", 210.0, gain = 900.0, maxSpeed = 30.0, curviness = 50.0),
        ride("climb", "2026-06-02T10:00:00Z", 80.0, vehicle = "NT1100", gain = 2_100.0, maxSpeed = 28.0, lean = 31.0, curviness = 120.0),
        ride("fast", "2026-06-03T10:00:00Z", 60.0, gain = 100.0, maxSpeed = 41.0, lean = 22.0, curviness = 80.0),
    )

    @Test
    fun recordsPointAtTheirRides() {
        val records = RideStatsPresentation.records(rides)

        assertEquals("long", records.longest?.rideId)
        assertEquals(210_000.0, records.longest!!.value, 0.0)
        assertEquals("climb", records.mostClimb?.rideId)
        assertEquals("fast", records.fastest?.rideId)
        assertEquals("climb", records.mostLean?.rideId)
        assertEquals("climb", records.curviest?.rideId)
    }

    @Test
    fun withoutDataARecordIsMissingRatherThanZero() {
        val records = RideStatsPresentation.records(listOf(ride("x", "2026-06-01T10:00:00Z", 5.0)))

        assertEquals(null, records.mostClimb)
        assertEquals(null, records.mostLean)
        assertEquals("x", records.longest?.rideId)
    }

    @Test
    fun anIsoWeekThatCrossesTheYearIsOneBar() {
        val newYear = listOf(ride("a", "2026-12-31T10:00:00Z", 10.0), ride("b", "2027-01-02T10:00:00Z", 20.0))

        val weeks = RideStatsPresentation.bars(newYear, ZoneOffset.UTC, StatsPeriod.WEEK, today = LocalDate.of(2027, 1, 3), count = 2)

        assertEquals(listOf(PeriodBar("2026-W53", 30_000.0, 2), PeriodBar("2026-W52", 0.0, 0)).reversed(), weeks)
    }

    @Test
    fun monthsAndYearsEndAtTheCurrentOne() {
        val months = RideStatsPresentation.bars(rides, ZoneOffset.UTC, StatsPeriod.MONTH, today = LocalDate.of(2026, 7, 10), count = 3)

        assertEquals(listOf("2026-05", "2026-06", "2026-07"), months.map { it.key })
        assertEquals(350_000.0, months[1].distanceMeters, 0.0)

        val years = RideStatsPresentation.bars(rides, ZoneOffset.UTC, StatsPeriod.YEAR, today = LocalDate.of(2026, 7, 10), count = 1)
        assertEquals(listOf(PeriodBar("2026", 350_000.0, 3)), years)
    }

    @Test
    fun theGpsOdometerIsPerBike() {
        assertEquals(
            listOf("CB650R" to 270_000.0, "NT1100" to 80_000.0),
            RideStatsPresentation.byBike(rides)
        )
    }

    @Test
    fun aWeekBarReadsAsItsDaysAndAMonthAsItsName() {
        val spanish = java.util.Locale.forLanguageTag("es-ES")

        assertEquals("7–13 dic", RideStatsPresentation.label("2026-W50", StatsPeriod.WEEK, spanish))
        assertEquals("28 dic – 3 ene", RideStatsPresentation.label("2026-W53", StatsPeriod.WEEK, spanish))
        assertEquals("Diciembre 2026", RideStatsPresentation.label("2026-12", StatsPeriod.MONTH, spanish))
        assertEquals("2026", RideStatsPresentation.label("2026", StatsPeriod.YEAR, spanish))
    }

    @Test
    fun underABarAWeekIsItsMondayAndAMonthItsShortName() {
        val spanish = java.util.Locale.forLanguageTag("es-ES")

        assertEquals("7 dic", RideStatsPresentation.shortLabel("2026-W50", StatsPeriod.WEEK, spanish))
        assertEquals("dic", RideStatsPresentation.shortLabel("2026-12", StatsPeriod.MONTH, spanish))
        assertEquals("2026", RideStatsPresentation.shortLabel("2026", StatsPeriod.YEAR, spanish))
    }
    @Test
    fun aShortHistoryStartsTheChartAtItsFirstRideButKeepsAFewBars() {
        val bars = (1..12).map { PeriodBar("k$it", if (it >= 10) 1_000.0 else 0.0, if (it >= 10) 1 else 0) }

        assertEquals(listOf("k7", "k8", "k9", "k10", "k11", "k12"), RideStatsPresentation.fromFirstRide(bars, keep = 6).map { it.key })
        assertEquals(12, RideStatsPresentation.fromFirstRide(bars.map { it.copy(distanceMeters = 1.0) }, keep = 6).size)
    }
}
