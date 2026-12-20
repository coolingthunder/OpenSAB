package com.opensab.domain.ride

import com.opensab.domain.weather.WeatherConditionType
import com.opensab.domain.weather.WmoCaption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideWeatherTest {

    private fun reading(minute: Long, celsius: Double, type: WeatherConditionType, place: String?) =
        RideEvent.Weather(T0 + minute * 60_000, null, null, celsius, type, WmoCaption.UNKNOWN, place)

    @Test
    fun summarizesTheReadingsOfTheRide() {
        val events = listOf(
            reading(0, 18.0, WeatherConditionType.CLOUDY, "Fisterra"),
            RideEvent.Marker(T0 + 1, null, null, MarkerKind.CALL_INCOMING),
            reading(15, 22.0, WeatherConditionType.SUNNY, "Vilanova"),
            reading(30, 20.0, WeatherConditionType.SUNNY, "Cambados"),
        )

        val weather = RideWeather.of(events)!!

        assertEquals(18.0, weather.startCelsius, 1e-9)
        assertEquals(18.0, weather.minCelsius, 1e-9)
        assertEquals(22.0, weather.maxCelsius, 1e-9)
        assertEquals(WeatherConditionType.SUNNY, weather.mostFrequent)
        assertEquals("Fisterra", weather.startPlace)
        assertEquals("Cambados", weather.endPlace)
    }

    @Test
    fun withoutReadingsThereIsNoWeather() {
        assertNull(RideWeather.of(listOf(RideEvent.Marker(T0, null, null, MarkerKind.LINK_LOST))))
    }

    @Test
    fun theSummaryCarriesTheWeatherOfItsEvents() {
        val summary = RideSummarizer.summarize(listOf(referenceRide), listOf(reading(0, 18.0, WeatherConditionType.CLEAR, "A Illa")))!!

        assertEquals("A Illa", summary.weather!!.startPlace)
    }
}
