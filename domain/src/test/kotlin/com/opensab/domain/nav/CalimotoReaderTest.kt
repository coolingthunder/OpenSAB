package com.opensab.domain.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalimotoReaderTest {

    private fun calimoto(
        title: String?,
        text: String? = null,
        shortCriticalText: String? = null
    ) = NavigationNotification(
        packageName = "com.calimoto.calimoto",
        arrow = null,
        title = title,
        text = text,
        subText = null,
        progress = 0,
        progressMax = 1000,
        shortCriticalText = shortCriticalText
    )

    // ---- Vectors from real dumps (2026-12-21, Calimoto, English, metric) -------------------------

    /** Dump 1: a roundabout, exit 2. */
    @Test
    fun theRoundaboutCaptureReadsItsDistanceStreetAndExit() {
        val read = CalimotoReader.read(
            calimoto(
                title = "in 700 meters At the roundabout, take exit 2",
                text = "At the roundabout, take exit 2 onto Albert I-laan",
                shortCriticalText = "75 km"
            )
        )!!

        assertEquals("700 m", read.distanceFormatted)
        assertEquals("Albert I-laan", read.streetName)
        assertEquals("At the roundabout, take exit 2", read.title)
        assertEquals(ManeuverType.ROUNDABOUT_STRAIGHT, read.maneuver)
        assertNull(read.etaFormatted)
    }

    /** Dump 2: a turn, five identical readings of the same notification. */
    @Test
    fun theTurnRightCaptureReadsItsDistanceAndStreet() {
        val read = CalimotoReader.read(
            calimoto(
                title = "in 2 kilometers Turn right",
                text = "Turn right onto Leemstraat",
                shortCriticalText = "4 km"
            )
        )!!

        assertEquals("2 km", read.distanceFormatted)
        assertEquals("Leemstraat", read.streetName)
        assertEquals("Turn right", read.title)
        assertEquals(ManeuverType.TURN_RIGHT, read.maneuver)
    }

    /** The chip changed from "75 km" to "4 km" across routes: it is not the distance to the maneuver. */
    @Test
    fun theStatusChipIsNeverTheManeuverDistance() {
        val read = CalimotoReader.read(calimoto("Turn left", text = "Turn left onto Leemstraat", shortCriticalText = "4 km"))!!

        assertEquals("", read.distanceFormatted)
    }

    // ---- Routing flag ----------------------------------------------------------------------------

    @Test
    fun calimotoAcceptsOnlyItsForegroundServiceNotification() {
        assertTrue(CalimotoReader.accepts(category = null, isForegroundService = true))
        assertFalse(CalimotoReader.accepts(category = "navigation", isForegroundService = false))
        assertFalse(CalimotoReader.accepts(category = null, isForegroundService = false))
    }

    // ---- Not guidance ----------------------------------------------------------------------------

    @Test
    fun anEmptyTitleIsNotGuidance() {
        assertNull(CalimotoReader.read(calimoto(null)))
        assertNull(CalimotoReader.read(calimoto("  ")))
    }

    /** A foreground notification that is not a route instruction (recording only, say) is not read. */
    @Test
    fun textThatIsNeitherDistancePrefixedNorAManeuverIsNotGuidance() {
        assertNull(CalimotoReader.read(calimoto("Calimoto", text = "Ride in progress")))
    }

    // ---- Wording not yet seen from Calimoto: common navigation phrasing, unverified ---------------

    @Test
    fun anUnknownInstructionWithADistanceIsStillGuidance() {
        val read = CalimotoReader.read(calimoto("in 300 meters Do something new", text = "Do something new onto Rue X"))!!

        assertEquals(ManeuverType.UNKNOWN, read.maneuver)
        assertEquals("300 m", read.distanceFormatted)
        assertEquals("Rue X", read.streetName)
    }

    @Test
    fun unitsAreAbbreviatedAndSingularFormsWork() {
        fun distance(title: String) = CalimotoReader.read(calimoto("$title Turn left"))!!.distanceFormatted

        assertEquals("1 km", distance("in 1 kilometer"))
        assertEquals("1.5 km", distance("in 1.5 kilometers"))
        assertEquals("1,5 km", distance("in 1,5 kilometers"))
        assertEquals("0.3 mi", distance("in 0.3 miles"))
        assertEquals("500 ft", distance("in 500 feet"))
        assertEquals("50 m", distance("in 50 meters"))
        assertEquals("50 xyz", distance("in 50 xyz"))
    }

    @Test
    fun sidesAndSharpnessOfTurns() {
        fun maneuver(phrase: String) = CalimotoReader.read(calimoto("in 100 meters $phrase"))!!.maneuver

        assertEquals(ManeuverType.TURN_LEFT, maneuver("Turn left"))
        assertEquals(ManeuverType.TURN_RIGHT, maneuver("Turn right"))
        assertEquals(ManeuverType.TURN_SLIGHT_LEFT, maneuver("Turn slight left"))
        assertEquals(ManeuverType.TURN_SLIGHT_RIGHT, maneuver("Bear right"))
        assertEquals(ManeuverType.TURN_SHARP_LEFT, maneuver("Turn sharp left"))
        assertEquals(ManeuverType.TURN_SHARP_RIGHT, maneuver("Make a sharp right"))
    }

    @Test
    fun uTurnForkRampMergeAndStraight() {
        fun maneuver(phrase: String) = CalimotoReader.read(calimoto("in 100 meters $phrase"))!!.maneuver

        assertEquals(ManeuverType.UTURN, maneuver("Make a U-turn"))
        assertEquals(ManeuverType.FORK_LEFT, maneuver("Keep left"))
        assertEquals(ManeuverType.FORK_RIGHT, maneuver("Keep right at the fork"))
        assertEquals(ManeuverType.RAMP_RIGHT, maneuver("Take the exit on the right"))
        assertEquals(ManeuverType.MERGE, maneuver("Merge onto the motorway"))
        assertEquals(ManeuverType.STRAIGHT, maneuver("Continue straight"))
    }

    /** Without "in <distance>" the whole title is the instruction, and the distance is empty. */
    @Test
    fun aTitleWithoutADistanceIsTheInstructionAlone() {
        val read = CalimotoReader.read(calimoto("Turn left", text = "Turn left onto Kerkstraat"))!!

        assertEquals("", read.distanceFormatted)
        assertEquals("Turn left", read.title)
        assertEquals("Kerkstraat", read.streetName)
        assertEquals(ManeuverType.TURN_LEFT, read.maneuver)
    }

    @Test
    fun arrivalReadsItsSide() {
        fun maneuver(phrase: String) = CalimotoReader.read(calimoto(phrase))!!.maneuver

        assertEquals(ManeuverType.DESTINATION, maneuver("You have arrived at your destination"))
        assertEquals(ManeuverType.DESTINATION_LEFT, maneuver("Your destination is on the left"))
        assertEquals(ManeuverType.DESTINATION_RIGHT, maneuver("Your destination is on the right"))
    }

    /** The exit number stands in for the exit angle on a roundabout driven on the right. */
    @Test
    fun roundaboutExitsMapFromTheirNumber() {
        fun maneuver(phrase: String) = CalimotoReader.read(calimoto("in 100 meters $phrase"))!!.maneuver

        assertEquals(ManeuverType.ROUNDABOUT_RIGHT, maneuver("At the roundabout, take exit 1"))
        assertEquals(ManeuverType.ROUNDABOUT_STRAIGHT, maneuver("At the roundabout, take exit 2"))
        assertEquals(ManeuverType.ROUNDABOUT_LEFT, maneuver("At the roundabout, take exit 3"))
        assertEquals(ManeuverType.ROUNDABOUT_UTURN, maneuver("At the roundabout, take exit 4"))
        assertEquals(ManeuverType.ROUNDABOUT_UTURN, maneuver("At the roundabout, take exit 6"))
        assertEquals(ManeuverType.ROUNDABOUT_STRAIGHT, maneuver("At the roundabout, take the second exit"))
        assertEquals(ManeuverType.ROUNDABOUT_LEFT, maneuver("At the roundabout, take the 3rd exit"))
        assertEquals(ManeuverType.ROUNDABOUT, maneuver("Enter the roundabout"))
        assertEquals(ManeuverType.ROUNDABOUT_LEFT, maneuver("At the roundabout, turn left"))
    }

    /** A street name never decides the maneuver: only what comes before "onto" is read. */
    @Test
    fun aStreetNameWithAKeywordDoesNotChangeTheManeuver() {
        val read = CalimotoReader.read(
            calimoto("in 100 meters Turn right onto Rue de la Gauche", text = "Turn right onto Rue de la Gauche left")
        )!!

        assertEquals(ManeuverType.TURN_RIGHT, read.maneuver)
        assertEquals("Rue de la Gauche left", read.streetName)
    }
}
