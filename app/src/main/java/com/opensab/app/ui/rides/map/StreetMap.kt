package com.opensab.app.ui.rides.map

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The street map under a ride: OpenFreeMap's public styles, free, with no key and no account. The
 * styles bring their own fonts and icons, so street names show. Its terms require [ATTRIBUTION].
 */
object StreetMap {

    private const val STYLES = "https://tiles.openfreemap.org/styles"

    const val ATTRIBUTION = "© OpenFreeMap © OpenMapTiles © OpenStreetMap"

    /** Free keyless Terrarium elevation tiles (AWS Open Data / Mapzen) for GPU hillshade relief. */
    const val TERRAIN_DEM_TILES = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"

    const val TERRAIN_DEM_MAX_ZOOM = 15

    fun styleUrl(dark: Boolean): String = if (dark) "$STYLES/dark" else "$STYLES/liberty"

    /** Where the last style fetched for a theme is kept, to draw it again with no connection. */
    fun cacheName(dark: Boolean): String = if (dark) "street-dark" else "street-light"

    /** A MapLibre style document, not a portal's login page or an error body that happened to be a 200. */
    fun isStyle(text: String): Boolean {
        val root = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return false
        return root["version"] is JsonPrimitive && root["sources"] is JsonObject && root["layers"] is JsonArray
    }
}
