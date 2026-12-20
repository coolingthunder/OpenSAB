package com.opensab.domain.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GarageGeofenceMonitorTest {

    // Vigo center reference point.
    private val homeLat = 42.2328
    private val homeLon = -8.7226

    // ~500m north of home.
    private val farLat = 42.2373
    private val farLon = -8.7226

    // ~170m north of home (outside 100m radius, inside 100m + 100m hysteresis).
    private val edgeLat = 42.2343
    private val edgeLon = -8.7226

    private val homeAction = GarageAction(
        id = "home",
        name = "Casa",
        url = "https://ha.local/webhook/open",
        geofence = GarageGeofence(latitude = homeLat, longitude = homeLon, radiusMeters = 100),
    )

    @Test
    fun startingSessionInsideGarageDoesNotPromptUntilRiderLeavesAndReturns() {
        val monitor = GarageGeofenceMonitor(exitHysteresisMeters = 100.0, cooldownMillis = 60_000L)
        val actions = listOf(homeAction)

        // Bike turned on inside the garage: must NOT prompt.
        assertNull(monitor.onLocation(homeLat, homeLon, nowMillis = 0L, actions = actions))

        // GPS jitter to 170m (still within radius + hysteresis): still INSIDE, must NOT re-arm.
        assertNull(monitor.onLocation(edgeLat, edgeLon, nowMillis = 10_000L, actions = actions))
        assertNull(monitor.onLocation(homeLat, homeLon, nowMillis = 20_000L, actions = actions))

        // Rider leaves to 500m away (outside radius + hysteresis): arms the fence.
        assertNull(monitor.onLocation(farLat, farLon, nowMillis = 30_000L, actions = actions))

        // Rider comes back home: prompts!
        assertEquals(homeAction, monitor.onLocation(homeLat, homeLon, nowMillis = 40_000L, actions = actions))
    }

    @Test
    fun approachingFromOutsideTriggersOnceAndRespectsCooldown() {
        val monitor = GarageGeofenceMonitor(exitHysteresisMeters = 100.0, cooldownMillis = 300_000L)
        val actions = listOf(homeAction)

        assertNull(monitor.onLocation(farLat, farLon, nowMillis = 1_000L, actions = actions))
        assertEquals(homeAction, monitor.onLocation(homeLat, homeLon, nowMillis = 10_000L, actions = actions))

        // Staying inside does not re-trigger.
        assertNull(monitor.onLocation(homeLat, homeLon, nowMillis = 20_000L, actions = actions))

        // Leaving and coming back before cooldown expires does not re-trigger.
        assertNull(monitor.onLocation(farLat, farLon, nowMillis = 30_000L, actions = actions))
        assertNull(monitor.onLocation(homeLat, homeLon, nowMillis = 100_000L, actions = actions))

        // Leaving and coming back AFTER cooldown expires triggers again.
        assertNull(monitor.onLocation(farLat, farLon, nowMillis = 320_000L, actions = actions))
        assertEquals(homeAction, monitor.onLocation(homeLat, homeLon, nowMillis = 350_000L, actions = actions))
    }

    @Test
    fun actionsWithoutGeofenceAreIgnored() {
        val monitor = GarageGeofenceMonitor()
        val manualOnly = homeAction.copy(id = "manual", geofence = null)
        assertNull(monitor.onLocation(farLat, farLon, nowMillis = 0L, actions = listOf(manualOnly)))
        assertNull(monitor.onLocation(homeLat, homeLon, nowMillis = 5_000L, actions = listOf(manualOnly)))
    }
}
