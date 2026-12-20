package com.opensab.cluster.garage

import com.opensab.domain.garage.GarageGeofenceMonitor
import com.opensab.domain.garage.GarageSettings
import com.opensab.domain.ride.GnssRequest
import com.opensab.domain.ride.RidePositionSource
import com.opensab.sab.session.SabSession
import com.opensab.sab.session.SessionParticipant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * Session-scoped participant that monitors configured garage geofences while the bike is connected.
 *
 * **Owner:** [com.opensab.sab.session.SabSessionController] starts and stops it with every BLE
 * session. Only requests GNSS fixes when garage actions are enabled, at least one action defines a
 * geofence, and location permission is granted.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GarageGeofenceParticipant(
    private val controller: GaragePromptController,
    private val settings: Flow<GarageSettings>,
    private val locationGranted: StateFlow<Boolean>,
    private val positionSource: RidePositionSource,
    private val monitor: GarageGeofenceMonitor = GarageGeofenceMonitor(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : SessionParticipant {

    override val name: String = "garage"

    private var watchJob: Job? = null

    override fun onSessionStarted(session: SabSession) {
        monitor.reset()
        controller.attach(session.scope)
        watchJob?.cancel()
        watchJob = session.scope.launch {
            combine(settings.distinctUntilChanged(), locationGranted) { garage, granted ->
                val activeAction = controller.activePrompt.value?.action
                if (activeAction != null && (!garage.enabled || garage.actions.none { it == activeAction })) {
                    controller.dismiss()
                }
                if (garage.enabled && granted && garage.actions.any { it.geofence != null }) {
                    garage.actions
                } else {
                    emptyList()
                }
            }.distinctUntilChanged().flatMapLatest { actions ->
                if (actions.isEmpty()) {
                    emptyFlow()
                } else {
                    positionSource.fixes(GEOFENCE_GNSS_REQUEST).let { fixes ->
                        kotlinx.coroutines.flow.flow {
                            fixes.collect { fix ->
                                val triggered = monitor.onLocation(
                                    latitude = fix.position.latitude,
                                    longitude = fix.position.longitude,
                                    nowMillis = nowMillis(),
                                    actions = actions,
                                )
                                if (triggered != null) emit(triggered)
                            }
                        }
                    }
                }
            }.collect { action ->
                controller.present(action)
            }
        }
    }

    override fun onSessionClosing(session: SabSession) {
        watchJob?.cancel()
        watchJob = null
        controller.detach()
        monitor.reset()
    }

    companion object {
        val GEOFENCE_GNSS_REQUEST = GnssRequest(
            intervalMillis = 5_000L,
            minDistanceMeters = 15.0,
            maxUpdateDelayMillis = 0L,
        )
    }
}
