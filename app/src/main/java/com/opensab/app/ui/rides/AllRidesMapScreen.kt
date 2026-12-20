package com.opensab.app.ui.rides

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opensab.app.R
import com.opensab.app.ui.common.OpenSabShapes
import com.opensab.app.ui.common.openSabBorder
import com.opensab.app.ui.rides.map.MapBackdrop
import com.opensab.app.ui.rides.map.RideMap
import com.opensab.app.ui.rides.map.RideMapScene
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import com.opensab.domain.settings.RideMapLayer
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** "All my rides" with the whole screen to pan, zoom and tap any trace to inspect and open it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllRidesMapScreen(
    scene: RideMapScene,
    backdrop: MapBackdrop,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    rides: List<RideDocument> = emptyList(),
    unit: RideDistanceUnit = RideDistanceUnit.KILOMETERS,
    zone: ZoneId = ZoneOffset.UTC,
    onOpenRide: ((String) -> Unit)? = null,
    onPickLayer: ((RideMapLayer) -> Unit)? = null,
) {
    val locale = Locale.getDefault()
    val haptic = LocalHapticFeedback.current
    val entries = remember(rides) { AllRidesMapPicker.decode(rides) }
    var selected by remember { mutableStateOf<RideDocument?>(null) }
    val displayScene = remember(scene, entries, selected?.id) {
        AllRidesMapPicker.sceneWithSelection(scene, entries, selected?.id)
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.rides_cd_back))
                    }
                },
                title = { Text(stringResource(R.string.rides_stats_all), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                actions = {
                    if (onPickLayer != null && backdrop != MapBackdrop.OwnTrace) {
                        val satellite = backdrop is MapBackdrop.Satellite
                        IconButton(onClick = { onPickLayer(if (satellite) RideMapLayer.STREETS else RideMapLayer.SATELLITE) }) {
                            Icon(
                                if (satellite) Icons.Default.Map else Icons.Default.SatelliteAlt,
                                contentDescription = stringResource(if (satellite) R.string.rides_cd_map_show_streets else R.string.rides_cd_map_show_satellite),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            RideMap(
                scene = displayScene,
                backdrop = backdrop,
                modifier = Modifier.fillMaxSize(),
                onTap = { tap ->
                    val hit = AllRidesMapPicker.pick(tap.position, entries, maxMeters = tap.toleranceMeters)
                    if (hit != null && hit.id != selected?.id) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    selected = hit
                },
            )
            val lastSelected = rememberLast(selected)
            AnimatedVisibility(
                visible = selected != null,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                lastSelected?.let { ride ->
                    SelectedRideCard(
                        ride = ride,
                        unit = unit,
                        zone = zone,
                        locale = locale,
                        onDismiss = { selected = null },
                        onOpen = onOpenRide?.let { open -> { open(ride.id) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedRideCard(
    ride: RideDocument,
    unit: RideDistanceUnit,
    zone: ZoneId,
    locale: Locale,
    onDismiss: () -> Unit,
    onOpen: (() -> Unit)?,
) {
    val summary = ride.summary
    val title = RideFormat.rideName(ride, zone, locale)
    val subtitle = listOfNotNull(
        ride.vehicleName?.takeIf(String::isNotBlank),
        summary?.let { RideFormat.distance(it.distanceMeters, unit, locale) },
        summary?.let { RideFormat.duration(it.durationMillis) },
    ).joinToString(" · ")
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = OpenSabShapes.Card,
        border = openSabBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 10.dp, end = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.rides_cd_map_clear_selection))
                }
            }
            if (onOpen != null) {
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onOpen,
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                ) {
                    Text(stringResource(R.string.rides_map_open_ride))
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
