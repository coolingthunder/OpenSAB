package com.opensab.app.ui.rides

import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.metrics.Split
import com.opensab.domain.ride.metrics.Stop
import com.opensab.domain.ride.metrics.StopKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitRowsTest {

    private val t0 = 1_781_429_400_000L

    private fun summary(splits: List<Split>, stops: List<Stop> = emptyList()) = RideSummary(
        summaryVersion = 4,
        startMillis = t0,
        endMillis = splits.last().endMillis,
        distanceMeters = splits.sumOf { it.distanceMeters },
        durationMillis = splits.last().endMillis - t0,
        movingMillis = 0,
        stops = stops,
        splits = splits,
    )

    @Test
    fun aSplitsSpeedIsItsDistanceOverItsTime() {
        val rows = SplitRows.of(summary(listOf(Split(1, 1_000.0, 80_000, endMillis = t0 + 80_000))))

        assertEquals(12.5, rows.single().speedMps!!, 1e-9)
    }

    @Test
    fun theKilometreAStopStartedInIsMarked() {
        val splits = listOf(
            Split(1, 1_000.0, 80_000, endMillis = t0 + 80_000),
            Split(2, 1_000.0, 250_000, endMillis = t0 + 330_000),
            Split(3, 1_000.0, 80_000, endMillis = t0 + 410_000),
        )
        val stop = Stop(StopKind.STOPPED, 42.5, -8.8, startMillis = t0 + 120_000, durationMillis = 150_000)

        assertEquals(listOf(false, true, false), SplitRows.of(summary(splits, listOf(stop))).map { it.stopped })
    }

    @Test
    fun aSummaryFromBeforeSplitsKnewTheirEndMarksNoStop() {
        val splits = listOf(Split(1, 1_000.0, 80_000), Split(2, 1_000.0, 80_000))
        val stop = Stop(StopKind.STOPPED, 42.5, -8.8, startMillis = t0 + 120_000, durationMillis = 150_000)

        assertEquals(listOf(false, false), SplitRows.of(summary(splits, listOf(stop)).copy(endMillis = t0)).map { it.stopped })
    }
}
