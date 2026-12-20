package com.opensab.app.ui.rides.map

/**
 * Satellite imagery providers, both free and keyless.
 *
 * MapLibre computes raster tile zoom as `round(z + log2(512 / tileSize))`. Declaring [tileSize] as
 * 128 for 256 px tiles requests one zoom level higher (up to [maxZoom]), giving 2× HiDPI crispness
 * on phone screens.
 */
enum class SatelliteImagery(
    val tilesUrl: String,
    val maxZoom: Int,
    val tileSize: Int,
    val attribution: String,
) {
    /** Global Sentinel-2 cloudless mosaic (10 m/px, tiles up to zoom 14). */
    EOX(
        tilesUrl = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2025_3857/default/g/{z}/{y}/{x}.jpg",
        maxZoom = 14,
        tileSize = 128,
        attribution = "EOxCloudless 2025 by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2025)",
    ),

    /**
     * Spanish IGN PNOA orthoimagery (25–50 cm/px, pre-generated JPEG tiles up to zoom 19).
     * Outside Spain the server returns opaque black/purple/MODIS tiles, so it is only selected
     * when the whole ride falls inside [SpainCoverage], and its raster source declares [PNOA_BOUNDS]
     * so manual zoom-out beyond Spain falls through to EOX underneath instead of requesting purple tiles.
     */
    PNOA(
        tilesUrl = "https://www.ign.es/wmts/pnoa-ma?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0" +
            "&LAYER=OI.OrthoimageCoverage&STYLE=default&FORMAT=image/jpeg" +
            "&TILEMATRIXSET=GoogleMapsCompatible&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}",
        maxZoom = 19,
        tileSize = 128,
        attribution = "Ortoimagen PNOA cedida por © Instituto Geográfico Nacional de España (CC BY 4.0)",
    );

    companion object {
        /** Outer bounding box [west, south, east, north] covering Canarias, Peninsula, Baleares, Ceuta and Melilla. */
        val PNOA_BOUNDS: List<Double> = listOf(-18.2, 27.6, 4.4, 43.85)
    }
}

/** Picks the sharpest keyless satellite source that covers the whole route without border artefacts. */
object SatelliteMap {

    fun imageryFor(bounds: SceneBounds): SatelliteImagery =
        if (SpainCoverage.contains(bounds)) SatelliteImagery.PNOA else SatelliteImagery.EOX
}

/**
 * Conservative geographic check for Spanish territory (Peninsula, Baleares, Canarias, Ceuta,
 * Melilla). Excludes Portugal, Andorra, France, and Morocco so cross-border rides never show
 * PNOA's opaque out-of-coverage tiles.
 */
object SpainCoverage {

    private data class Point(val lat: Double, val lon: Double)
    private data class Box(val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double) {
        fun contains(lat: Double, lon: Double): Boolean = lat in minLat..maxLat && lon in minLon..maxLon
    }

    /**
     * Simplified clockwise polygon of peninsular Spain, conservative along land borders
     * (Portugal, Andorra, France) and generous enough along Spanish coasts to include rías/bays.
     */
    private val peninsula: List<Point> = listOf(
        // Galician Atlantic coast (south to north)
        Point(41.90, -8.90),
        Point(42.22, -8.95),
        Point(42.88, -9.32),
        Point(43.79, -7.89),
        // Cantabrian coast (west to east)
        Point(43.55, -5.66),
        Point(43.47, -3.80),
        Point(43.37, -1.79),
        // Pyrenees (west to east, staying south of France and Andorra)
        Point(43.00, -1.32),
        Point(42.79, -0.53),
        Point(42.78, 0.70),
        Point(42.42, 1.38),
        Point(42.42, 1.82),
        Point(42.44, 1.95),
        Point(42.33, 3.33),
        // Mediterranean coast (north to south)
        Point(41.38, 2.20),
        Point(40.70, 0.90),
        Point(38.74, 0.24),
        Point(37.63, -0.68),
        Point(36.72, -2.19),
        Point(36.00, -5.61),
        // Gulf of Cádiz to Guadiana mouth
        Point(36.53, -6.32),
        Point(37.18, -7.40),
        // Spain–Portugal border (south to north, conservative on the Spanish side)
        Point(38.18, -7.22),
        Point(38.88, -7.00),
        Point(39.65, -7.48),
        Point(40.25, -6.86),
        Point(41.28, -6.48),
        Point(41.97, -6.58),
        Point(41.88, -7.20),
        Point(41.84, -8.10),
        Point(42.14, -8.19),
        Point(42.05, -8.63),
    )

    private val islandAndExclaveBoxes: List<Box> = listOf(
        Box(minLat = 38.60, minLon = 1.10, maxLat = 40.15, maxLon = 4.40), // Baleares
        Box(minLat = 27.60, minLon = -18.20, maxLat = 29.45, maxLon = -13.30), // Canarias
        Box(minLat = 35.87, minLon = -5.38, maxLat = 35.92, maxLon = -5.27), // Ceuta
        Box(minLat = 35.26, minLon = -2.97, maxLat = 35.32, maxLon = -2.91), // Melilla
    )

    /** True only when all 9 sample points of [bounds] (corners, edge midpoints, centre) fall inside Spain. */
    fun contains(bounds: SceneBounds): Boolean {
        val midLat = (bounds.minLatitude + bounds.maxLatitude) / 2.0
        val midLon = (bounds.minLongitude + bounds.maxLongitude) / 2.0
        val lats = doubleArrayOf(bounds.minLatitude, midLat, bounds.maxLatitude)
        val lons = doubleArrayOf(bounds.minLongitude, midLon, bounds.maxLongitude)
        for (lat in lats) {
            for (lon in lons) {
                if (!containsPoint(lat, lon)) return false
            }
        }
        return true
    }

    private fun containsPoint(lat: Double, lon: Double): Boolean =
        islandAndExclaveBoxes.any { it.contains(lat, lon) } || insidePolygon(lat, lon, peninsula)

    private fun insidePolygon(lat: Double, lon: Double, polygon: List<Point>): Boolean {
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val yi = polygon[i].lat
            val xi = polygon[i].lon
            val yj = polygon[j].lat
            val xj = polygon[j].lon
            val crosses = (yi > lat) != (yj > lat) &&
                lon < (xj - xi) * (lat - yi) / (yj - yi) + xi
            if (crosses) inside = !inside
            j = i
        }
        return inside
    }
}

/** The credit line each map layer must carry. */
object MapCredits {

    fun of(backdrop: MapBackdrop): String = when (backdrop) {
        MapBackdrop.OwnTrace -> ""
        MapBackdrop.Streets -> StreetMap.ATTRIBUTION
        is MapBackdrop.Satellite -> "${backdrop.imagery.attribution} · ${StreetMap.ATTRIBUTION}"
    }
}
