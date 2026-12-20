package com.opensab.domain.ride.export

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Number and time formatting shared by the writers: always `.` as decimal separator, always UTC. */
internal object ExportFormat {

    private val instant: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)

    fun time(millis: Long): String = instant.format(Instant.ofEpochMilli(millis))

    fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.7f", value)

    fun twoDecimals(value: Double): String = String.format(Locale.ROOT, "%.2f", value)
}
