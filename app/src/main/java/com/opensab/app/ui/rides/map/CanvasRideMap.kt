package com.opensab.app.ui.rides.map

import com.opensab.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.opensab.domain.geo.LatLon
import com.opensab.domain.geo.GeoMath
import androidx.compose.runtime.rememberUpdatedState

/**
 * Layer A: the route on a neutral background, no network and no dependency. Pinch to zoom, drag to
 * pan, double tap to reset; the same ramp as every other layer.
 */
@Composable
fun CanvasRideMap(
    scene: RideMapScene,
    modifier: Modifier = Modifier,
    onTap: (MapTap) -> Unit = {},
    framing: MapFraming = MapFraming(),
    controlsBottomPx: () -> Int = { 0 },
) {
    // A new margin or a recentre puts the route back in view, as the street map's camera does.
    val framingKey = framing.key(scene.bounds)
    val currentTap by rememberUpdatedState(onTap)
    var zoom by remember(framingKey) { mutableFloatStateOf(1f) }
    var pan by remember(framingKey) { mutableStateOf(Offset.Zero) }
    var recentres by remember { mutableIntStateOf(0) }
    // Flips twice per gesture at most, where reading zoom and pan here would recompose on every frame.
    val moved by remember(framingKey) { derivedStateOf { zoom != 1f || pan != Offset.Zero } }
    val background = MaterialTheme.colorScheme.background
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val preview = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val haloColor = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface

    val bounds = scene.bounds
    val previews = scene.previews
    val segments = scene.segments
    // The markers move with the cursor: read while drawing, they never rebuild the cached route.
    val markers = rememberUpdatedState(scene.markers)
    val painters = rememberMarkerPainters()

    Box(modifier) {
        Spacer(
            Modifier
                .matchParentSize()
                .pointerInput(framingKey, recentres) {
                    detectTransformGestures { _, panChange, zoomChange, _ ->
                        zoom = (zoom * zoomChange).coerceIn(1f, 40f)
                        pan += panChange
                    }
                }
                .pointerInput(bounds, framingKey) {
                    detectTapGestures(
                        onDoubleTap = {
                            zoom = 1f
                            pan = Offset.Zero
                        },
                        onTap = { touch ->
                            val (projection, top) = framed(bounds, framing, size.width.toFloat(), size.height.toFloat(), 24.dp.toPx())
                                ?: return@detectTapGestures
                            val view = CanvasView(pan.x, pan.y, top, zoom, size.width / 2f, size.height / 2f)
                            val drawn = view.toDrawing(touch.x, touch.y)
                            val position = projection.unproject(drawn)
                            // What a fingertip covers at this zoom, in metres.
                            val edge = projection.unproject(ScreenPoint(drawn.x + TAP_TOLERANCE.toPx() / zoom, drawn.y))
                            currentTap(MapTap(position, GeoMath.haversineMeters(position, edge)))
                        },
                    )
                }
                .drawWithCache {
                    // Projected once per size, route and framing; a pan, a pinch or the cursor only redraws.
                    val step = 32.dp.toPx()
                    val fit = framed(bounds, framing, size.width, size.height, 24.dp.toPx())
                    val projection = fit?.first
                    val top = fit?.second ?: 0f
                    val previewPaths = if (projection == null) emptyList() else previews.map { pathOf(it.map(projection::project)) }
                    val routes = if (projection == null) emptyList() else segments.map { segment ->
                        val points = segment.points.map(projection::project)
                        val pieces = points.zipWithNext().mapIndexed { i, (a, b) ->
                            val start = Offset(a.x, a.y)
                            val end = Offset(b.x, b.y)
                            val brush = Brush.linearGradient(
                                listOf(Color(RideRamp.colorAt(segment.ramp[i])), Color(RideRamp.colorAt(segment.ramp[i + 1]))),
                                start,
                                end,
                            )
                            Triple(start, end, brush)
                        }
                        pathOf(points) to pieces
                    }
                    onDrawBehind {
                        drawRect(background)
                        var x = 0f
                        while (x < size.width) {
                            drawLine(grid, Offset(x, 0f), Offset(x, size.height))
                            x += step
                        }
                        var y = 0f
                        while (y < size.height) {
                            drawLine(grid, Offset(0f, y), Offset(size.width, y))
                            y += step
                        }
                        if (projection == null) return@onDrawBehind
                        withTransform({
                            translate(pan.x, pan.y + top)
                            scale(zoom, zoom, center)
                        }) {
                            val width = 5.dp.toPx() / zoom
                            val previewStroke = Stroke(width * 0.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            previewPaths.forEach { drawPath(it, preview, style = previewStroke) }
                            val haloStroke = Stroke(width * 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            for ((halo, pieces) in routes) {
                                drawPath(halo, haloColor, style = haloStroke)
                                for ((a, b, brush) in pieces) drawLine(brush, a, b, strokeWidth = width, cap = StrokeCap.Round)
                            }
                        }
                        // Badges keep their size whatever the zoom: placed by the transform, drawn after it.
                        val view = CanvasView(pan.x, pan.y, top, zoom, center.x, center.y)
                        for (marker in markers.value) {
                            val p = view.toScreen(projection.project(marker.position))
                            val at = Offset(p.x, p.y)
                            val painter = painters[marker.kind]
                            if (painter != null) {
                                markerBadge(painter, at, marker.kind.badgeSize().toPx())
                            } else {
                                val r = 7.7.dp.toPx()
                                drawCircle(ink.copy(alpha = 0.2f), r * 2.2f, at)
                                dot(at, r, ink, haloColor)
                            }
                        }
                    }
                },
        )
        // Only once the rider has moved the map away from the framing.
        if (scene.segments.isNotEmpty() && moved) {
            FilledTonalIconButton(
                onClick = {
                    zoom = 1f
                    pan = Offset.Zero
                    recentres++
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset { IntOffset(0, -controlsBottomPx()) }
                    .padding(12.dp),
            ) { Icon(Icons.Default.CenterFocusStrong, contentDescription = stringResource(R.string.rides_cd_recenter)) }
        }
    }
}

/** The projection the canvas draws with, and the top margin it shifts the drawing by. */
private fun framed(bounds: SceneBounds?, framing: MapFraming, width: Float, height: Float, marginPx: Float): Pair<Projection, Float>? {
    bounds ?: return null
    val corners = listOf(LatLon(bounds.minLatitude, bounds.minLongitude), LatLon(bounds.maxLatitude, bounds.maxLongitude))
    val insets = framing.insets(height.toInt(), sidePx = 0, buttonsPx = 0)
    val top = insets.topPx.toFloat()
    return RouteGeometry.fit(corners, width, height - top - insets.bottomPx, marginPx) to top
}

private val TAP_TOLERANCE = 24.dp

private fun pathOf(points: List<ScreenPoint>): Path = Path().apply {
    points.firstOrNull()?.let { moveTo(it.x, it.y) }
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
}

private fun DrawScope.dot(center: Offset, radius: Float, fill: Color, ring: Color) {
    drawCircle(ring, radius * 1.4f, center)
    drawCircle(fill, radius, center)
    drawCircle(ring, radius, center, style = Stroke(radius * 0.25f))
}
