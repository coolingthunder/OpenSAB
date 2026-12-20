package com.opensab.app.ui.rides

import com.opensab.domain.ride.store.RideDocument
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

enum class StatsPeriod { WEEK, MONTH, YEAR }

/** One bar: an ISO week (`2026-W53`), a month (`2026-06`) or a year (`2026`). */
data class PeriodBar(val key: String, val distanceMeters: Double, val rides: Int)

data class RideRecord(val rideId: String, val value: Double)

data class RideRecords(
    val longest: RideRecord? = null,
    val mostClimb: RideRecord? = null,
    val fastest: RideRecord? = null,
    val mostLean: RideRecord? = null,
    val curviest: RideRecord? = null,
)

/** The statistics screen, pure. */
object RideStatsPresentation {

    fun records(rides: List<RideDocument>): RideRecords {
        fun best(value: (RideDocument) -> Double?): RideRecord? = rides
            .mapNotNull { ride -> value(ride)?.takeIf { it > 0 }?.let { RideRecord(ride.id, it) } }
            .maxByOrNull { it.value }
        return RideRecords(
            longest = best { it.summary?.distanceMeters },
            mostClimb = best { it.summary?.elevation?.gainMeters },
            fastest = best { it.summary?.maxSpeedMps },
            mostLean = best { ride -> listOfNotNull(ride.summary?.maxLeanLeftDegrees, ride.summary?.maxLeanRightDegrees).maxOrNull() },
            curviest = best { it.summary?.curves?.curvinessDegreesPerKm },
        )
    }

    /** The last [count] periods up to the one holding [today], oldest first, empty periods included. */
    fun bars(rides: List<RideDocument>, zone: ZoneId, period: StatsPeriod, today: LocalDate, count: Int): List<PeriodBar> {
        val keys = (count - 1 downTo 0).map { back ->
            when (period) {
                StatsPeriod.WEEK -> weekKey(today.minusWeeks(back.toLong()))
                StatsPeriod.MONTH -> YearMonth.from(today).minusMonths(back.toLong()).toString()
                StatsPeriod.YEAR -> (today.year - back).toString()
            }
        }
        val grouped = rides.groupBy { ride ->
            val day = RidesPresentation.localDate(ride, zone)
            when (period) {
                StatsPeriod.WEEK -> weekKey(day)
                StatsPeriod.MONTH -> YearMonth.from(day).toString()
                StatsPeriod.YEAR -> day.year.toString()
            }
        }
        return keys.map { key ->
            val inPeriod = grouped[key].orEmpty()
            PeriodBar(key, inPeriod.sumOf { it.summary?.distanceMeters ?: 0.0 }, inPeriod.size)
        }
    }

    /** Drops the empty periods before the first ride, so a short history fills the chart; never fewer than [keep] bars. */
    fun fromFirstRide(bars: List<PeriodBar>, keep: Int): List<PeriodBar> {
        val first = bars.indexOfFirst { it.distanceMeters > 0 }
        if (first < 0) return bars.takeLast(keep)
        return bars.drop(minOf(first, (bars.size - keep).coerceAtLeast(0)))
    }

    /** Distance per bike, most ridden first: a GPS odometer. */
    fun byBike(rides: List<RideDocument>): List<Pair<String, Double>> = rides
        .filter { !it.vehicleName.isNullOrBlank() }
        .groupBy { it.vehicleName!! }
        .map { (bike, list) -> bike to list.sumOf { it.summary?.distanceMeters ?: 0.0 } }
        .sortedByDescending { it.second }

    /** A bar's key as the rider reads it: a week by its days, a month by its name. */
    fun label(key: String, period: StatsPeriod, locale: Locale): String = when (period) {
        StatsPeriod.WEEK -> {
            val monday = monday(key)
            val sunday = monday.plusDays(6)
            val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
            if (monday.month == sunday.month) {
                "${monday.dayOfMonth}–${dayMonth.format(sunday)}"
            } else {
                "${dayMonth.format(monday)} – ${dayMonth.format(sunday)}"
            }.replace(".", "")
        }
        StatsPeriod.MONTH -> DateTimeFormatter.ofPattern("LLLL yyyy", locale)
            .format(YearMonth.parse(key))
            .replaceFirstChar { it.titlecase(locale) }
        StatsPeriod.YEAR -> key
    }

    /** What fits under one bar: a week by its Monday, a month by its short name. */
    fun shortLabel(key: String, period: StatsPeriod, locale: Locale): String = when (period) {
        StatsPeriod.WEEK -> DateTimeFormatter.ofPattern("d MMM", locale).format(monday(key)).replace(".", "")
        StatsPeriod.MONTH -> DateTimeFormatter.ofPattern("LLL", locale).format(YearMonth.parse(key)).replace(".", "")
        StatsPeriod.YEAR -> key
    }

    private fun monday(weekKey: String): LocalDate {
        val (year, week) = weekKey.split("-W").map(String::toInt)
        return LocalDate.of(year, 1, 4).with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week.toLong()).with(DayOfWeek.MONDAY)
    }

    private fun weekKey(day: LocalDate): String =
        "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
}
