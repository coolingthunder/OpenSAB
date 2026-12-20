package com.opensab.domain.ride.store

import com.opensab.domain.ride.RideSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class CloseKind {
    /** The session closed; [SegmentDocument.closeReason] says why. */
    SESSION_CLOSED,
    LOW_BATTERY,

    /** The process died with the segment open; closed on recovery at its last fix. */
    TRUNCATED,

    /** Not one valid fix: the segment is deleted and never shown. */
    NO_FIX,
}

/** `segment.json`: written once, when the segment closes. Its absence is what marks a truncated segment. */
@Serializable
data class SegmentDocument(
    val id: String,
    val sessionId: Long? = null,
    val startMillis: Long,
    val endMillis: Long,
    val closeKind: CloseKind,
    val closeReason: String? = null,
    val fixCount: Int = 0,
    val endLatitude: Double? = null,
    val endLongitude: Double? = null,
)

/** `ride.json`: what the rider edits plus the derived summary. Every field has a default, so old files read. */
@Serializable
data class RideDocument(
    val id: String,
    val title: String? = null,
    val notes: String = "",
    val favorite: Boolean = false,
    val vehicleAddress: String? = null,
    val vehicleName: String? = null,
    val segmentIds: List<String> = emptyList(),
    val summary: RideSummary? = null,
    /** True when a segment of this ride could not be read; the ride stays, shown as unsupported. */
    val unsupported: Boolean = false,
)

object RideJson {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encodeRide(document: RideDocument): String = json.encodeToString(RideDocument.serializer(), document)

    fun decodeRide(text: String): RideDocument = json.decodeFromString(RideDocument.serializer(), text)

    fun encodeSegment(document: SegmentDocument): String = json.encodeToString(SegmentDocument.serializer(), document)

    fun decodeSegment(text: String): SegmentDocument = json.decodeFromString(SegmentDocument.serializer(), text)
}
