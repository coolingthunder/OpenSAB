package com.opensab.app.ui.rides

import com.opensab.domain.ride.store.RideRetention
import androidx.lifecycle.viewModelScope
import com.opensab.app.ui.base.BaseViewModel
import com.opensab.domain.ride.store.RideCommand
import com.opensab.domain.ride.store.RideLibrary
import com.opensab.domain.settings.PrivateZone
import com.opensab.domain.settings.RideSettings
import com.opensab.domain.settings.SettingsRepository
import com.opensab.logging.Log
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The size on disk of the ride log; the implementation reads off the main thread. */
fun interface RideDiskUsage {
    suspend fun bytes(): Long
}

data class RideSettingsUiState(
    val settings: RideSettings = RideSettings(),
    val rideCount: Int = 0,
    val diskBytes: Long = 0,
)

sealed interface RideSettingsUiIntent {
    data class Update(val transform: (RideSettings) -> RideSettings) : RideSettingsUiIntent
    data class RemoveZone(val zone: PrivateZone) : RideSettingsUiIntent
    data object DeleteAll : RideSettingsUiIntent
    data object Back : RideSettingsUiIntent
}

sealed interface RideSettingsUiEvent {
    data object NavigateBack : RideSettingsUiEvent
}

@HiltViewModel
class RideSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val library: RideLibrary,
    private val diskUsage: RideDiskUsage,
    private val exportFiles: RideExportFiles,
) : BaseViewModel<RideSettingsUiState, RideSettingsUiIntent, RideSettingsUiEvent>(RideSettingsUiState()) {

    init {
        viewModelScope.launch {
            combine(settingsRepository.settingsFlow.map { it.rides }, library.rides) { rides, list ->
                RideSettingsUiState(rides, list.size, diskUsage.bytes())
            }.whileSubscribed().collect { state -> updateState { state } }
        }
    }

    override suspend fun handleIntent(intent: RideSettingsUiIntent) {
        when (intent) {
            is RideSettingsUiIntent.Update -> settingsRepository.updateSettings { it.copy(rides = intent.transform(it.rides)) }
            is RideSettingsUiIntent.RemoveZone -> settingsRepository.updateSettings {
                it.copy(rides = it.rides.copy(privateZones = it.rides.privateZones - intent.zone))
            }
            RideSettingsUiIntent.DeleteAll -> {
                Log.w("Rider deleted the whole ride log")
                library.submit(RideCommand.DeleteAll)
                exportFiles.clear()
            }
            RideSettingsUiIntent.Back -> sendEvent(RideSettingsUiEvent.NavigateBack)
        }
    }
}

/** A shorter retention deletes rides the moment it is saved, so the screen asks first. */
object RetentionChange {
    fun deletes(from: RideRetention, to: RideRetention): Boolean {
        val days = to.days ?: return false
        return from.days.let { it == null || days < it }
    }
}
