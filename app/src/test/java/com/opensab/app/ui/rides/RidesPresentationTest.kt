package com.opensab.app.ui.rides

import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class RidesPresentationTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun ride(id: String, start: String, km: Double, vehicle: String = "CB650R", title: String? = null, notes: String = "", favorite: Boolean = false) =
        RideDocument(
            id = id,
            title = title,
            notes = notes,
            favorite = favorite,
            vehicleName = vehicle,
            summary = java.time.Instant.parse(start).toEpochMilli().let {
                RideSummary(1, it, it + 3_600_000, km * 1_000, 3_600_000, 3_000_000)
            },
        )

    @Test
    fun aRideJustAfterMidnightInSpainBelongsToTheNewMonth() {
        val rides = listOf(ride("a", "2026-06-30T22:30:00Z", 10.0), ride("b", "2026-06-15T10:00:00Z", 20.0))

        val months = RidesPresentation.months(rides, madrid, RideFilter(), query = "")

        assertEquals(listOf(YearMonth.of(2026, 7), YearMonth.of(2026, 6)), months.map { it.month })
        assertEquals(listOf("a"), months[0].rides.map { it.id })
    }

    @Test
    fun aMonthCarriesItsTotals() {
        val rides = listOf(ride("a", "2026-06-20T10:00:00Z", 10.0), ride("b", "2026-06-15T10:00:00Z", 20.0))

        val totals = RidesPresentation.months(rides, ZoneOffset.UTC, RideFilter(), "").single().totals

        assertEquals(RideTotals(distanceMeters = 30_000.0, durationMillis = 7_200_000, rides = 2), totals)
    }

    @Test
    fun filteringByBikeLeavesTheOthersOut() {
        val rides = listOf(ride("a", "2026-06-20T10:00:00Z", 10.0, vehicle = "CB650R"), ride("b", "2026-06-15T10:00:00Z", 20.0, vehicle = "NT1100"))

        val months = RidesPresentation.months(rides, ZoneOffset.UTC, RideFilter(vehicle = "NT1100"), "")

        assertEquals(listOf("b"), months.flatMap { it.rides }.map { it.id })
        assertEquals(listOf("CB650R", "NT1100"), RidesPresentation.vehicles(rides))
    }

    @Test
    fun favouritesAndADateRangeFilterToo() {
        val rides = listOf(
            ride("a", "2026-06-20T10:00:00Z", 10.0, favorite = true),
            ride("b", "2026-05-15T10:00:00Z", 20.0, favorite = true),
            ride("c", "2026-06-10T10:00:00Z", 20.0),
        )
        val filter = RideFilter(favoritesOnly = true, from = LocalDate.of(2026, 6, 1), to = LocalDate.of(2026, 6, 30))

        assertEquals(listOf("a"), RidesPresentation.months(rides, ZoneOffset.UTC, filter, "").flatMap { it.rides }.map { it.id })
    }

    @Test
    fun theSearchLooksInTitlesAndNotesIgnoringCaseAndAccents() {
        val rides = listOf(
            ride("a", "2026-06-20T10:00:00Z", 10.0, title = "Subida a O Cebreiro"),
            ride("b", "2026-06-15T10:00:00Z", 20.0, notes = "Comida en Cambados"),
            ride("c", "2026-06-10T10:00:00Z", 20.0),
        )

        assertEquals(listOf("a"), RidesPresentation.months(rides, ZoneOffset.UTC, RideFilter(), "cebréiro").flatMap { it.rides }.map { it.id })
        assertEquals(listOf("b"), RidesPresentation.months(rides, ZoneOffset.UTC, RideFilter(), "CAMBADOS").flatMap { it.rides }.map { it.id })
    }

    @Test
    fun distancesInKilometresOrMiles() {
        assertEquals(42.3, RideUnits.distance(42_300.0, RideDistanceUnit.KILOMETERS), 1e-9)
        assertEquals(26.284, RideUnits.distance(42_300.0, RideDistanceUnit.MILES), 1e-3)
        assertEquals(100.0, RideUnits.speed(27.7778, RideDistanceUnit.KILOMETERS), 1e-3)
        assertEquals(62.137, RideUnits.speed(27.7778, RideDistanceUnit.MILES), 1e-3)
    }

    @Test
    fun theHeaderTotalsAreTheCurrentMonthAndYear() {
        val rides = listOf(
            ride("a", "2026-06-20T10:00:00Z", 10.0),
            ride("b", "2026-02-15T10:00:00Z", 20.0),
            ride("c", "2025-12-10T10:00:00Z", 40.0),
        )

        val header = RidesPresentation.header(rides, ZoneOffset.UTC, today = LocalDate.of(2026, 6, 25))

        assertEquals(10_000.0, header.month.distanceMeters, 0.0)
        assertEquals(30_000.0, header.year.distanceMeters, 0.0)
        assertEquals(2, header.year.rides)
    }

    @Test
    fun degreesPerKilometreBecomeDegreesPerMileInMiles() {
        assertEquals(100.0, RideUnits.perDistance(100.0, RideDistanceUnit.KILOMETERS), 1e-9)
        assertEquals(160.934, RideUnits.perDistance(100.0, RideDistanceUnit.MILES), 1e-3)
    }
}
