package com.opensab.app.ui.rides

import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

data class RideFilter(
    val vehicle: String? = null,
    val favoritesOnly: Boolean = false,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)

/** [durationMillis] is time out, start to end, the same figure each ride's row shows. */
data class RideTotals(val distanceMeters: Double = 0.0, val durationMillis: Long = 0, val rides: Int = 0) {
    operator fun plus(ride: RideDocument): RideTotals = RideTotals(
        distanceMeters + (ride.summary?.distanceMeters ?: 0.0),
        durationMillis + (ride.summary?.durationMillis ?: 0),
        rides + 1,
    )
}

data class RideMonth(val month: YearMonth, val rides: List<RideDocument>, val totals: RideTotals)

data class RidesHeader(val month: RideTotals, val year: RideTotals)

/** The log as the rider sees it, in the phone's zone. Pure: no Android, no clock. */
object RidesPresentation {

    fun months(rides: List<RideDocument>, zone: ZoneId, filter: RideFilter, query: String): List<RideMonth> {
        val needle = fold(query.trim())
        return rides
            .filter { matches(it, zone, filter) && (needle.isEmpty() || fold(it.title.orEmpty() + "\n" + it.notes).contains(needle)) }
            .sortedByDescending { it.summary?.startMillis ?: 0L }
            .groupBy { YearMonth.from(localDate(it, zone)) }
            .map { (month, inMonth) -> RideMonth(month, inMonth, inMonth.fold(RideTotals()) { acc, ride -> acc + ride }) }
    }

    fun vehicles(rides: List<RideDocument>): List<String> =
        rides.mapNotNull { it.vehicleName?.takeIf(String::isNotBlank) }.distinct().sorted()

    fun header(rides: List<RideDocument>, zone: ZoneId, today: LocalDate): RidesHeader {
        val thisMonth = YearMonth.from(today)
        var month = RideTotals()
        var year = RideTotals()
        for (ride in rides) {
            val day = localDate(ride, zone)
            if (day.year == today.year) year += ride
            if (YearMonth.from(day) == thisMonth) month += ride
        }
        return RidesHeader(month, year)
    }

    fun localDate(ride: RideDocument, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(ride.summary?.startMillis ?: 0L).atZone(zone).toLocalDate()

    private fun matches(ride: RideDocument, zone: ZoneId, filter: RideFilter): Boolean {
        if (filter.vehicle != null && ride.vehicleName != filter.vehicle) return false
        if (filter.favoritesOnly && !ride.favorite) return false
        val day = localDate(ride, zone)
        if (filter.from != null && day.isBefore(filter.from)) return false
        if (filter.to != null && day.isAfter(filter.to)) return false
        return true
    }

    /** Lower case without diacritics, so "cebréiro" finds "Cebreiro". */
    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
}

object RideUnits {
    private const val METERS_PER_MILE = 1_609.344

    fun distance(meters: Double, unit: RideDistanceUnit): Double = when (unit) {
        RideDistanceUnit.KILOMETERS -> meters / 1_000.0
        RideDistanceUnit.MILES -> meters / METERS_PER_MILE
    }

    fun speed(metersPerSecond: Double, unit: RideDistanceUnit): Double = when (unit) {
        RideDistanceUnit.KILOMETERS -> metersPerSecond * 3.6
        RideDistanceUnit.MILES -> metersPerSecond * 3_600.0 / METERS_PER_MILE
    }

    /** Something counted per kilometre, counted per [unit] instead. */
    fun perDistance(perKilometre: Double, unit: RideDistanceUnit): Double = when (unit) {
        RideDistanceUnit.KILOMETERS -> perKilometre
        RideDistanceUnit.MILES -> perKilometre * METERS_PER_MILE / 1_000.0
    }
}
