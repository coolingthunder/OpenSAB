package com.opensab.cluster.ai

import com.opensab.domain.ai.LocalAiEngine
import com.opensab.sab.session.SabSession
import com.opensab.sab.session.SessionParticipant

/**
 * Ties [MessageAiCoordinator] and [LocalAiEngine] memory lifecycle to a BLE session.
 *
 * Registered right after `message` in `OrchestratorModule.provideSessionParticipants` so reverse
 * teardown cancels pending inference and requests a non-blocking native model unload before the
 * message source stops.
 */
class LocalAiSessionParticipant(
    private val coordinator: MessageAiCoordinator,
    private val engine: LocalAiEngine,
) : SessionParticipant {
    override val name: String = "local-ai"

    override fun onSessionStarted(session: SabSession) {
        engine.setSessionActive(true)
        coordinator.start(session.scope)
    }

    override fun onSessionClosing(session: SabSession) {
        coordinator.reset()
        engine.setSessionActive(false)
    }
}
