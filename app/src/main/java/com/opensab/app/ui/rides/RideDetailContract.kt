package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.CameraFocus
import com.opensab.app.ui.rides.map.RideColoring
import com.opensab.app.ui.rides.map.RideMapScene
import com.opensab.domain.ai.RideSummarySuggestion
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.RideEvent
import com.opensab.domain.ride.export.RideExportFormat
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import java.io.File
import java.time.ZoneId
import java.time.ZoneOffset

/** One segment as the detail lists it, with the time since the previous one. */
data class SegmentRow(
    val id: String,
    val startMillis: Long,
    val endMillis: Long,
    val distanceMeters: Double,
    val gapBeforeMillis: Long?,
)

/** The values under the chart cursor. */
data class CursorReading(val timeMillis: Long, val distanceMeters: Double, val speedMps: Double?, val altitudeMeters: Double?)

data class RideDetailUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val unsupported: Boolean = false,
    val document: RideDocument? = null,
    val unit: RideDistanceUnit = RideDistanceUnit.KILOMETERS,
    val zone: ZoneId = ZoneOffset.UTC,
    val coloring: RideColoring = RideColoring.SPEED,
    val scene: RideMapScene = RideMapScene(),
    val charts: RideCharts = RideCharts(emptyList(), emptyList(), emptyList()),
    val cursor: Int? = null,
    val reading: CursorReading? = null,
    val segments: List<SegmentRow> = emptyList(),
    val events: List<RideEvent> = emptyList(),
    /** "Join with the previous ride" only makes sense when there is one. */
    val canJoinPrevious: Boolean = false,
    /** Whether a private zone covers the ride's first or last fix: the share sheet's two switches. */
    val startHidden: Boolean = false,
    val endHidden: Boolean = false,
    /** The metres every export trims off both ends, 0 for none. */
    val trimMeters: Int = 0,
    /** Standout moments along the ride: tapping a chip moves the cursor and frames the map there. */
    val highlights: List<RideHighlight> = emptyList(),
    /** Which highlight chip currently owns the cursor, if any. */
    val activeHighlight: HighlightKind? = null,
    /** One-shot camera focus target emitted when a highlight chip is tapped. */
    val focus: CameraFocus? = null,
    /** Privacy-trimmed geometry for the shareable ride postcard. */
    val postcard: RidePostcardData? = null,
    /** All-time personal records this ride holds (empty when the rider has fewer than 2 rides). */
    val recordBadges: List<RideRecordBadge> = emptyList(),
    /** A switch turned off over private zones: they hide that place on every ride, so the rider confirms first. */
    val zoneRemoval: ZoneRemoval? = null,
    val aiSummaryAvailable: Boolean = false,
    val aiSummaryLoading: Boolean = false,
    val autoSummaryLoading: Boolean = false,
    val aiSuggestion: RideSummarySuggestion? = null,
) {
    val isSummaryGenerating: Boolean get() = aiSummaryLoading || autoSummaryLoading
}

/** Taking away the [zones] private zones over the ride's start or end; [alsoOtherEnd] when they cover the other end too. */
data class ZoneRemoval(val start: Boolean, val zones: Int, val alsoOtherEnd: Boolean)

/** One piece of the line under the title in the sheet's header: "CB650R · 12 °C · 2 stops". */

/** Personal all-time records this ride holds among the rider's local library. */
enum class RideRecordBadge {
    LONGEST,
    MOST_CLIMB,
    FASTEST,
    MOST_LEAN,
    CURVIEST,
}
sealed interface PeekPart {
    data class Vehicle(val name: String) : PeekPart
    data class Temperature(val celsius: Int) : PeekPart
    data class Stops(val count: Int) : PeekPart
}

/** The bike, the temperature at the start and the stops, each left out when the ride has none. */
val RideDetailUiState.peekParts: List<PeekPart>
    get() = document?.peekParts().orEmpty()

/** [RideDetailUiState.peekParts] for one ride, so the header reads them without the whole state. */
fun RideDocument.peekParts(): List<PeekPart> = listOfNotNull(
    vehicleName?.takeIf(String::isNotBlank)?.let(PeekPart::Vehicle),
    summary?.weather?.let { PeekPart.Temperature(kotlin.math.round(it.startCelsius).toInt()) },
    summary?.stops?.size?.takeIf { it > 0 }?.let(PeekPart::Stops),
)

sealed interface RideDetailUiIntent {
    data class SetColoring(val coloring: RideColoring) : RideDetailUiIntent
    /** Null lifts the finger. */
    data class MoveCursor(val distanceMeters: Double?) : RideDetailUiIntent
    /** Moves the cursor to a highlight moment and asks the map camera to frame it. */
    data class FocusHighlight(val highlight: RideHighlight) : RideDetailUiIntent
    /** The map has framed focus [id]: it is spent, and coming back to the detail never frames it again. */
    data class FocusConsumed(val id: Long) : RideDetailUiIntent
    /** Tapping on the map snaps the cursor to the closest fix on the route if within range. */
    data class TapMap(val position: LatLon) : RideDetailUiIntent
    data class Rename(val title: String) : RideDetailUiIntent
    data class SetNotes(val notes: String) : RideDetailUiIntent
    data object ToggleFavorite : RideDetailUiIntent
    data class Export(val format: RideExportFormat) : RideDetailUiIntent
    data object OpenIn : RideDetailUiIntent
    data object JoinWithPrevious : RideDetailUiIntent
    data class SplitSegment(val segmentId: String) : RideDetailUiIntent
    data object Delete : RideDetailUiIntent
    /** Covers the ride's first ([start]) or last fix with a private zone, or takes the zones covering it away. */
    data class SetEndHidden(val start: Boolean, val hidden: Boolean) : RideDetailUiIntent
    data object ConfirmZoneRemoval : RideDetailUiIntent
    data object DismissZoneRemoval : RideDetailUiIntent
    /** Turns the export trim on at its default length, or off. */
    data class SetTrim(val on: Boolean) : RideDetailUiIntent
    data object SuggestAiSummary : RideDetailUiIntent
    data class ApplyAiSummary(val title: String, val note: String) : RideDetailUiIntent {
        override fun toString(): String = "ApplyAiSummary(redacted)"
    }
    data object DismissAiSummary : RideDetailUiIntent
    data object Back : RideDetailUiIntent
}

sealed interface RideDetailUiEvent {
    data object NavigateBack : RideDetailUiEvent
    data class Share(val file: File, val mime: String, val action: ShareRide.Action) : RideDetailUiEvent
    data object ExportFailed : RideDetailUiEvent
    data object AiSummaryFailed : RideDetailUiEvent
}
