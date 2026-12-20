package com.opensab.domain.ride

import com.opensab.domain.call.CallInfo
import com.opensab.domain.call.CallStatus
import com.opensab.domain.message.MessageInfo
import com.opensab.domain.music.MusicState
import com.opensab.domain.music.TrackMetadata
import com.opensab.domain.nav.ManeuverType
import com.opensab.domain.nav.NavInstruction
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RideMarkersTest {

    private fun call(status: CallStatus) = CallInfo("Ana", "600", status)

    private suspend fun markers(
        calls: List<CallInfo?> = emptyList(),
        navigation: List<NavInstruction?> = emptyList(),
        music: List<MusicState> = emptyList(),
        messages: List<MessageInfo?> = emptyList(),
    ) = RideMarkers.of(
        calls = if (calls.isEmpty()) emptyFlow() else flowOf(*calls.toTypedArray()),
        navigation = if (navigation.isEmpty()) emptyFlow() else flowOf(*navigation.toTypedArray()),
        music = if (music.isEmpty()) emptyFlow() else flowOf(*music.toTypedArray()),
        messages = if (messages.isEmpty()) emptyFlow() else flowOf(*messages.toTypedArray()),
    ).toList()

    @Test
    fun aRingingCallThenActiveIsIncomingAndAnswered() = runTest {
        assertEquals(
            listOf(MarkerKind.CALL_INCOMING, MarkerKind.CALL_ANSWERED),
            markers(calls = listOf(null, call(CallStatus.RINGING), call(CallStatus.ACTIVE), null))
        )
    }

    @Test
    fun anActiveCallThatNeverRangIsOutgoing() = runTest {
        assertEquals(listOf(MarkerKind.CALL_OUTGOING), markers(calls = listOf(null, call(CallStatus.ACTIVE))))
    }

    @Test
    fun guidanceStartingAndEndingAreTwoMarkers() = runTest {
        val instruction = NavInstruction("Turn left", "Rúa Nova", "200 m", ManeuverType.values().first())

        assertEquals(
            listOf(MarkerKind.NAV_STARTED, MarkerKind.NAV_ENDED),
            markers(navigation = listOf(null, instruction, instruction.copy(distanceFormatted = "100 m"), null))
        )
    }

    @Test
    fun aNewTrackIsAMarkerButTheOnePlayingAtTheStartIsNot() = runTest {
        val playing = MusicState(metadata = TrackMetadata(title = "Uno", artist = "A"))

        assertEquals(
            listOf(MarkerKind.MUSIC_TRACK_CHANGED),
            markers(music = listOf(playing, playing.copy(volumePercent = 50), playing.copy(metadata = TrackMetadata(title = "Dos", artist = "A"))))
        )
    }

    @Test
    fun aMessageShownIsAMarker() = runTest {
        assertEquals(
            listOf(MarkerKind.MESSAGE_READ),
            markers(messages = listOf(null, MessageInfo(sender = "Ana", body = "hola", timestamp = 1L), null))
        )
    }

    /** The message on screen when the ride starts was read before it: only a new one is a marker. */
    @Test
    fun theMessageAlreadyShownWhenTheRideStartsIsNoMarker() = runTest {
        val old = MessageInfo(sender = "Ana", body = "hola", timestamp = 1L)

        assertEquals(
            listOf(MarkerKind.MESSAGE_READ),
            markers(messages = listOf(old, old, null, old.copy(timestamp = 2L)))
        )
    }
}
