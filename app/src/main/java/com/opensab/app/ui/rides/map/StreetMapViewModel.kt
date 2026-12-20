package com.opensab.app.ui.rides.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.opensab.domain.settings.RideMapLayer
import com.opensab.domain.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What a ride's map may fetch: whether the street map is on, and which layer the rider picked. */
data class MapChoice(val streetMap: Boolean, val layer: RideMapLayer)

/** The rider's map settings, for the screens that draw a ride's map, and the layer picker's write. */
@HiltViewModel
class StreetMapViewModel @Inject constructor(private val settingsRepository: SettingsRepository) : ViewModel() {

    /** Starts off: a map with no streets yet is better than a request the rider turned off. */
    val choice: StateFlow<MapChoice> = settingsRepository.settingsFlow.map { MapChoice(it.rides.streetMap, it.rides.mapLayer) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapChoice(false, RideMapLayer.STREETS))

    fun pick(layer: RideMapLayer) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(rides = it.rides.copy(mapLayer = layer)) } }
    }
}
