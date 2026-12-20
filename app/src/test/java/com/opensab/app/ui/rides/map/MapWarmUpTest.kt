package com.opensab.app.ui.rides.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapWarmUpTest {

    @Test
    fun theRidesListWarmsTheMapWhenStreetsAreOnAndThereIsARideToOpen() {
        assertTrue(MapWarmUp.wanted(streetMap = true, hasRides = true, recording = false))
    }

    @Test
    fun nothingIsFetchedWhileARideRecords() {
        assertFalse(MapWarmUp.wanted(streetMap = true, hasRides = true, recording = true))
    }

    @Test
    fun nothingIsFetchedWithTheStreetMapOffOrNoRide() {
        assertFalse(MapWarmUp.wanted(streetMap = false, hasRides = true, recording = false))
        assertFalse(MapWarmUp.wanted(streetMap = true, hasRides = false, recording = false))
    }
}
