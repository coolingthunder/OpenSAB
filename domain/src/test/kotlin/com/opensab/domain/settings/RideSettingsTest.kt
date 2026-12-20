package com.opensab.domain.settings

import com.opensab.domain.ride.RideGnssMode
import com.opensab.domain.ride.store.RideRetention
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RideSettingsTest {

    private val lenientJson = Json { ignoreUnknownKeys = true }

    @Test
    fun theDefaultsAreTheRidersDecisions() {
        with(RideSettings()) {
            assertTrue(enabled)
            assertEquals(RideGnssMode.BALANCED, gnssMode)
            assertEquals(15, mergeWindowMinutes)
            assertEquals(RideRetention.FOREVER, retention)
            assertEquals(0, exportTrimMeters)
            assertEquals(emptyList<PrivateZone>(), privateZones)
            assertTrue(streetMap)
        }
    }

    @Test
    fun settingsSavedBeforeTheRideLogReadWithItsDefaults() {
        val stored = lenientJson.decodeFromString(AppSettings.serializer(), """{"autoConnect":false}""")

        assertFalse(stored.autoConnect)
        assertEquals(RideSettings(), stored.rides)
    }

    @Test
    fun theMergeWindowIsClampedToAnHour() {
        assertEquals(60 * 60_000L, RideSettings(mergeWindowMinutes = 90).mergeWindowMillis)
        assertEquals(0L, RideSettings(mergeWindowMinutes = -5).mergeWindowMillis)
    }
}
