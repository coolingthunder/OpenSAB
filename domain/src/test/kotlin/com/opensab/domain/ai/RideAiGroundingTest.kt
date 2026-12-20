package com.opensab.domain.ai

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RideAiGroundingTest {
    private val ride = RideAiInput(
        12.1, "km", 13, 56, 90, "km/h", 83, 65, 150,
        18, 30, 21, 32, 2, "CB650R", RideAiInput.TimeOfDay.MORNING,
    )

    private fun parse(note: String, input: RideAiInput = ride, title: String = "CB650R") =
        AiResponseParser.parseRideSummary("""{"title":"$title","note":"$note"}""", input)

    @Test fun eca0RejectsMountainAndKilometresOfAltitudeIndependently() {
        val low = ride.copy(distanceValue = 2.0, climbMeters = 6, maxAltitudeMeters = 7)
        assertNull(parse("7 km de altitud", low, "Ruta de montaña en CB650R"))
        assertNull(parse("7 m de altitud", low, "Ruta de montaña en CB650R"))
        assertNull(parse("7 km de altitud", low))
        assertNull(parse("2 km de altitud", low))
        assertNotNull(parse("2 km con 6 m de desnivel y 7 m de altitud", low))
    }

    @Test fun pixel3e8cRejectsMinutesAsDistance() {
        assertNull(parse("13,04 km en 13 min"))
        assertNull(parse("Morning ride", title = "13.04 km"))
    }

    @Test fun pixel5963RejectsFlatClaims() {
        for (claim in listOf("sin desnivel", "terreno llano", "flat", "No elevation gain")) {
            assertNull(claim, parse(claim, ride.copy(climbMeters = 40)))
        }
        assertNotNull(parse("Sin desnivel", ride.copy(climbMeters = 0)))
    }

    @Test fun missingElevationCannotSupportMountainClaims() {
        val unknown = ride.copy(climbMeters = null, maxAltitudeMeters = null)
        for (claim in listOf("Puerto", "Mountain pass", "alpine", "83 m gain")) {
            assertNull(claim, parse(claim, unknown))
        }
        assertNotNull(parse("Mountain pass", unknown.copy(maxAltitudeMeters = 300)))
    }

    @Test fun rejectsInventedQuantitiesAndSwappedMetrics() {
        for (claim in listOf(
            "12 mi", "56 mph", "110 km/h", "90 km/h average", "83 m de altitud",
            "150 m de desnivel", "50 min", "2 h", "41 grados", "45°", "19 curvas", "1 stop",
            "12 km and 99 stops", "32° left",
        )) assertNull(claim, parse(claim))
    }

    @Test fun fallbackAlsoChecksUnitsWhenTheNumberMatchesDistance() {
        for (claim in listOf("12 km elevation", "Velocidad media de 12 km", "12 km de elevación")) {
            assertNull(claim, AiResponseParser.parseRideSummary("Title: Morning\nNote: $claim", ride))
        }
    }

    @Test fun allowsRoundedAndCompoundQuantities() {
        assertNotNull(parse("12 km en 13 min, media de 56 km/h, 18 curvas, 2 paradas y 32 grados."))
        assertNotNull(parse("12.1 mi in 1 h 13 min, 90 mph peak, 83 m gain, 18 curves, 2 stops, 21° left.",
            ride.copy(distanceUnitLabel = "mi", speedUnitLabel = "mph", movingMinutes = 73)))
    }
}
