package com.opensab.app.ui.rides.map.maplibre

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.opensab.app.ui.rides.map.SceneMarkerKind
import com.opensab.app.ui.rides.map.badgeSize
import com.opensab.app.ui.rides.map.markerBadge
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.opensab.app.ui.rides.map.SceneAnnotationKind
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.core.graphics.createBitmap

/**
 * Renders crisp, density-aware pill bitmaps with a bottom pointer for MapLibre [SymbolLayer]s.
 * Rendered locally so labels work identically offline and over satellite imagery.
 */
internal object MapAnnotationBitmap {

    fun render(label: String, kind: SceneAnnotationKind, density: Float): Bitmap {
        val textSizePx = (if (kind == SceneAnnotationKind.PEAK) 11.5f else 10.5f) * density
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            color = if (kind == SceneAnnotationKind.PEAK) Color.WHITE else 0xFFFFE082.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, if (kind == SceneAnnotationKind.PEAK) Typeface.BOLD else Typeface.NORMAL)
            fontFeatureSettings = "tnum"
        }
        val padH = (if (kind == SceneAnnotationKind.PEAK) 9f else 7.5f) * density
        val padV = (if (kind == SceneAnnotationKind.PEAK) 4.5f else 3.5f) * density
        val tailH = 5f * density
        val tailHalfW = 4.5f * density
        val strokeW = (if (kind == SceneAnnotationKind.PEAK) 1.25f else 1f) * density
        val margin = ceil(strokeW + 1f * density)

        val fm = textPaint.fontMetrics
        val textW = textPaint.measureText(label)
        val textH = fm.descent - fm.ascent

        val pillW = textW + padH * 2f
        val pillH = textH + padV * 2f
        val radius = pillH / 2f

        val totalW = ceil(pillW + margin * 2f).toInt().coerceAtLeast(1)
        val totalH = ceil(pillH + tailH + margin * 2f).toInt().coerceAtLeast(1)

        val bitmap = createBitmap(totalW, totalH)
        bitmap.density = (density * 160f).roundToInt().coerceAtLeast(120)
        val canvas = Canvas(bitmap)

        val left = margin
        val top = margin
        val right = left + pillW
        val bottom = top + pillH
        val cx = (left + right) / 2f
        val tipY = bottom + tailH

        // Single continuous silhouette (pill + bottom pointer) so stroke wraps seamlessly.
        val path = Path().apply {
            moveTo(cx + tailHalfW, bottom)
            lineTo(right - radius, bottom)
            arcTo(RectF(right - 2 * radius, top, right, bottom), 90f, -180f, false)
            lineTo(left + radius, top)
            arcTo(RectF(left, top, left + 2 * radius, bottom), 270f, -180f, false)
            lineTo(cx - tailHalfW, bottom)
            lineTo(cx, tipY)
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (kind == SceneAnnotationKind.PEAK) 0xEB11161D.toInt() else 0xE014181F.toInt()
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeJoin = Paint.Join.ROUND
            color = if (kind == SceneAnnotationKind.PEAK) 0xCC64B5F6.toInt() else 0xB8FFB300.toInt()
        }

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
        canvas.drawText(label, left + padH, top + padV - fm.ascent, textPaint)
        return bitmap
    }
}

/** The marker badges as bitmaps for the style, by image id; the same drawing as on the own trace. */
internal fun renderMarkerBitmaps(painters: Map<SceneMarkerKind, Painter>, density: Density): Map<String, Bitmap> =
    painters.entries.mapNotNull { (kind, painter) ->
        val id = MapStyleFactory.markerImageId(kind) ?: return@mapNotNull null
        val diameter = with(density) { kind.badgeSize().toPx() }
        // Room for the shadow ring around the disc.
        val side = ceil(diameter * 1.16f).toInt()
        val image = ImageBitmap(side, side)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(side.toFloat(), side.toFloat())) {
            markerBadge(painter, center, diameter)
        }
        id to image.asAndroidBitmap().apply { this.density = (density.density * 160f).roundToInt().coerceAtLeast(120) }
    }.toMap()

