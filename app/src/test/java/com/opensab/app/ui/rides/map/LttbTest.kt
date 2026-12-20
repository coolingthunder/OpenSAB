package com.opensab.app.ui.rides.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class LttbTest {

    private val series = (0 until 5_000).map { ChartPoint(it.toDouble(), sin(it / 50.0) * 30 + if (it == 2_345) 90 else 0) }

    @Test
    fun downsamplingKeepsTheEndsAndTheBudget() {
        val sampled = Lttb.downsample(series, 300)

        assertEquals(300, sampled.size)
        assertEquals(series.first(), sampled.first())
        assertEquals(series.last(), sampled.last())
    }

    @Test
    fun aPeakSurvives() {
        assertTrue(Lttb.downsample(series, 300).any { it.x == 2_345.0 })
    }

    @Test
    fun aShortSeriesIsLeftAlone() {
        assertEquals(series.take(10), Lttb.downsample(series.take(10), 300))
    }

    @Test
    fun aChartPositionMapsToTheNearestFixIndex() {
        val distances = listOf(0.0, 100.0, 250.0, 400.0)

        assertEquals(2, Lttb.indexAt(distances, 260.0))
        assertEquals(0, Lttb.indexAt(distances, -5.0))
        assertEquals(3, Lttb.indexAt(distances, 9_999.0))
    }
}
