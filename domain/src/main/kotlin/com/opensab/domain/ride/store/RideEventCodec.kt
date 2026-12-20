package com.opensab.domain.ride.store

import com.opensab.domain.ride.RideEvent
import kotlinx.serialization.SerializationException

data class DecodedEvents(val events: List<RideEvent>, val corruptLines: Int)

/** `events.ndjson`: one event per line. A line that does not parse is skipped and counted, never fatal. */
object RideEventCodec {

    fun encodeLine(event: RideEvent): String = RideJson.json.encodeToString(RideEvent.serializer(), event)

    fun decodeLines(text: String): DecodedEvents {
        var corrupt = 0
        val events = text.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            try {
                RideJson.json.decodeFromString(RideEvent.serializer(), line)
            } catch (_: SerializationException) {
                corrupt++
                null
            } catch (_: IllegalArgumentException) {
                corrupt++
                null
            }
        }.toList()
        return DecodedEvents(events, corrupt)
    }
}
