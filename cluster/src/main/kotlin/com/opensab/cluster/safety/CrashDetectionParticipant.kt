package com.opensab.cluster.safety

import com.opensab.domain.safety.AccelerometerSource
import com.opensab.domain.safety.CrashAlertSettings
import com.opensab.domain.safety.CrashDetector
import com.opensab.sab.session.SabSession
import com.opensab.sab.session.SessionParticipant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/**
 * Session-scoped participant that monitors inertial accelerometer samples only while the bike is
 * connected and crash detection is enabled with an emergency contact phone.
 *
 * **Owner:** [com.opensab.sab.session.SabSessionController].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CrashDetectionParticipant(
    private val controller: CrashAlertController,
    private val settings: Flow<CrashAlertSettings>,
    private val accelerometerSource: AccelerometerSource,
    private val detector: CrashDetector = CrashDetector(),
) : SessionParticipant {

    override val name: String = "crash-detection"

    private var watchJob: Job? = null

    override fun onSessionStarted(session: SabSession) {
        detector.reset()
        controller.attach(session.scope)
        watchJob?.cancel()
        watchJob = session.scope.launch {
            settings.distinctUntilChanged().flatMapLatest { cfg ->
                if (cfg.enabled && cfg.emergencyContactPhone.isNotBlank()) {
                    detector.reset()
                    accelerometerSource.samples().let { samples ->
                        kotlinx.coroutines.flow.flow {
                            var waitingForIdle = false
                            samples.collect { sample ->
                                if (waitingForIdle && !controller.state.value.isRealAlertActive()) {
                                    detector.reset()
                                    waitingForIdle = false
                                }
                                val event = detector.onSample(sample, cfg.sensitivity)
                                if (event != null) {
                                    waitingForIdle = true
                                    emit(event)
                                }
                            }
                        }
                    }
                } else {
                    emptyFlow()
                }
            }.collect {
                controller.startCountdown(isSimulation = false)
            }
        }
    }

    override fun onSessionClosing(session: SabSession) {
        watchJob?.cancel()
        watchJob = null
        controller.detach()
        detector.reset()
    }
}
