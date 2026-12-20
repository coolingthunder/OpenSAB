package com.opensab.app.ui.rides

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.opensab.app.R
import com.opensab.app.ui.rides.map.RideRamp
import com.opensab.domain.ride.metrics.Lean
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Semicircular lean-angle gauge for left and right estimated maximum lean, replacing two plain text
 * tiles. Coloured along [RideRamp] so a deep corner reads the same way as on the map.
 */
@Composable
internal fun LeanDialCard(
    leftDegrees: Double?,
    rightDegrees: Double?,
    modifier: Modifier = Modifier,
    onFocusLeft: (() -> Unit)? = null,
    onFocusRight: (() -> Unit)? = null,
) {
    if (leftDegrees == null && rightDegrees == null) return
    val left = (leftDegrees ?: 0.0).coerceIn(0.0, MAX_DIAL_DEGREES)
    val right = (rightDegrees ?: 0.0).coerceIn(0.0, MAX_DIAL_DEGREES)
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val sweepFraction by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "lean dial sweep",
    )
    val leftText = leftDegrees?.let { "${it.roundToInt()}°" } ?: "—"
    val rightText = rightDegrees?.let { "${it.roundToInt()}°" } ?: "—"
    val cd = stringResource(R.string.rides_cd_lean_dial, leftText, rightText)

    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val leftColor = Color(RideRamp.colorAt((left / Lean.MAX_DEGREES).toFloat().coerceIn(0f, 1f)))
    val rightColor = Color(RideRamp.colorAt((right / Lean.MAX_DEGREES).toFloat().coerceIn(0f, 1f)))

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics(mergeDescendants = true) { contentDescription = cd },
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Architecture, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.rides_detail_lean_dial_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LeanReadout(
                    label = stringResource(R.string.rides_detail_lean_left_short),
                    value = leftText,
                    accent = if (leftDegrees != null) leftColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    alignment = Alignment.Start,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (onFocusLeft != null) Modifier.clickable(onClick = onFocusLeft) else Modifier)
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
                Canvas(Modifier.size(width = 148.dp, height = 84.dp)) {
                    val stroke = 10.dp.toPx()
                    val radius = minOf(size.width / 2f - stroke, size.height - stroke)
                    val cx = size.width / 2f
                    val cy = size.height - stroke / 2f
                    val arcTopLeft = Offset(cx - radius, cy - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    // Full semicircle track (-60° to +60° mapped across 180°).
                    drawArc(
                        color = trackColor,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    // Left arc sweeps counter-clockwise from 270° (vertical upright).
                    if (leftDegrees != null && left > 0.0) {
                        val sweep = -(left / MAX_DIAL_DEGREES * 90.0).toFloat() * sweepFraction
                        drawArc(
                            color = leftColor,
                            startAngle = 270f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    // Right arc sweeps clockwise from 270°.
                    if (rightDegrees != null && right > 0.0) {
                        val sweep = (right / MAX_DIAL_DEGREES * 90.0).toFloat() * sweepFraction
                        drawArc(
                            color = rightColor,
                            startAngle = 270f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    // Ticks at 0°, ±15°, ±30°, ±45°.
                    val inner = radius - stroke * 0.95f
                    val outer = radius - stroke * 0.55f
                    for (deg in listOf(-45, -30, -15, 0, 15, 30, 45)) {
                        val angleRad = Math.toRadians(270.0 + deg / MAX_DIAL_DEGREES * 90.0)
                        val cosA = cos(angleRad).toFloat()
                        val sinA = sin(angleRad).toFloat()
                        val tickWidth = if (deg == 0) 2.dp.toPx() else 1.2.dp.toPx()
                        drawLine(
                            color = tickColor,
                            start = Offset(cx + inner * cosA, cy + inner * sinA),
                            end = Offset(cx + outer * cosA, cy + outer * sinA),
                            strokeWidth = tickWidth,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                LeanReadout(
                    label = stringResource(R.string.rides_detail_lean_right_short),
                    value = rightText,
                    accent = if (rightDegrees != null) rightColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    alignment = Alignment.End,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (onFocusRight != null) Modifier.clickable(onClick = onFocusRight) else Modifier)
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun LeanReadout(
    label: String,
    value: String,
    accent: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = alignment) {
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = accent,
            textAlign = if (alignment == Alignment.End) TextAlign.End else TextAlign.Start,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MAX_DIAL_DEGREES = 60.0
