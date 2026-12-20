package com.opensab.app.ui.rides

import app.cash.turbine.test
import com.opensab.app.ui.MainDispatcherRule
import com.opensab.domain.settings.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RideStatsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val library = FakeRideLibrary(listOf(FakeRideLibrary.ride("a", 0, km = 50.0), FakeRideLibrary.ride("b", 2, km = 80.0)))
    private val clock = Clock.fixed(Instant.ofEpochMilli(FakeRideLibrary.START), ZoneOffset.UTC)

    @Test
    fun theStatsCoverEveryRideAndSwitchPeriod() = runTest {
        val viewModel = RideStatsViewModel(library, FakeSettingsRepository(), clock)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals("b", viewModel.uiState.value.records.longest?.rideId)
        assertEquals(StatsPeriod.WEEK, viewModel.uiState.value.period)

        viewModel.sendIntent(RideStatsUiIntent.SetPeriod(StatsPeriod.YEAR))
        runCurrent()

        assertEquals(StatsPeriod.YEAR, viewModel.uiState.value.period)
        assertEquals(130_000.0, viewModel.uiState.value.bars.last().distanceMeters, 0.0)
    }

    @Test
    fun aRecordOpensItsRide() = runTest {
        val viewModel = RideStatsViewModel(library, FakeSettingsRepository(), clock)
        viewModel.uiEvents.test {
            viewModel.sendIntent(RideStatsUiIntent.OpenRide("a"))
            assertEquals(RideStatsUiEvent.NavigateToDetail("a"), awaitItem())
        }
    }
    @Test
    fun theAllRidesPreviewOpensTheWholeMap() = runTest {
        val viewModel = RideStatsViewModel(library, FakeSettingsRepository(), clock)
        viewModel.uiEvents.test {
            viewModel.sendIntent(RideStatsUiIntent.OpenMap)
            assertEquals(RideStatsUiEvent.NavigateToMap, awaitItem())
        }
    }
}
