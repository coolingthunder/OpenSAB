package com.opensab.domain.ride.store

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.T0
import com.opensab.domain.ride.east
import com.opensab.domain.ride.fixAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FileRideStoreMergeTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val origin = LatLon(42.5, -8.8)
    private var nextId = 0

    private fun TestScope.store() = FileRideStore(folder.root.resolve("rides"), backgroundScope) { "id${nextId++}" }

    private fun FileRideStore.ride(segment: String, fromSecond: Long, at: LatLon, window: Long = 15 * 60_000L, vehicle: String = "F8:55") {
        submit(RideCommand.Open(segment, 1, vehicle, null, T0 + fromSecond * 1_000, window))
        submit(RideCommand.Append(segment, (0 until 10).map { fixAt(fromSecond + it, east(at, it * 10.0), speed = 10.0) }, emptyList()))
        submit(RideCommand.Close(segment, CloseKind.SESSION_CLOSED, null, T0 + (fromSecond + 10) * 1_000))
    }

    @Test
    fun aSessionSoonAfterAndNearbyJoinsThePreviousRide() = runTest {
        val store = store()
        store.ride("a", fromSecond = 0, at = origin)
        store.ride("b", fromSecond = 600, at = east(origin, 200.0))
        store.flush()

        assertEquals(listOf("a", "b"), store.rides.value.single().segmentIds)
    }

    @Test
    fun aSessionAfterTheWindowStartsANewRide() = runTest {
        val store = store()
        store.ride("a", fromSecond = 0, at = origin)
        store.ride("b", fromSecond = 1_200, at = east(origin, 200.0))
        store.flush()

        assertEquals(2, store.rides.value.size)
    }

    @Test
    fun withoutAFixForTwoMinutesItJoinsByTime() = runTest {
        val store = store()
        store.ride("a", fromSecond = 0, at = origin)
        store.submit(RideCommand.Open("b", 1, "F8:55", null, T0 + 300_000, 15 * 60_000L))
        store.flush()
        advanceTimeBy(2 * 60_000L + 1)
        runCurrent()
        store.submit(RideCommand.Append("b", listOf(fixAt(500, east(origin, 9_000.0))), emptyList()))
        store.submit(RideCommand.Close("b", CloseKind.SESSION_CLOSED, null, T0 + 501_000))
        store.flush()

        assertEquals(listOf("a", "b"), store.rides.value.single().segmentIds)
    }

    @Test
    fun joiningARideWithThePreviousMovesItsSegments() = runTest {
        val store = store()
        store.ride("a", fromSecond = 0, at = origin, window = 0)
        store.ride("b", fromSecond = 60, at = east(origin, 200.0), window = 0)
        store.flush()
        val newer = store.rides.value.first()

        store.submit(RideCommand.JoinWithPrevious(newer.id))
        store.flush()

        val joined = store.rides.value.single()
        assertEquals(listOf("a", "b"), joined.segmentIds)
        assertEquals(20, store.load(joined.id)!!.segments.sumOf { it.fixes.size })
    }

    @Test
    fun splittingASegmentMakesItARideOfItsOwn() = runTest {
        val store = store()
        store.ride("a", fromSecond = 0, at = origin)
        store.ride("b", fromSecond = 60, at = east(origin, 200.0))
        store.flush()

        store.submit(RideCommand.SplitSegment(store.rides.value.single().id, "b"))
        store.flush()

        assertEquals(listOf(listOf("b"), listOf("a")), store.rides.value.map { it.segmentIds })
        assertEquals(90.0, store.rides.value.last().summary!!.distanceMeters, 0.5)
    }
}
