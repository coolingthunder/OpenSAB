package com.opensab.domain.ride

import com.opensab.domain.weather.WeatherConditionType
import kotlinx.serialization.Serializable

/** The weather of a ride, from the readings recorded during it. Its places also name the ride. */
@Serializable
data class RideWeather(
    val startCelsius: Double,
    val minCelsius: Double,
    val maxCelsius: Double,
    val mostFrequent: WeatherConditionType,
    val startPlace: String? = null,
    val endPlace: String? = null,
) {
    companion object {
        fun of(events: List<RideEvent>): RideWeather? {
            val readings = events.filterIsInstance<RideEvent.Weather>().sortedBy { it.timeMillis }
            if (readings.isEmpty()) return null
            val places = readings.mapNotNull { it.place?.takeIf(String::isNotBlank) }
            return RideWeather(
                startCelsius = readings.first().celsius,
                minCelsius = readings.minOf { it.celsius },
                maxCelsius = readings.maxOf { it.celsius },
                mostFrequent = readings.groupingBy { it.condition }.eachCount().maxBy { it.value }.key,
                startPlace = places.firstOrNull(),
                endPlace = places.lastOrNull(),
            )
        }
    }
}
