package com.opensab.app.ui.rides.map

/** The camera's top and bottom padding, in px. */
data class MapInsets(val topPx: Int, val bottomPx: Int)

/**
 * How the camera frames a route: margins in px for what covers the map, the status bar and the
 * floating buttons on top and the resting sheet below. While not [settled] (the sheet has not come
 * to rest yet) the camera waits, so it frames once instead of twice.
 */
data class MapFraming(val topPx: Int = 0, val bottomPx: Int = 0, val settled: Boolean = true) {

    /** Everything the framing depends on, and nothing else: never the markers, so the cursor moves freely. */
    fun key(bounds: SceneBounds?): Any = Key(bounds, topPx, bottomPx)

    /**
     * The padding for a map [mapHeightPx] tall, always leaving at least a quarter of it for the
     * route: on a short map (landscape) the floating buttons' gap goes first, then both margins
     * shrink in proportion.
     */
    fun insets(mapHeightPx: Int, sidePx: Int, buttonsPx: Int): MapInsets {
        val budget = mapHeightPx - mapHeightPx / MIN_VISIBLE_PARTS
        val top = topPx + sidePx
        val roomy = MapInsets(top, bottomPx + buttonsPx)
        if (roomy.topPx + roomy.bottomPx <= budget) return roomy
        val tight = MapInsets(top, bottomPx + sidePx)
        if (tight.topPx + tight.bottomPx <= budget) return tight
        val scaledTop = (tight.topPx.toLong() * budget / (tight.topPx + tight.bottomPx)).toInt()
        return MapInsets(scaledTop, (budget - scaledTop).coerceAtLeast(0))
    }

    /** The same margins with the sheet at [sheetPx], as it stands mid-drag: what the padding follows. */
    fun following(sheetPx: Int): MapFraming = copy(bottomPx = sheetPx)

    private data class Key(val bounds: SceneBounds?, val topPx: Int, val bottomPx: Int)

    private companion object {
        const val MIN_VISIBLE_PARTS = 4
    }
}
