package com.opensab.app.ui.rides.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MapFramingTest {

    private val bounds = SceneBounds(42.0, -8.9, 42.1, -8.8)

    /** The key never sees the markers: moving the chart cursor cannot re-frame the camera. */
    @Test
    fun theSameRouteAndMarginsGiveTheSameKeyWhateverTheCursor() =
        assertEquals(MapFraming(bottomPx = 400).key(bounds), MapFraming(bottomPx = 400).key(bounds))

    @Test
    fun aNewSheetMarginOrRouteChangesTheFramingKey() {
        assertNotEquals(MapFraming(bottomPx = 400).key(bounds), MapFraming(bottomPx = 900).key(bounds))
        assertNotEquals(MapFraming().key(bounds), MapFraming().key(SceneBounds(40.0, -3.8, 40.5, -3.6)))
    }

    @Test
    fun withRoomToSpareTheCameraKeepsEveryMargin() =
        assertEquals(MapInsets(topPx = 132, bottomPx = 572), MapFraming(topPx = 100, bottomPx = 500).insets(mapHeightPx = 2_000, sidePx = 32, buttonsPx = 72))

    /** Landscape: the floating buttons' gap goes first, then both margins shrink to leave a quarter. */
    @Test
    fun onAShortMapTheMarginsLeaveAQuarterForTheRoute() {
        val insets = MapFraming(topPx = 100, bottomPx = 700).insets(mapHeightPx = 1_000, sidePx = 32, buttonsPx = 72)
        assertEquals(MapInsets(topPx = 114, bottomPx = 636), insets)
    }

    @Test
    fun droppingTheButtonsGapIsEnoughWhenItLeavesAQuarter() =
        assertEquals(MapInsets(topPx = 132, bottomPx = 532), MapFraming(topPx = 100, bottomPx = 500).insets(mapHeightPx = 900, sidePx = 32, buttonsPx = 72))

    @Test
    fun whileTheSheetMovesTheBottomMarginFollowsItsLiveHeight() =
        assertEquals(MapInsets(topPx = 300, bottomPx = 1_100 + 80), MapFraming(topPx = 260, bottomPx = 800).following(1_100).insets(3_000, 40, 80))

    @Test
    fun aSheetDraggedHighStillLeavesAQuarterOfTheMapForTheRoute() {
        val insets = MapFraming(topPx = 260, bottomPx = 800).following(2_800).insets(3_000, 40, 80)

        assertEquals(3_000 - 3_000 / 4, insets.topPx + insets.bottomPx)
    }
}
