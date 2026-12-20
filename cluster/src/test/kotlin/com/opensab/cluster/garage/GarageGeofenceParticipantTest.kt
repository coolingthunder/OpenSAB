package com.opensab.cluster.garage

import com.opensab.domain.audio.NoCuePlayer
import com.opensab.domain.garage.GarageAction
import com.opensab.domain.garage.GarageGeofence
import com.opensab.domain.garage.GarageSettings
import com.opensab.domain.garage.GarageTriggerResult
import com.opensab.domain.garage.InMemoryGarageSecretStore
import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.RidePositionSource
import com.opensab.sab.session.CloseReason
import com.opensab.sab.session.SabSession
import com.opensab.sab.session.SessionOrigin
import com.opensab.sab.session.closeForTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GarageGeofenceParticipantTest {

    private val homeLat = 42.2328
    private val homeLon = -8.7226
    private val farLat = 42.2373
    private val farLon = -8.7226

    private val homeAction = GarageAction(
        id = "home",
        name = "Casa",
        url = "https://ha.local/api/webhook/garage",
        geofence = GarageGeofence(latitude = homeLat, longitude = homeLon, radiusMeters = 100),
    )

    private fun fix(lat: Double, lon: Double, timeMillis: Long) = Fix(
        timeMillis = timeMillis,
        latitude = lat,
        longitude = lon,
        horizontalAccuracyMeters = 5.0,
        satellites = 10,
    )

    private fun TestScope.newSession() = SabSession(
        id = 1,
        macAddress = "AA:BB:CC:DD:EE:FF",
        origin = SessionOrigin.RECEIVER,
        parent = backgroundScope.coroutineContext,
        stallThreshold = null,
        onCloseRequested = { _, _ -> },
    )

    @Test
    fun requestsGnssOnlyWhenEnabledWithGeofenceAndLocationGrantedAndPresentsOnEntry() = runTest {
        val fixes = MutableSharedFlow<Fix>(extraBufferCapacity = 8)
        var activeCollectors = 0
        val positionSource = RidePositionSource {
            fixes
                .onStart { activeCollectors++ }
                .onCompletion { activeCollectors-- }
        }
        val settings = MutableStateFlow(GarageSettings(enabled = false, actions = listOf(homeAction)))
        val locationGranted = MutableStateFlow(false)
        var clock = 1_000L
        val controller = GaragePromptController(
            webhookClient = { _, _ -> GarageTriggerResult.Success(200) },
            secretStore = InMemoryGarageSecretStore(),
            cuePlayer = NoCuePlayer,
        )
        val participant = GarageGeofenceParticipant(
            controller = controller,
            settings = settings,
            locationGranted = locationGranted,
            positionSource = positionSource,
            nowMillis = { clock },
        )
        val session = newSession()

        participant.onSessionStarted(session)
        runCurrent()
        assertEquals(0, activeCollectors)

        // Enabling without location permission still does not start GNSS.
        settings.value = settings.value.copy(enabled = true)
        runCurrent()
        assertEquals(0, activeCollectors)

        // Granting location starts GNSS collection.
        locationGranted.value = true
        runCurrent()
        assertEquals(1, activeCollectors)

        // Rider starts outside, then enters the geofence -> presents prompt.
        fixes.tryEmit(fix(farLat, farLon, clock))
        runCurrent()
        assertNull(controller.activePrompt.value)

        clock += 10_000L
        fixes.tryEmit(fix(homeLat, homeLon, clock))
        runCurrent()
        assertEquals(homeAction, controller.activePrompt.value?.action)

        // Closing session cancels GNSS collection and clears active prompt.
        participant.onSessionClosing(session)
        runCurrent()
        assertEquals(0, activeCollectors)
        assertNull(controller.activePrompt.value)
        session.closeForTest(CloseReason.DISCONNECT)
    }

    @Test
    fun dismissesActivePromptWhenActionIsEditedOrDeletedInSettings() = runTest {
        val fixes = MutableSharedFlow<Fix>(extraBufferCapacity = 8)
        val settings = MutableStateFlow(GarageSettings(enabled = true, actions = listOf(homeAction)))
        val locationGranted = MutableStateFlow(true)
        var clock = 1_000L
        val controller = GaragePromptController(
            webhookClient = { _, _ -> GarageTriggerResult.Success(200) },
            secretStore = InMemoryGarageSecretStore(),
            cuePlayer = NoCuePlayer,
        )
        val participant = GarageGeofenceParticipant(
            controller = controller,
            settings = settings,
            locationGranted = locationGranted,
            positionSource = RidePositionSource { fixes },
            nowMillis = { clock },
        )
        val session = newSession()

        participant.onSessionStarted(session)
        runCurrent()

        fixes.tryEmit(fix(farLat, farLon, clock))
        runCurrent()
        clock += 10_000L
        fixes.tryEmit(fix(homeLat, homeLon, clock))
        runCurrent()
        assertEquals(homeAction, controller.activePrompt.value?.action)

        // Editing the action URL in settings must dismiss the stale prompt.
        settings.value = settings.value.copy(
            actions = listOf(homeAction.copy(url = "https://other.local/webhook"))
        )
        runCurrent()
        assertNull(controller.activePrompt.value)

        participant.onSessionClosing(session)
        session.closeForTest(CloseReason.DISCONNECT)
    }
}
