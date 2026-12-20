package com.opensab.domain.ride

import com.opensab.domain.call.CallInfo
import com.opensab.domain.call.CallStatus
import com.opensab.domain.message.MessageInfo
import com.opensab.domain.music.MusicState
import com.opensab.domain.nav.NavInstruction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * What the sources publish anyway, turned into ride markers: what happened and when, never who
 * called, what the message said or which track played.
 */
object RideMarkers {

    fun of(
        calls: Flow<CallInfo?>,
        navigation: Flow<NavInstruction?>,
        music: Flow<MusicState>,
        messages: Flow<MessageInfo?>,
    ): Flow<MarkerKind> = merge(
        callMarkers(calls),
        navigationMarkers(navigation),
        musicMarkers(music),
        messageMarkers(messages),
    )

    private fun callMarkers(calls: Flow<CallInfo?>): Flow<MarkerKind> = flow {
        var rang = false
        calls.map { it?.status }.distinctUntilChanged().collect { status ->
            when (status) {
                CallStatus.RINGING -> {
                    rang = true
                    emit(MarkerKind.CALL_INCOMING)
                }
                CallStatus.ACTIVE -> emit(if (rang) MarkerKind.CALL_ANSWERED else MarkerKind.CALL_OUTGOING)
                else -> rang = false
            }
        }
    }

    /** Guidance already running when the ride starts counts as started; none running at the start says nothing. */
    private fun navigationMarkers(navigation: Flow<NavInstruction?>): Flow<MarkerKind> = flow {
        var first = true
        navigation.map { it != null }.distinctUntilChanged().collect { active ->
            if (first) {
                first = false
                if (active) emit(MarkerKind.NAV_STARTED)
            } else {
                emit(if (active) MarkerKind.NAV_STARTED else MarkerKind.NAV_ENDED)
            }
        }
    }

    /** The track playing when the ride starts is not a change. */
    private fun musicMarkers(music: Flow<MusicState>): Flow<MarkerKind> =
        music.map { it.metadata.title to it.metadata.artist }
            .distinctUntilChanged()
            .drop(1)
            .filter { (title, _) -> title.isNotBlank() }
            .map { MarkerKind.MUSIC_TRACK_CHANGED }

    /** The message on screen when the ride starts was read before it. */
    private fun messageMarkers(messages: Flow<MessageInfo?>): Flow<MarkerKind> =
        messages.map { message -> message?.let { it.sender to it.timestamp } }
            .distinctUntilChanged()
            .drop(1)
            .filterNotNull()
            .map { MarkerKind.MESSAGE_READ }
}
