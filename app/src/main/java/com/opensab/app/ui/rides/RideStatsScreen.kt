package com.opensab.app.ui.rides

import com.opensab.domain.settings.RideDistanceUnit
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import com.opensab.app.R
import com.opensab.app.ui.common.OpenSabShapes
import com.opensab.app.theme.OpenSABTheme
import com.opensab.app.ui.rides.map.MapBackdrop
import com.opensab.app.ui.rides.map.RideMap
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideStatsScreen(state: RideStatsUiState, backdrop: MapBackdrop, onIntent: (RideStatsUiIntent) -> Unit, modifier: Modifier = Modifier) {
    val locale = Locale.getDefault()
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { onIntent(RideStatsUiIntent.Back) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.rides_cd_back))
                    }
                },
                title = { Text(stringResource(R.string.rides_stats_title), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Keep slot 0 stable so loading previews asynchronously never pushes the preview card above the viewport.
            item(key = "all") {
                if (state.scene.previews.isNotEmpty()) {
                    AllRidesPreview(state, backdrop, locale) { onIntent(RideStatsUiIntent.OpenMap) }
                }
            }
            item(key = "period") {
                val options = listOf(StatsPeriod.WEEK to R.string.rides_stats_week, StatsPeriod.MONTH to R.string.rides_stats_month, StatsPeriod.YEAR to R.string.rides_stats_year)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (period, label) ->
                        SegmentedButton(
                            selected = state.period == period,
                            onClick = { onIntent(RideStatsUiIntent.SetPeriod(period)) },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(stringResource(label)) }
                    }
                }
            }
            item(key = "bars") {
                AnimatedContent(
                    targetState = state.period to state.bars,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "stats bars",
                ) { (period, bars) ->
                    Bars(state.copy(period = period, bars = bars))
                }
            }
            // With one bike the odometer only repeats the totals.
            if (state.byBike.size > 1) {
                item(key = "bikes") {
                    StatsCard(stringResource(R.string.rides_stats_by_bike)) {
                        val top = state.byBike.first().second.takeIf { it > 0 } ?: 1.0
                        for ((bike, meters) in state.byBike) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(bike, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(RideFormat.distance(meters, state.unit, locale), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            LinearProgressIndicator(
                                progress = { (meters / top).toFloat() },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                        }
                    }
                }
            }
            item(key = "records") {
                StatsCard(stringResource(R.string.rides_stats_records)) {
                    Text(stringResource(R.string.rides_stats_records_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val r = state.records
                    val rows = listOfNotNull(
                        r.longest?.let { Triple(R.string.rides_stats_longest, it, RideFormat.distance(it.value, state.unit, locale)) },
                        r.mostClimb?.let { Triple(R.string.rides_stats_most_climb, it, RideFormat.meters(it.value, locale)) },
                        r.fastest?.let { Triple(R.string.rides_stats_fastest, it, RideFormat.speed(it.value, state.unit, locale)) },
                        r.mostLean?.let { Triple(R.string.rides_stats_most_lean, it, "${it.value.roundToInt()}°") },
                        r.curviest?.let {
                            val perUnit = RideUnits.perDistance(it.value, state.unit).roundToInt()
                            val text = if (state.unit == RideDistanceUnit.MILES) {
                                stringResource(R.string.rides_detail_curviness_short_miles, perUnit)
                            } else {
                                stringResource(R.string.rides_detail_curviness_short, perUnit)
                            }
                            Triple(R.string.rides_stats_curviest, it, text)
                        },
                    )
                    if (rows.isEmpty()) {
                        Text(stringResource(R.string.rides_stats_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    for ((label, record, value) in rows) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onIntent(RideStatsUiIntent.OpenRide(record.rideId)) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(state.titles[record.rideId].orEmpty(), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bars(state: RideStatsUiState) {
    val locale = Locale.getDefault()
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = muted)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    // A tap picks a bar; by default the current period is the one read out.
    var picked by remember(state.bars) { mutableStateOf(state.bars.lastIndex) }
    val number = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
    StatsCard(null) {
        val shown = state.bars.getOrNull(picked)
        if (shown != null) {
            Text(
                RideStatsPresentation.label(shown.key, state.period, locale),
                style = MaterialTheme.typography.labelLarge,
                color = muted,
            )
            Text(
                RideFormat.distance(shown.distanceMeters, state.unit, locale) + " · " +
                    pluralStringResource(R.plurals.rides_count, shown.rides, shown.rides),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
        }
        val max = state.bars.maxOfOrNull { it.distanceMeters }?.takeIf { it > 0 } ?: 1.0
        val n = state.bars.size.coerceAtLeast(1)
        val barsCd = stringResource(R.string.rides_cd_stats_bars, RideFormat.distance(max, state.unit, locale))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(168.dp)
                .semantics { contentDescription = barsCd }
                .pointerInput(state.bars) {
                    detectTapGestures { picked = (it.x / (size.width / n)).toInt().coerceIn(0, n - 1) }
                }
        ) {
            val labelBand = 20.dp.toPx()
            val valueBand = 18.dp.toPx()
            val plotBottom = size.height - labelBand
            val plotHeight = plotBottom - valueBand
            val slot = size.width / n
            val barWidth = minOf(24.dp.toPx(), slot - 2.dp.toPx())
            val radius = 4.dp.toPx()
            drawLine(baseline, Offset(0f, plotBottom), Offset(size.width, plotBottom), strokeWidth = 1.dp.toPx())
            // The scale: a hairline at the tallest bar, its distance on the left.
            if (state.bars.any { it.distanceMeters > 0 }) {
                val topY = plotBottom - plotHeight
                drawLine(baseline.copy(alpha = 0.6f), Offset(0f, topY), Offset(size.width, topY), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                val scale = measurer.measure(RideFormat.distance(max, state.unit, locale), labelStyle)
                drawText(scale, topLeft = Offset(0f, topY - scale.size.height - 2.dp.toPx()))
            }
            // Labels under the first, middle and last bars: every one would not fit.
            val labelled = setOf(0, n / 2, n - 1)
            state.bars.forEachIndexed { i, bar ->
                val centre = i * slot + slot / 2
                val selected = i == picked
                if (bar.distanceMeters > 0) {
                    val h = (bar.distanceMeters / max * plotHeight).toFloat().coerceAtLeast(radius * 2)
                    val left = centre - barWidth / 2
                    // Rounded at the data end, square on the baseline.
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = left, top = plotBottom - h, right = left + barWidth, bottom = plotBottom,
                                topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                                bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                            )
                        )
                    }
                    drawPath(path, if (selected) accent else accent.copy(alpha = 0.38f))
                    if (selected) {
                        val value = number.format(RideUnits.distance(bar.distanceMeters, state.unit))
                        val layout = measurer.measure(value, valueStyle)
                        drawText(
                            layout,
                            topLeft = Offset(
                                (centre - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width),
                                plotBottom - h - layout.size.height - 2.dp.toPx(),
                            ),
                        )
                    }
                }
                if (i in labelled) {
                    val layout = measurer.measure(RideStatsPresentation.shortLabel(bar.key, state.period, locale), labelStyle)
                    drawText(
                        layout,
                        topLeft = Offset(
                            (centre - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width),
                            size.height - layout.size.height,
                        ),
                    )
                }
            }
        }
    }
}

/** A look at every trace, not a map to use here: a tap opens it full screen. */
@Composable
private fun AllRidesPreview(state: RideStatsUiState, backdrop: MapBackdrop, locale: Locale, onOpen: () -> Unit) {
    StatsCard(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rides_stats_all), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    RideFormat.distance(state.totalMeters, state.unit, locale) + " · " + pluralStringResource(R.plurals.rides_count, state.totalRides, state.totalRides),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onOpen) {
                Text(stringResource(R.string.rides_stats_explore))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(16.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(180.dp).clip(OpenSabShapes.Control)) {
            RideMap(state.scene, backdrop, Modifier.fillMaxSize(), poolable = false)
            // Takes every touch, so scrolling the page never pans the map.
            Box(Modifier.matchParentSize().clickable(onClick = onOpen))
        }
    }
}

@Composable
private fun StatsCard(title: String?, content: @Composable () -> Unit) {
    Card(
        shape = OpenSabShapes.Card,
        border = com.opensab.app.ui.common.openSabBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Preview(name = "Ride stats", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun RideStatsPreview() {
    val rides = RidesPreviewData.list().months.flatMap { it.rides }
    OpenSABTheme {
        RideStatsScreen(
            RideStatsUiState(
                bars = (1..12).map { PeriodBar("2026-W$it", (it * 37 % 11) * 20_000.0, it % 3) },
                byBike = RideStatsPresentation.byBike(rides),
                records = RideStatsPresentation.records(rides),
                titles = rides.associate { it.id to (it.title ?: it.id) },
                scene = com.opensab.app.ui.rides.map.RideMapScenes.all(rides),
            ),
            MapBackdrop.OwnTrace,
            onIntent = {},
        )
    }
}
