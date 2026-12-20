package com.opensab.cluster.safety

import com.opensab.domain.audio.Cue
import com.opensab.domain.audio.CuePlayer
import com.opensab.domain.message.SmsSender
import com.opensab.domain.safety.CrashAlertSettings
import com.opensab.domain.safety.EmergencySmsFormatter
import com.opensab.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Live state of an active crash alert countdown or SOS dispatch. */
sealed interface CrashAlertState {
    data object Idle : CrashAlertState
    data class Countdown(val secondsRemaining: Int, val isSimulation: Boolean = false) : CrashAlertState
    data class SosSent(val isSimulation: Boolean = false) : CrashAlertState
    data object SosFailed : CrashAlertState

    fun isSimulationState(): Boolean = when (this) {
        is Countdown -> isSimulation
        is SosSent -> isSimulation
        Idle, SosFailed -> false
    }

    fun isRealAlertActive(): Boolean = when (this) {
        is Countdown -> !isSimulation
        is SosSent -> !isSimulation
        SosFailed -> true
        Idle -> false
    }
}

/**
 * Single owner of the crash-alert countdown and emergency SMS dispatch.
 *
 * **Owner:** [CrashDetectionParticipant] attaches/detaches the session [CoroutineScope].
 * Any handlebar press cancels immediately via [cancel]; if the countdown reaches zero without
 * cancellation, dispatches the SOS SMS (unless [isSimulation] is true).
 *
 * All transitions of [scope], [countdownJob], [activeRunId], and [_state] are serialized under
 * [lock] because UI simulations run on the main thread while session monitoring runs on the
 * session dispatcher.
 */
class CrashAlertController(
    private val smsSender: SmsSender,
    private val cuePlayer: CuePlayer,
    private val currentSettings: () -> CrashAlertSettings,
    private val lastKnownPosition: suspend () -> Pair<Double, Double>? = { null },
    private val currentVehicleName: () -> String? = { null },
    private val resultDisplayMillis: Long = DEFAULT_RESULT_DISPLAY_MILLIS,
) {
    private val _state = MutableStateFlow<CrashAlertState>(CrashAlertState.Idle)
    val state: StateFlow<CrashAlertState> = _state.asStateFlow()

    private val lock = Any()
    private var activeRunId: Long = 0L
    private var scope: CoroutineScope? = null
    private var countdownJob: Job? = null

    fun attach(sessionScope: CoroutineScope) {
        synchronized(lock) {
            scope = sessionScope
        }
    }

    fun detach() {
        val jobToCancel = synchronized(lock) {
            ++activeRunId
            val job = countdownJob
            countdownJob = null
            _state.value = CrashAlertState.Idle
            scope = null
            job
        }
        jobToCancel?.cancel()
    }

    fun startCountdown(isSimulation: Boolean = false, overrideScope: CoroutineScope? = null) {
        val settings = currentSettings()
        val totalSeconds = settings.normalizedCountdownSeconds()

        var jobToCancel: Job? = null
        var jobToStart: Job? = null
        synchronized(lock) {
            val targetScope = overrideScope ?: scope ?: return
            if (!targetScope.isActive) return
            val currentState = _state.value
            val canStart = currentState is CrashAlertState.Idle ||
                (!isSimulation && currentState.isSimulationState())
            if (!canStart) return

            val runId = ++activeRunId
            jobToCancel = countdownJob
            _state.value = CrashAlertState.Countdown(totalSeconds, isSimulation = isSimulation)
            val job = targetScope.launch(start = CoroutineStart.LAZY) {
                try {
                    for (sec in totalSeconds downTo 1) {
                        if (!updateStateIfCurrent(runId, CrashAlertState.Countdown(sec, isSimulation = isSimulation))) {
                            return@launch
                        }
                        if (sec == totalSeconds || sec % 5 == 0 || sec <= 3) {
                            cuePlayer.play(Cue.FAILURE)
                        }
                        delay(1_000L)
                    }

                    if (isSimulation) {
                        Log.i("Simulated crash countdown finished (no SMS sent)")
                        if (!updateStateIfCurrent(runId, CrashAlertState.SosSent(isSimulation = true))) {
                            return@launch
                        }
                        cuePlayer.play(Cue.SUCCESS)
                    } else {
                        val phone = settings.emergencyContactPhone.trim()
                        if (phone.isEmpty()) {
                            Log.w("Crash countdown expired with no emergency phone configured")
                            if (!updateStateIfCurrent(runId, CrashAlertState.SosFailed)) {
                                return@launch
                            }
                            cuePlayer.play(Cue.FAILURE)
                        } else {
                            val pos = resolvePositionBestEffort()
                            val sms = EmergencySmsFormatter.format(
                                latitude = pos?.first,
                                longitude = pos?.second,
                                vehicleName = currentVehicleName(),
                            )
                            val sent = smsSender.send(phone, sms)
                            if (sent) {
                                Log.w("Emergency SOS SMS dispatched")
                                if (!updateStateIfCurrent(runId, CrashAlertState.SosSent(isSimulation = false))) {
                                    return@launch
                                }
                                cuePlayer.play(Cue.SUCCESS)
                            } else {
                                Log.e("Emergency SOS SMS failed")
                                if (!updateStateIfCurrent(runId, CrashAlertState.SosFailed)) {
                                    return@launch
                                }
                                cuePlayer.play(Cue.FAILURE)
                            }
                        }
                    }

                    delay(resultDisplayMillis)
                } finally {
                    resetIfCurrent(runId)
                }
            }
            countdownJob = job
            job.invokeOnCompletion { resetIfCurrent(runId) }
            jobToStart = job
        }
        jobToCancel?.cancel()
        val started = jobToStart
        if (started != null) {
            Log.w("Starting crash alert countdown (%ds, simulation=%s)", totalSeconds, isSimulation)
            started.start()
        }
    }

    fun cancel(playCue: Boolean = true, simulationOnly: Boolean = false) {
        val jobToCancel = synchronized(lock) {
            val current = _state.value
            if (current is CrashAlertState.Idle) return
            if (simulationOnly && !current.isSimulationState()) return
            ++activeRunId
            val job = countdownJob
            countdownJob = null
            _state.value = CrashAlertState.Idle
            job
        }
        jobToCancel?.cancel()
        Log.i("Crash alert cancelled by rider")
        if (playCue) {
            cuePlayer.play(Cue.LEAVE)
        }
    }

    private fun updateStateIfCurrent(runId: Long, next: CrashAlertState): Boolean = synchronized(lock) {
        if (activeRunId != runId) return false
        _state.value = next
        true
    }

    private fun resetIfCurrent(runId: Long) {
        synchronized(lock) {
            if (activeRunId == runId) {
                countdownJob = null
                _state.value = CrashAlertState.Idle
            }
        }
    }

    private suspend fun resolvePositionBestEffort(): Pair<Double, Double>? = try {
        withTimeoutOrNull(LOCATION_LOOKUP_TIMEOUT_MILLIS) {
            lastKnownPosition()
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w(e, "Crash SOS location lookup failed; dispatching without coordinates")
        null
    }

    companion object {
        const val DEFAULT_RESULT_DISPLAY_MILLIS = 5_000L
        const val LOCATION_LOOKUP_TIMEOUT_MILLIS = 3_000L
    }
}
