package com.opensab.app.ui.rides

import com.opensab.domain.ride.export.RideExportFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareRideTest {

    @Test
    fun sharingAGpxSendsItWithItsTypeThroughTheAppProvider() {
        assertEquals(
            ShareRide.Spec("com.opensab.journal", "application/gpx+xml", action = ShareRide.Action.SEND),
            ShareRide.spec("com.opensab", RideExportFormat.GPX, ShareRide.Action.SEND)
        )
    }

    @Test
    fun openingInAnotherAppIsAViewOfTheGpx() {
        assertEquals(ShareRide.Action.VIEW, ShareRide.spec("com.opensab", RideExportFormat.GPX, ShareRide.Action.VIEW).action)
    }

    @Test
    fun theFilesLiveInTheirOwnCacheFolder() {
        assertEquals("rides", ShareRide.CACHE_FOLDER)
    }
}
