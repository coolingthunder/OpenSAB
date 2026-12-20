package com.opensab.app.ui.rides.map

import com.opensab.domain.geo.LatLon
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

data class ScreenPoint(val x: Float, val y: Float)

/** Web Mercator onto a frame: x grows east, y grows south, both in pixels. */
class Projection internal constructor(
    private val centerX: Double,
    private val centerY: Double,
    private val scale: Double,
    private val frameCenterX: Float,
    private val frameCenterY: Float,
) {
    fun project(point: LatLon): ScreenPoint {
        val (x, y) = RouteGeometry.mercator(point)
        return ScreenPoint(
            (frameCenterX + (x - centerX) * scale).toFloat(),
            (frameCenterY + (y - centerY) * scale).toFloat(),
        )
    }

    /** The point drawn at [screen]: the inverse of [project]. */
    fun unproject(screen: ScreenPoint): LatLon {
        val x = centerX + (screen.x - frameCenterX) / scale
        val y = centerY + (screen.y - frameCenterY) / scale
        val latitude = atan(sinh(PI * (1.0 - 2.0 * y))) * 180.0 / PI
        return LatLon(latitude, x * 360.0 - 180.0)
    }
}

/**
 * How the own trace's canvas moves its drawing: scaled by [zoom] around ([pivotX], [pivotY]), then
 * shifted by the pan and the [top] margin. [toDrawing] takes a touch back onto the drawing.
 */
data class CanvasView(val panX: Float, val panY: Float, val top: Float, val zoom: Float, val pivotX: Float, val pivotY: Float) {
    fun toDrawing(x: Float, y: Float): ScreenPoint =
        ScreenPoint(pivotX + (x - panX - pivotX) / zoom, pivotY + (y - panY - top - pivotY) / zoom)

    /** Where [drawing] ends up on screen: the inverse of [toDrawing], for what is drawn at a fixed size. */
    fun toScreen(drawing: ScreenPoint): ScreenPoint =
        ScreenPoint(pivotX + (drawing.x - pivotX) * zoom + panX, pivotY + (drawing.y - pivotY) * zoom + panY + top)
}

/** Pure drawing geometry for the own trace (layer A) and for picking a fix by touch. */
object RouteGeometry {

    /** Mercator in unit space: x and y in [0, 1], y growing south. */
    fun mercator(point: LatLon): Pair<Double, Double> {
        val x = (point.longitude + 180.0) / 360.0
        val lat = point.latitude.coerceIn(-85.05112878, 85.05112878) * PI / 180.0
        val y = (1.0 - ln(tan(lat) + 1.0 / kotlin.math.cos(lat)) / PI) / 2.0
        return x to y
    }

    /** The projection that fits [points] in the frame with [margin] on every side, centred, same scale on both axes. */
    fun fit(points: List<LatLon>, width: Float, height: Float, margin: Float): Projection {
        val projected = points.map(::mercator)
        val minX = projected.minOfOrNull { it.first } ?: 0.0
        val maxX = projected.maxOfOrNull { it.first } ?: 0.0
        val minY = projected.minOfOrNull { it.second } ?: 0.0
        val maxY = projected.maxOfOrNull { it.second } ?: 0.0
        val spanX = maxX - minX
        val spanY = maxY - minY
        val usableWidth = max(1f, width - 2 * margin).toDouble()
        val usableHeight = max(1f, height - 2 * margin).toDouble()
        val scale = when {
            spanX <= 0.0 && spanY <= 0.0 -> 1.0
            spanX <= 0.0 -> usableHeight / spanY
            spanY <= 0.0 -> usableWidth / spanX
            else -> min(usableWidth / spanX, usableHeight / spanY)
        }
        return Projection((minX + maxX) / 2, (minY + maxY) / 2, scale, width / 2, height / 2)
    }

    /** Where [value] falls between [min] and [max], clamped to [0, 1]; 0 when the range is empty. */
    fun rampFraction(value: Double, min: Double, max: Double): Float =
        if (max <= min) 0f else ((value - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()

    /** The index of the point closest to [tap], or null if none is within [maxDistance] pixels. */
    fun nearestIndex(points: List<ScreenPoint>, tap: ScreenPoint, maxDistance: Float): Int? {
        var best: Int? = null
        var bestDistance = maxDistance * maxDistance
        points.forEachIndexed { index, point ->
            val dx = point.x - tap.x
            val dy = point.y - tap.y
            val d = dx * dx + dy * dy
            if (d <= bestDistance) {
                bestDistance = d
                best = index
            }
        }
        return best
    }
}
