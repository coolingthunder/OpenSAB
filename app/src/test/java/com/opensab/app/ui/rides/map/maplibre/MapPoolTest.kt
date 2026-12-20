package com.opensab.app.ui.rides.map.maplibre

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPoolTest {

    private val parkable = MapPool.Release(poolable = true, slotFree = true, styleReady = true, activityAlive = true)

    @Test
    fun aStyledFullScreenMapIsParkedWhileItsActivityLives() {
        assertTrue(MapPool.shouldPark(parkable))
    }

    @Test
    fun aMapWhoseActivityIsGoingAwayIsDestroyedNotParked() {
        assertFalse(MapPool.shouldPark(parkable.copy(activityAlive = false)))
    }

    @Test
    fun aPreviewMapIsNeverParked() {
        assertFalse(MapPool.shouldPark(parkable.copy(poolable = false)))
    }

    @Test
    fun aMapIsNotParkedWhenTheSlotIsTakenOrItsStyleNeverLoaded() {
        assertFalse(MapPool.shouldPark(parkable.copy(slotFree = false)))
        assertFalse(MapPool.shouldPark(parkable.copy(styleReady = false)))
    }

    @Test
    fun anActivityIsAliveOnlyWhenNotFinishingDestroyedOrChangingConfiguration() {
        assertTrue(MapPool.activityAlive(finishing = false, destroyed = false, changingConfigurations = false))
        assertFalse(MapPool.activityAlive(finishing = true, destroyed = false, changingConfigurations = false))
        assertFalse(MapPool.activityAlive(finishing = false, destroyed = true, changingConfigurations = false))
        assertFalse(MapPool.activityAlive(finishing = false, destroyed = false, changingConfigurations = true))
    }
}
