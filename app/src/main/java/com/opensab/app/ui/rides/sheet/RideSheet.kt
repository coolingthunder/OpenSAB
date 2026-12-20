package com.opensab.app.ui.rides.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.opensab.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The ride sheet's position. **Owner of the sheet's drag state**: one per detail, made by
 * [rememberRideSheetState]; the screen reads where it is and asks it to move, nothing else drives it.
 */
@Stable
class RideSheetState internal constructor(initial: SheetStop) {

    internal val draggable = AnchoredDraggableState(initial)
    internal var layoutHeightPx by mutableIntStateOf(0)

    /** How much of the header has folded away at the top stop, in px; its full height is [headerPx]. */
    internal var headerFoldPx by mutableFloatStateOf(0f)
    internal var headerPx by mutableIntStateOf(0)

    /** Whether the header, and the title in it, has folded out of sight: the top bar then shows the title. */
    val headerHidden: Boolean get() = headerPx > 0 && headerFoldPx >= headerPx / 2f

    /** The stop the sheet last came to rest at; it changes once a move ends, not when it starts. */
    val stop: SheetStop get() = draggable.settledValue

    /** The stop the sheet rests at or is moving to right now. */
    val target: SheetStop get() = draggable.targetValue

    /** Whether the sheet has measured its stops: before that it is not drawn. */
    val measured: Boolean get() = draggable.anchors.size > 0 && layoutHeightPx > 0

    /** Where the sheet's top edge is now, in px from the top; the bottom of the screen until measured. */
    val offsetPx: Float get() = draggable.offset.takeUnless { it.isNaN() || !measured } ?: layoutHeightPx.toFloat()

    /** How much of the screen the sheet covers now, in px: nothing until measured. */
    val visibleHeightPx: Int get() = if (measured) (layoutHeightPx - offsetPx).roundToInt().coerceAtLeast(0) else 0

    /** The sheet's height for the map's margin, only while it rests below [SheetStop.FULL]. */
    val settledHeightPx: Int?
        get() {
            val anchor = draggable.anchors.positionOf(draggable.settledValue)
            if (anchor.isNaN() || layoutHeightPx == 0) return null
            return SheetStops.settledHeight(offsetPx, anchor, draggable.settledValue, layoutHeightPx)
        }

    suspend fun animateTo(stop: SheetStop) {
        val target = if (draggable.anchors.hasPositionFor(stop)) stop else SheetStop.FULL
        draggable.animateTo(target)
    }

    /** The stops the sheet has now, with their offsets. */
    internal fun anchorMap(): Map<SheetStop, Float> = SheetStop.entries.mapNotNull { stop ->
        draggable.anchors.positionOf(stop).takeUnless(Float::isNaN)?.let { stop to it }
    }.toMap()

    /** One stop up, for the accessibility action. */
    internal suspend fun expand() {
        animateTo(if (stop == SheetStop.PEEK && draggable.anchors.hasPositionFor(SheetStop.HALF)) SheetStop.HALF else SheetStop.FULL)
    }

    internal companion object {
        val Saver: Saver<RideSheetState, String> = Saver(save = { it.stop.name }, restore = { RideSheetState(SheetStop.valueOf(it)) })
    }
}

@Composable
fun rememberRideSheetState(initial: SheetStop = SheetStop.PEEK): RideSheetState =
    rememberSaveable(saver = RideSheetState.Saver) { RideSheetState(initial) }

/**
 * A sheet over the map that rests at its [header], at the header plus [half] (the first thing in
 * the list, so the chart shows with the map) or at the whole screen. Dragging the list upwards
 * raises the sheet before it scrolls the list; with the list at its start, dragging down lowers the
 * sheet. At [SheetStop.FULL] the corners square off, the handle gives way and [topBar] shows.
 */
@Composable
fun RideSheet(
    state: RideSheetState,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    half: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navigationBarPx = with(density) { navigationBar.roundToPx() }
    val velocityThresholdPx = with(density) { FLICK_VELOCITY.toPx() }
    val minHalfGapPx = with(density) { MIN_HALF_GAP.roundToPx() }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var halfBlockPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val layoutHeightPx = constraints.maxHeight
        LaunchedEffect(layoutHeightPx, headerHeightPx, halfBlockPx, navigationBarPx) {
            if (headerHeightPx == 0) return@LaunchedEffect
            state.layoutHeightPx = layoutHeightPx
            val peek = headerHeightPx + navigationBarPx
            val anchors = SheetStops.anchors(layoutHeightPx, peek, halfHeightPx = peek + halfBlockPx, minHalfGapPx = minHalfGapPx)
            val keep = state.draggable.targetValue.takeIf { it in anchors } ?: SheetStop.PEEK
            state.draggable.updateAnchors(DraggableAnchors { anchors.forEach { (stop, offset) -> stop at offset } }, keep)
        }
        val full = state.draggable.targetValue == SheetStop.FULL
        val corner by animateDpAsState(if (full) 0.dp else CORNER, label = "sheet corner")
        val connection = remember(state) { SheetScrollConnection(state, velocityThresholdPx, scope) }
        val list = rememberLazyListState()
        // Lowered to its peek, the sheet starts over from the top the next time it is raised.
        LaunchedEffect(state.stop) { if (state.stop == SheetStop.PEEK) list.scrollToItem(0) }
        // Leaving the top stop brings the whole header back.
        LaunchedEffect(full) { if (!full) state.headerFoldPx = 0f }
        val surface = MaterialTheme.colorScheme.surfaceContainerLow

        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                // Nothing drawn before the stops are known: no frame of a sheet over the whole map.
                .graphicsLayer { alpha = if (state.measured) 1f else 0f }
                .widthIn(max = MAX_WIDTH)
                .fillMaxWidth()
                .fillMaxHeight()
                .offset { IntOffset(0, state.offsetPx.roundToInt()) }
                .nestedScroll(connection)
                .anchoredDraggable(
                    state = state.draggable,
                    orientation = Orientation.Vertical,
                    flingBehavior = rememberSheetFling(state, velocityThresholdPx),
                ),
            shape = RoundedCornerShape(topStart = corner, topEnd = corner),
            color = surface,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(full) { topBar() }
                // Measured whole, so the peek never changes; drawn minus what has folded at the top stop.
                Column(
                    Modifier
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            if (headerHeightPx != placeable.height) headerHeightPx = placeable.height
                            if (state.headerPx != placeable.height) state.headerPx = placeable.height
                            val fold = state.headerFoldPx.roundToInt().coerceIn(0, placeable.height)
                            layout(placeable.width, placeable.height - fold) { placeable.place(0, -fold) }
                        },
                ) {
                    Handle(state, visible = !full, scope)
                    header()
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = navigationBar + 24.dp),
                ) {
                    item(key = "sheet-half") { Box(Modifier.onSizeChanged { halfBlockPx = it.height }) { half() } }
                    content()
                }
            }
        }
        // The gesture bar's band: whatever lies below the stop the sheet rests at never shows there.
        if (navigationBar > 0.dp) {
            val band = navigationBar + SCRIM_FADE
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = if (state.measured) 1f else 0f }
                    .widthIn(max = MAX_WIDTH)
                    .fillMaxWidth()
                    .height(band)
                    .background(Brush.verticalGradient(0f to Color.Transparent, SCRIM_FADE / band to surface, 1f to surface)),
            )
        }
    }
}

/** Kept in place at the top so the header's height, and so the peek, never change with it. */
@Composable
private fun Handle(state: RideSheetState, visible: Boolean, scope: CoroutineScope) {
    val expand = stringResource(R.string.rides_sheet_expand)
    val collapse = stringResource(R.string.rides_sheet_collapse)
    val label = stringResource(R.string.rides_sheet_handle)
    val description = stringResource(
        when (state.stop) {
            SheetStop.PEEK -> R.string.rides_sheet_peek
            SheetStop.HALF -> R.string.rides_sheet_half
            SheetStop.FULL -> R.string.rides_sheet_full
        }
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(HANDLE_AREA)
            .alpha(if (visible) 1f else 0f)
            .clickable(enabled = visible, onClickLabel = expand) {
                val hasHalf = state.draggable.anchors.hasPositionFor(SheetStop.HALF)
                scope.launch { state.animateTo(SheetStops.nextOnTap(state.stop, hasHalf)) }
            }
            .semantics {
                contentDescription = label
                stateDescription = description
                customActions = listOfNotNull(
                    CustomAccessibilityAction(expand) { scope.launch { state.expand() }; true }.takeIf { state.stop != SheetStop.FULL },
                    CustomAccessibilityAction(collapse) { scope.launch { state.animateTo(SheetStop.PEEK) }; true }.takeIf { state.stop != SheetStop.PEEK },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 32.dp, height = 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
    }
}

/**
 * The list hands its drags to the sheet: upwards while the sheet is below its top, downwards once
 * the list has nothing left to scroll. A release settles on [SheetStops.target].
 */
private class SheetScrollConnection(
    private val state: RideSheetState,
    private val velocityThresholdPx: Float,
    private val scope: CoroutineScope,
) : NestedScrollConnection {

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y >= 0) return Offset.Zero
        val raised = if (source == NestedScrollSource.UserInput) state.draggable.dispatchRawDelta(available.y) else 0f
        val folded = if (atTop()) fold(available.y - raised) else 0f
        return Offset(0f, raised + folded)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0) return Offset.Zero
        val unfolded = fold(available.y)
        val lowered = if (source == NestedScrollSource.UserInput) state.draggable.dispatchRawDelta(available.y - unfolded) else 0f
        return Offset(0f, unfolded + lowered)
    }

    private fun atTop(): Boolean {
        val full = state.draggable.anchors.positionOf(SheetStop.FULL)
        return !full.isNaN() && state.offsetPx <= full + 0.5f
    }

    /** Folds or unfolds the header by [delta] and returns what it took. */
    private fun fold(delta: Float): Float {
        if (delta == 0f) return 0f
        val (next, taken) = SheetStops.foldHeader(state.headerFoldPx, state.headerPx.toFloat(), delta)
        state.headerFoldPx = next
        return taken
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        return if (available.y < 0 && moved()) {
            settle(available.y)
            available
        } else {
            Velocity.Zero
        }
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (!moved()) return Velocity.Zero
        settle(available.y)
        return available
    }

    private fun moved(): Boolean {
        val anchor = state.draggable.anchors.positionOf(state.draggable.settledValue)
        return !anchor.isNaN() && SheetStops.shouldSettle(state.offsetPx, anchor)
    }

    private fun settle(velocity: Float) {
        val anchors = state.anchorMap()
        if (anchors.isEmpty()) return
        val target = SheetStops.target(anchors, state.offsetPx, velocity, velocityThresholdPx)
        scope.launch { state.draggable.animateTo(target) }
    }
}

/**
 * Releasing the header settles on [SheetStops.target], the same rule as releasing the list:
 * Foundation's default counts almost any release as a flick and flies past the half stop.
 */
@Composable
private fun rememberSheetFling(state: RideSheetState, velocityThresholdPx: Float): TargetedFlingBehavior =
    remember(state, velocityThresholdPx) {
        snapFlingBehavior(
            snapLayoutInfoProvider = object : SnapLayoutInfoProvider {
                override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f

                override fun calculateSnapOffset(velocity: Float): Float {
                    val anchors = state.anchorMap()
                    if (anchors.isEmpty()) return 0f
                    return anchors.getValue(SheetStops.target(anchors, state.offsetPx, velocity, velocityThresholdPx)) - state.offsetPx
                }
            },
            decayAnimationSpec = exponentialDecay(),
            snapAnimationSpec = AnchoredDraggableDefaults.SnapAnimationSpec,
        )
    }

private val MAX_WIDTH = 640.dp
private val CORNER = 28.dp
private val HANDLE_AREA = 24.dp
private val FLICK_VELOCITY = 400.dp
private val MIN_HALF_GAP = 64.dp
private val SCRIM_FADE = 8.dp
