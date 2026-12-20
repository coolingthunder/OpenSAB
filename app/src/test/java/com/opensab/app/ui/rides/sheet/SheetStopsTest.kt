package com.opensab.app.ui.rides.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SheetStopsTest {

    @Test
    fun onAPhoneTheStopsAreTheHeaderHalfAndTheTop() =
        assertEquals(mapOf(SheetStop.PEEK to 1_500f, SheetStop.HALF to 1_000f, SheetStop.FULL to 0f), SheetStops.anchors(2_000, 500, halfHeightPx = 1_000, minHalfGapPx = 0))

    /** Landscape on a short phone: half the screen would sit below the header. */
    @Test
    fun aHeaderTallerThanHalfTheScreenLeavesNoHalfStop() =
        assertEquals(mapOf(SheetStop.PEEK to 400f, SheetStop.FULL to 0f), SheetStops.anchors(1_000, 600, halfHeightPx = 500, minHalfGapPx = 0))

    @Test
    fun aHeaderTallerThanTheScreenPeeksFromTheTop() =
        assertEquals(mapOf(SheetStop.PEEK to 0f, SheetStop.FULL to 0f), SheetStops.anchors(800, 900, halfHeightPx = 400, minHalfGapPx = 0))

    @Test
    fun backFromTheTopOrHalfLowersTheSheetAndFromThePeekLeaves() {
        assertEquals(SheetStop.PEEK, SheetStops.back(SheetStop.FULL))
        assertEquals(SheetStop.PEEK, SheetStops.back(SheetStop.HALF))
        assertNull(SheetStops.back(SheetStop.PEEK))
    }

    /** Re-framing while the finger drags would make the route shake under it. */
    @Test
    fun whileTheSheetMovesTheMapGetsNoNewMargin() = assertNull(SheetStops.settledHeight(1_200f, 1_000f, SheetStop.HALF, 2_000))

    @Test
    fun settledAtHalfTheMarginIsTheSheetHeight() = assertEquals(1_000, SheetStops.settledHeight(1_000f, 1_000f, SheetStop.HALF, 2_000))

    @Test
    fun atTheTopTheMapKeepsItsFraming() = assertNull(SheetStops.settledHeight(0f, 0f, SheetStop.FULL, 2_000))

    private val stops = mapOf(SheetStop.PEEK to 1_500f, SheetStop.HALF to 1_000f, SheetStop.FULL to 0f)

    @Test
    fun aSlowReleaseGoesToTheClosestStop() {
        assertEquals(SheetStop.HALF, SheetStops.target(stops, offsetPx = 1_150f, velocityPx = 0f, velocityThresholdPx = 500f))
        assertEquals(SheetStop.PEEK, SheetStops.target(stops, offsetPx = 1_300f, velocityPx = 100f, velocityThresholdPx = 500f))
    }

    /** A flick goes one stop further in its direction, wherever the finger let go. */
    @Test
    fun aFlickGoesToTheNextStopInItsDirection() {
        assertEquals(SheetStop.HALF, SheetStops.target(stops, offsetPx = 1_450f, velocityPx = -2_000f, velocityThresholdPx = 500f))
        assertEquals(SheetStop.PEEK, SheetStops.target(stops, offsetPx = 1_050f, velocityPx = 2_000f, velocityThresholdPx = 500f))
        assertEquals(SheetStop.FULL, SheetStops.target(stops, offsetPx = 0f, velocityPx = -2_000f, velocityThresholdPx = 500f))
    }

    /** Landscape at a large font: half sits 5 px above the peek, a stop nobody could tell apart. */
    @Test
    fun aHalfStopBarelyAboveThePeekIsLeftOut() =
        assertEquals(mapOf(SheetStop.PEEK to 505f, SheetStop.FULL to 0f), SheetStops.anchors(1_000, 495, halfHeightPx = 500, minHalfGapPx = 48))

    /** A list flung back to its top hands its leftover speed to a sheet that never moved. */
    @Test
    fun aReleaseLeavesARestingSheetWhereItIs() {
        assertEquals(false, SheetStops.shouldSettle(offsetPx = 0f, settledAnchorPx = 0f))
        assertEquals(true, SheetStops.shouldSettle(offsetPx = 120f, settledAnchorPx = 0f))
    }

    /** Half is as tall as the header plus the chart block, so the chart shows with the map. */
    @Test
    fun theHalfStopIsAsTallAsTheHeaderAndTheChart() =
        assertEquals(1_300f, SheetStops.anchors(2_000, 400, halfHeightPx = 700, minHalfGapPx = 0).getValue(SheetStop.HALF))

    @Test
    fun theHalfStopNeverCoversMoreThanTwoThirdsOfTheMap() =
        assertEquals(700f, SheetStops.anchors(2_000, 400, halfHeightPx = 1_800, minHalfGapPx = 0).getValue(SheetStop.HALF))

    /** Back pressed while the sheet is still on its way up lowers it, it does not leave the ride. */
    @Test
    fun backIsTheSheetsWhileItRisesFromThePeek() {
        assertEquals(true, SheetStops.backHandled(settled = SheetStop.PEEK, target = SheetStop.FULL))
        assertEquals(true, SheetStops.backHandled(settled = SheetStop.HALF, target = SheetStop.HALF))
        assertEquals(false, SheetStops.backHandled(settled = SheetStop.PEEK, target = SheetStop.PEEK))
    }

    @Test
    fun tappingTheHandleWalksThroughTheStops() {
        assertEquals(SheetStop.HALF, SheetStops.nextOnTap(SheetStop.PEEK, hasHalf = true))
        assertEquals(SheetStop.FULL, SheetStops.nextOnTap(SheetStop.HALF, hasHalf = true))
        assertEquals(SheetStop.PEEK, SheetStops.nextOnTap(SheetStop.FULL, hasHalf = true))
        assertEquals(SheetStop.FULL, SheetStops.nextOnTap(SheetStop.PEEK, hasHalf = false))
    }
    @Test
    fun scrollingUpFoldsTheHeaderUntilItIsGoneAndHandsBackTheRest() {
        assertEquals(30f to -30f, SheetStops.foldHeader(fold = 0f, maxFold = 200f, delta = -30f))
        assertEquals(200f to -20f, SheetStops.foldHeader(fold = 180f, maxFold = 200f, delta = -50f))
    }

    @Test
    fun scrollingDownUnfoldsTheHeaderBeforeAnythingElse() {
        assertEquals(150f to 50f, SheetStops.foldHeader(fold = 200f, maxFold = 200f, delta = 50f))
        assertEquals(0f to 20f, SheetStops.foldHeader(fold = 20f, maxFold = 200f, delta = 50f))
        assertEquals(0f to 0f, SheetStops.foldHeader(fold = 0f, maxFold = 200f, delta = 50f))
    }
}
