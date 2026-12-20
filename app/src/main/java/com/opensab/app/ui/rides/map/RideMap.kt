package com.opensab.app.ui.rides.map

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opensab.app.ui.rides.map.maplibre.MapLibreRideMapEngine
import com.opensab.app.ui.rides.map.maplibre.StreetRideMap
import com.opensab.domain.geo.LatLon
import com.opensab.domain.settings.RideMapLayer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** A tap on the map: where, and how many metres a fingertip covers there at the current zoom. */
data class MapTap(val position: LatLon, val toleranceMeters: Double)

/** One-shot request to ease the map camera onto a specific point; [id] distinguishes repeated taps on the same point. */
data class CameraFocus(val id: Long, val position: LatLon)

/** Engine-neutral handle to capture the current rendered map frame as a bitmap (e.g. for ride postcards). */
fun interface MapSnapshotter {
    fun capture(onReady: (Bitmap?) -> Unit)
}

/**
 * The port every ride map goes through. A screen hands it a [RideMapScene] and never learns which
 * engine draws it; [backdrop] picks the adapter.
 */
@Composable
fun RideMap(
    scene: RideMapScene,
    backdrop: MapBackdrop,
    modifier: Modifier = Modifier,
    onTap: (MapTap) -> Unit = {},
    framing: MapFraming = MapFraming(),
    controlsBottomPx: () -> Int = { 0 },
    focus: CameraFocus? = null,
    onFocusConsumed: (Long) -> Unit = {},
    onReplayActiveChange: (Boolean) -> Unit = {},
    onPickLayer: ((RideMapLayer) -> Unit)? = null,
    calloutPosition: LatLon? = null,
    callout: (@Composable () -> Unit)? = null,
    replayHud: (@Composable (Int) -> Unit)? = null,
    onReplayPointChange: (Int?) -> Unit = {},
    poolable: Boolean = true,
    onSnapshotterReady: (MapSnapshotter?) -> Unit = {},
) {
    when (backdrop) {
        MapBackdrop.OwnTrace -> {
            // The own trace has no camera to ease: a focus is spent on arrival.
            LaunchedEffect(focus?.id) { focus?.let { onFocusConsumed(it.id) } }
            LaunchedEffect(Unit) { onSnapshotterReady(null) }
            CanvasRideMap(scene, modifier, onTap, framing, controlsBottomPx)
        }
        MapBackdrop.Streets, is MapBackdrop.Satellite -> {
            val context = LocalContext.current
            val engine = remember { mapEngine(context) }
            StreetRideMap(
                engine = engine,
                scene = scene,
                modifier = modifier,
                onTap = onTap,
                framing = framing,
                controlsBottomPx = controlsBottomPx,
                imagery = (backdrop as? MapBackdrop.Satellite)?.imagery,
                focus = focus,
                onFocusConsumed = onFocusConsumed,
                onReplayActiveChange = onReplayActiveChange,
                onPickLayer = onPickLayer,
                calloutPosition = calloutPosition,
                callout = callout,
                replayHud = replayHud,
                onReplayPointChange = onReplayPointChange,
                poolable = poolable,
                onSnapshotterReady = onSnapshotterReady,
            )
        }
    }
}

/** The backdrop for a scene with these bounds, following the rider's settings live. */
@Composable
fun rememberMapBackdrop(bounds: SceneBounds?): MapBackdrop {
    val viewModel: StreetMapViewModel = hiltViewModel()
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    return remember(bounds, choice) { MapBackdrops.choose(bounds, choice.streetMap, choice.layer) }
}

/** Saves the layer the rider picks on a ride's map. */
@Composable
fun rememberMapLayerPicker(): (RideMapLayer) -> Unit {
    val viewModel: StreetMapViewModel = hiltViewModel()
    return remember(viewModel) { viewModel::pick }
}

/** When the rides list may warm the map engine, which can fetch the street style: never while recording. */
object MapWarmUp {
    fun wanted(streetMap: Boolean, hasRides: Boolean, recording: Boolean): Boolean = streetMap && hasRides && !recording
}

/**
 * Pre-warms MapLibre and the theme's street style while the rider is on the rides list, only when
 * street maps are enabled, there is at least one ride to open and no ride is recording.
 */
@Composable
fun WarmRideMap(hasRides: Boolean, recording: Boolean) {
    val viewModel: StreetMapViewModel = hiltViewModel()
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val context = LocalContext.current
    LaunchedEffect(choice.streetMap, choice.layer, hasRides, recording, dark) {
        if (MapWarmUp.wanted(choice.streetMap, hasRides, recording)) {
            mapEngine(context).warm(dark, satellite = choice.layer == RideMapLayer.SATELLITE)
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal fun interface RideMapEntryPoint {
    fun mapLibreEngine(): MapLibreRideMapEngine
}

private fun mapEngine(context: Context): MapLibreRideMapEngine =
    EntryPointAccessors.fromApplication(context.applicationContext, RideMapEntryPoint::class.java)
        .mapLibreEngine()
