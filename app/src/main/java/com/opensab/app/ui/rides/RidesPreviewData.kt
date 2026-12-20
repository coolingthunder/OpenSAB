package com.opensab.app.ui.rides

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.LiveRide
import com.opensab.domain.ride.LiveRideStatus
import com.opensab.domain.ride.RideSummary
import com.opensab.domain.ride.RoutePreview
import com.opensab.domain.ride.store.RideDocument
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.cos
import kotlin.math.sin

/** Made-up rides for the previews only. */
internal object RidesPreviewData {

    private const val START = 1_781_429_400_000L

    private fun preview(seed: Int): String = RoutePreview.encode(
        (0 until 40).map { i ->
            val t = i / 6.0 + seed
            LatLon(42.5 + i * 0.002 + sin(t) * 0.004, -8.8 + i * 0.0015 + cos(t * 1.3) * 0.003)
        }
    )

    fun ride(id: String, daysAgo: Long, km: Double, title: String?, favorite: Boolean = false): RideDocument {
        val t = START - daysAgo * 86_400_000L
        return RideDocument(
            id = id,
            title = title,
            favorite = favorite,
            vehicleName = "CB650R",
            summary = RideSummary(1, t, t + (km * 60_000).toLong(), km * 1_000, (km * 60_000).toLong(), (km * 52_000).toLong(), averageMovingSpeedMps = 19.0, maxSpeedMps = 33.0, preview = preview(id.hashCode() % 7)),
        )
    }

    fun list(): RidesUiState {
        val rides = listOf(
            ride("a", 0, 84.2, "A Illa & Cambados", favorite = true),
            ride("b", 2, 31.5, null),
            ride("c", 20, 142.0, "O Cebreiro"),
            ride("d", 40, 12.3, null),
        )
        val zone = ZoneOffset.UTC
        return RidesUiState(
            loaded = true,
            months = RidesPresentation.months(rides, zone, RideFilter(), ""),
            header = RidesPresentation.header(rides, zone, LocalDate.of(2026, 6, 14)),
            vehicles = RidesPresentation.vehicles(rides),
            zone = zone,
            live = LiveRide("s", START - 4_320_000, 42_300.0, LiveRideStatus.RECORDING),
            noRidesAtAll = false,
        )
    }
}
