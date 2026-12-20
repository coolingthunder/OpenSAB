package com.opensab.app.ui.rides.sheet

/** Where the ride sheet rests: its header only, half the screen, or the whole screen. */
enum class SheetStop { PEEK, HALF, FULL }

/** What the sheet decides from its measured heights, without Compose so it can be tested. */
object SheetStops {

    /** The half stop never covers more of the map than this. */
    const val MAX_HALF_FRACTION = 0.65f

    /**
     * The offset of the sheet's top edge from the top of the screen at each stop, in px. Half is
     * [halfHeightPx] tall (the header and the chart under it), capped at [MAX_HALF_FRACTION], and
     * exists only while it sits at least [minHalfGapPx] above the peek: a header too tall leaves
     * none, and neither does one that would leave a stop nobody could tell apart.
     */
    fun anchors(layoutHeightPx: Int, peekHeightPx: Int, halfHeightPx: Int, minHalfGapPx: Int): Map<SheetStop, Float> {
        val peek = (layoutHeightPx - peekHeightPx).coerceAtLeast(0).toFloat()
        val half = layoutHeightPx - minOf(halfHeightPx.toFloat(), layoutHeightPx * MAX_HALF_FRACTION)
        return buildMap {
            put(SheetStop.PEEK, peek)
            if (half < peek && peek - half >= minHalfGapPx) put(SheetStop.HALF, half)
            put(SheetStop.FULL, 0f)
        }
    }

    /** Whether back belongs to the sheet: it rests above its peek, or is on its way up from it. */
    fun backHandled(settled: SheetStop, target: SheetStop): Boolean = settled != SheetStop.PEEK || target != SheetStop.PEEK

    /** A tap on the handle: one stop up, and from the top back to the peek. */
    fun nextOnTap(current: SheetStop, hasHalf: Boolean): SheetStop = when (current) {
        SheetStop.PEEK -> if (hasHalf) SheetStop.HALF else SheetStop.FULL
        SheetStop.HALF -> SheetStop.FULL
        SheetStop.FULL -> SheetStop.PEEK
    }

    /** Back lowers a raised sheet to its peek; from the peek, null: back leaves the detail. */
    fun back(current: SheetStop): SheetStop? = if (current == SheetStop.PEEK) null else SheetStop.PEEK

    /**
     * The sheet's height for the map's bottom margin, only while it rests at [SheetStop.PEEK] or
     * [SheetStop.HALF]. Null while it moves, so the camera never re-frames under the finger, and at
     * [SheetStop.FULL], where the map is covered and keeps the framing it had.
     */
    fun settledHeight(offsetPx: Float, settledAnchorPx: Float, settled: SheetStop, layoutHeightPx: Int): Int? = when {
        settled == SheetStop.FULL -> null
        kotlin.math.abs(offsetPx - settledAnchorPx) >= 1f -> null
        else -> (layoutHeightPx - settledAnchorPx).toInt()
    }

    /**
     * Whether a release moves the sheet at all: only when it is off the stop it rests at. A list
     * flung back to its top carries leftover speed for a sheet that never moved.
     */
    fun shouldSettle(offsetPx: Float, settledAnchorPx: Float): Boolean = kotlin.math.abs(offsetPx - settledAnchorPx) >= 1f

    /**
     * Where the sheet goes when the finger lets go: past [velocityThresholdPx] (negative is upwards)
     * the next stop in that direction, else the closest one.
     */
    fun target(anchors: Map<SheetStop, Float>, offsetPx: Float, velocityPx: Float, velocityThresholdPx: Float): SheetStop {
        val byOffset = anchors.entries.sortedBy { it.value }
        return when {
            velocityPx <= -velocityThresholdPx -> byOffset.lastOrNull { it.value < offsetPx - 1f }?.key ?: byOffset.first().key
            velocityPx >= velocityThresholdPx -> byOffset.firstOrNull { it.value > offsetPx + 1f }?.key ?: byOffset.last().key
            else -> byOffset.minBy { kotlin.math.abs(it.value - offsetPx) }.key
        }
    }

    /**
     * At the top stop the header folds away as the list scrolls up and comes back, before the sheet
     * moves, once the list is back at its start. Takes a scroll [delta] (px, negative upwards) and
     * returns the new fold and the part of the delta the header took.
     */
    fun foldHeader(fold: Float, maxFold: Float, delta: Float): Pair<Float, Float> {
        val next = (fold - delta).coerceIn(0f, maxFold)
        return next to fold - next
    }
}
