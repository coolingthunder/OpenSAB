package com.opensab.cluster

import com.opensab.domain.music.MusicState
import com.opensab.domain.music.PlaybackStatus
import com.opensab.domain.music.RecordingMusicManager
import com.opensab.sab.protocol.vehicle.DestinationId
import com.opensab.sab.protocol.vehicle.SwitchType
import com.opensab.sab.protocol.vehicle.VehicleInformation
import com.opensab.sab.session.CloseReason
import com.opensab.sab.session.SabSession
import com.opensab.sab.session.SabSessionState
import com.opensab.sab.session.SessionOrigin
import com.opensab.sab.session.closeForTest
import com.opensab.sab.session.crypto.SecuritySession
import com.opensab.sab.session.markConnectedForTest
import com.opensab.sab.session.vehicle.KnownVehicle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoPauseMusicParticipantTest {

    private val vehicle = KnownVehicle(
        macAddress = "AA:BB:CC:DD:EE:FF",
        displayName = "Honda CB650R",
        vehicleInfo = VehicleInformation(
            vehicleType = 0x01,
            displayCapability = byteArrayOf(0x01, 0x02),
            switchType = SwitchType.TYPE_B,
            categoryId = 0x01,
            seriesCode = "RH10",
            destinationId = DestinationId.EU,
        )
    )

    private fun TestScope.connectedSession() = SabSession(
        id = 1,
        macAddress = vehicle.macAddress,
        origin = SessionOrigin.RECEIVER,
        parent = backgroundScope.coroutineContext,
        stallThreshold = null,
        onCloseRequested = { _, _ -> }
    ).apply {
        markConnectedForTest(SabSessionState.Connected(vehicle, SecuritySession(vehicle.macAddress, ByteArray(16))))
    }

    @Test
    fun pausesOnceOnCloseWhenEnabledAndPlaying() = runTest {
        val music = RecordingMusicManager().apply { state.value = MusicState(status = PlaybackStatus.PLAYING) }
        val session = connectedSession()
        val participant = AutoPauseMusicParticipant(music, enabled = flowOf(true))

        participant.onSessionStarted(session)
        runCurrent()
        participant.onSessionClosing(session)

        assertEquals(1, music.pauseCalls)
        session.closeForTest(CloseReason.DISCONNECT)
    }

    @Test
    fun doesNothingOnCloseWhenDisabled() = runTest {
        val music = RecordingMusicManager().apply { state.value = MusicState(status = PlaybackStatus.PLAYING) }
        val session = connectedSession()
        val participant = AutoPauseMusicParticipant(music, enabled = flowOf(false))

        participant.onSessionStarted(session)
        runCurrent()
        participant.onSessionClosing(session)

        assertEquals(0, music.pauseCalls)
        session.closeForTest(CloseReason.DISCONNECT)
    }

    @Test
    fun doesNothingOnCloseWhenAlreadyPaused() = runTest {
        val music = RecordingMusicManager().apply { state.value = MusicState(status = PlaybackStatus.PAUSED) }
        val session = connectedSession()
        val participant = AutoPauseMusicParticipant(music, enabled = flowOf(true))

        participant.onSessionStarted(session)
        runCurrent()
        participant.onSessionClosing(session)

        assertEquals(0, music.pauseCalls)
        session.closeForTest(CloseReason.DISCONNECT)
    }

    @Test
    fun respectsSettingToggledMidSession() = runTest {
        val music = RecordingMusicManager().apply { state.value = MusicState(status = PlaybackStatus.PLAYING) }
        val enabled = MutableStateFlow(false)
        val session = connectedSession()
        val participant = AutoPauseMusicParticipant(music, enabled = enabled)

        participant.onSessionStarted(session)
        runCurrent()
        enabled.value = true
        runCurrent()
        participant.onSessionClosing(session)

        assertEquals(1, music.pauseCalls)
        session.closeForTest(CloseReason.DISCONNECT)
    }
}
