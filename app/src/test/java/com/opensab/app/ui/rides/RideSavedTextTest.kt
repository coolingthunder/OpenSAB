package com.opensab.app.ui.rides

import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class RideSavedTextTest {

    @Test
    fun theNoticeReadsDistanceAndDuration() {
        val ride = RideDocument("r", summary = RideSummary(1, 0, 5_520_000, 84_200.0, 5_520_000, 5_000_000))

        assertEquals("84,2 km · 1 h 32 min", RideSavedText.of(ride, RideDistanceUnit.KILOMETERS, Locale.forLanguageTag("es-ES")))
    }

    @Test
    fun aRideWithoutSummaryHasNoNotice() {
        assertNull(RideSavedText.of(RideDocument("r"), RideDistanceUnit.KILOMETERS, Locale.US))
    }
}
