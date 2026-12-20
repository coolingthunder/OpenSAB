package com.opensab.app.ui.rides

import androidx.lifecycle.viewModelScope
import com.opensab.app.ui.base.BaseViewModel
import com.opensab.app.ui.rides.map.RideMapScene
import com.opensab.app.ui.rides.map.RideMapScenes
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.ride.store.RideLibrary
import com.opensab.domain.settings.RideDistanceUnit
import com.opensab.domain.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import javax.inject.Inject

data class RideStatsUiState(
    val period: StatsPeriod = StatsPeriod.WEEK,
    val bars: List<PeriodBar> = emptyList(),
    val byBike: List<Pair<String, Double>> = emptyList(),
    val records: RideRecords = RideRecords(),
    val titles: Map<String, String> = emptyMap(),
    val scene: RideMapScene = RideMapScene(),
    val rides: List<RideDocument> = emptyList(),
    val zone: ZoneId = ZoneOffset.UTC,
    val unit: RideDistanceUnit = RideDistanceUnit.KILOMETERS,
    /** Every ride, whatever the period: the all-rides preview's line. */
    val totalMeters: Double = 0.0,
    val totalRides: Int = 0,
)

sealed interface RideStatsUiIntent {
    data class SetPeriod(val period: StatsPeriod) : RideStatsUiIntent
    data class OpenRide(val rideId: String) : RideStatsUiIntent
    data object OpenMap : RideStatsUiIntent
    data object Back : RideStatsUiIntent
}

sealed interface RideStatsUiEvent {
    data class NavigateToDetail(val rideId: String) : RideStatsUiEvent
    data object NavigateToMap : RideStatsUiEvent
    data object NavigateBack : RideStatsUiEvent
}

@HiltViewModel
class RideStatsViewModel @Inject constructor(
    library: RideLibrary,
    settingsRepository: SettingsRepository,
    private val clock: Clock,
) : BaseViewModel<RideStatsUiState, RideStatsUiIntent, RideStatsUiEvent>(RideStatsUiState()) {

    private val period = MutableStateFlow(StatsPeriod.WEEK)

    init {
        viewModelScope.launch {
            combine(library.rides, settingsRepository.settingsFlow, period) { rides, settings, period ->
                RideStatsUiState(
                    period = period,
                    bars = RideStatsPresentation.fromFirstRide(RideStatsPresentation.bars(rides, clock.zone, period, LocalDate.now(clock), count = BARS.getValue(period)), keep = 6),
                    byBike = RideStatsPresentation.byBike(rides),
                    records = RideStatsPresentation.records(rides),
                    titles = rides.associate { it.id to RideFormat.rideName(it, clock.zone, Locale.getDefault()) },
                    scene = RideMapScenes.all(rides),
                    rides = rides,
                    zone = clock.zone,
                    unit = settings.rides.distanceUnit,
                    totalMeters = rides.sumOf { it.summary?.distanceMeters ?: 0.0 },
                    totalRides = rides.size,
                )
            }.whileSubscribed().collect { state -> updateState { state } }
        }
    }

    override suspend fun handleIntent(intent: RideStatsUiIntent) {
        when (intent) {
            is RideStatsUiIntent.SetPeriod -> period.value = intent.period
            is RideStatsUiIntent.OpenRide -> sendEvent(RideStatsUiEvent.NavigateToDetail(intent.rideId))
            RideStatsUiIntent.OpenMap -> sendEvent(RideStatsUiEvent.NavigateToMap)
            RideStatsUiIntent.Back -> sendEvent(RideStatsUiEvent.NavigateBack)
        }
    }

    private companion object {
        val BARS = mapOf(StatsPeriod.WEEK to 12, StatsPeriod.MONTH to 12, StatsPeriod.YEAR to 5)
    }
}
