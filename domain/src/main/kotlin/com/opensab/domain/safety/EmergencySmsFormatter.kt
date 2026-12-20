package com.opensab.domain.safety

import java.util.Locale

/** Builds a concise, human-readable SOS SMS with an optional OpenStreetMap coordinate link. */
object EmergencySmsFormatter {

    fun format(
        latitude: Double?,
        longitude: Double?,
        vehicleName: String? = null,
    ): String = buildString {
        append("SOS OpenSAB: possible motorcycle crash detected")
        val bike = vehicleName?.trim().orEmpty()
        if (bike.isNotEmpty()) {
            append(" (").append(bike).append(')')
        }
        append('.')
        if (latitude != null && longitude != null) {
            val lat = String.format(Locale.US, "%.5f", latitude)
            val lon = String.format(Locale.US, "%.5f", longitude)
            append(" Location: https://www.openstreetmap.org/?mlat=").append(lat).append("&mlon=").append(lon)
        } else {
            append(" GPS location unavailable.")
        }
    }
}
