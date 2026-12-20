package com.opensab.app.ui.rides

import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.opensab.app.ui.rides.map.RouteGeometry
import com.opensab.domain.ride.RoutePreview

/** The ride's preview polyline from its summary, drawn without opening its track. */
@Composable
fun RideThumbnail(preview: String, modifier: Modifier = Modifier) {
    val points = remember(preview) { if (preview.isEmpty()) emptyList() else RoutePreview.decode(preview) }
    val line = MaterialTheme.colorScheme.primary
    val halo = Color.Black.copy(alpha = 0.35f)
    // Fitted once per size: a list scrolling past redraws the cached path, never refits it.
    Spacer(
        modifier.drawWithCache {
            if (points.size < 2) return@drawWithCache onDrawBehind {}
            val margin = size.minDimension * 0.16f
            val projection = RouteGeometry.fit(points, size.width, size.height, margin)
            val screen = points.map(projection::project)
            val path = Path().apply {
                moveTo(screen[0].x, screen[0].y)
                for (i in 1 until screen.size) lineTo(screen[i].x, screen[i].y)
            }
            val stroke = size.minDimension * 0.055f
            val haloStroke = Stroke(width = stroke * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val lineStroke = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val dot = size.minDimension * 0.06f
            val start = Offset(screen.first().x, screen.first().y)
            val end = Offset(screen.last().x, screen.last().y)
            onDrawBehind {
                drawPath(path, halo, style = haloStroke)
                drawPath(path, line, style = lineStroke)
                drawCircle(Color.White, radius = dot * 1.35f, center = start)
                drawCircle(Color(0xFF00C853), radius = dot, center = start)
                drawCircle(Color.White, radius = dot * 1.35f, center = end)
                drawCircle(Color(0xFFE53935), radius = dot, center = end)
            }
        },
    )
}
