package com.opensab.app.e2e

import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.GnssRequest
import com.opensab.domain.ride.RidePositionSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** The phone's receiver in the harness: a test emits fixes, and can see what was asked for. */
class FakeRidePositions : RidePositionSource {
    val requests = mutableListOf<GnssRequest>()
    var active = 0
        private set
    private val emitted = MutableSharedFlow<Fix>(extraBufferCapacity = 1_024)

    override fun fixes(request: GnssRequest): Flow<Fix> = flow {
        requests += request
        active++
        try {
            emitted.collect { emit(it) }
        } finally {
            active--
        }
    }

    suspend fun emit(fix: Fix) = emitted.emit(fix)
}
