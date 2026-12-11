package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * What a sideways shelf is wrapped in, on top of the row itself.
 *
 * Nothing on the phone, where a finger drags the row. A window's mouse can't
 * swipe sideways, so the desktop wraps each row in the arrows it pages with,
 * the drag that pulls it, and the horizontal wheel.
 */
interface ShelfRowChrome {
    @Composable
    fun Wrap(state: LazyListState, row: @Composable () -> Unit)
}

private object NoShelfRowChrome : ShelfRowChrome {
    @Composable
    override fun Wrap(state: LazyListState, row: @Composable () -> Unit) = row()
}

val LocalShelfRowChrome = staticCompositionLocalOf<ShelfRowChrome> { NoShelfRowChrome }

internal const val SHELF_PAGE_SCROLL_FRACTION = 0.75f
private const val SHELF_WHEEL_STEP_DP = 72f

internal fun shelfPageScrollDistancePx(
    viewportWidthPx: Int,
    fraction: Float = SHELF_PAGE_SCROLL_FRACTION,
): Float = if (viewportWidthPx > 0) (viewportWidthPx * fraction).coerceAtLeast(1f) else 0f

internal fun computeShelfWheelDeltaPx(
    scrollDeltaX: Float,
    scrollDeltaY: Float,
    isShiftPressed: Boolean,
    overEdgeControl: Boolean,
    stepPx: Float,
): Float {
    if (stepPx <= 0f) return 0f
    if (scrollDeltaX != 0f) return scrollDeltaX * stepPx
    if ((isShiftPressed || overEdgeControl) && scrollDeltaY != 0f) return scrollDeltaY * stepPx
    return 0f
}

internal fun shouldStartHorizontalDrag(
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float,
): Boolean = abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)

/**
 * Desktop pointer/mouse wrapper for horizontal shelves:
 * - Overlaid `<` / `>` circular edge buttons when [LazyListState.canScrollBackward] /
 *   [LazyListState.canScrollForward] is true, smoothly paging ~75% of viewport width.
 * - Horizontal mouse-wheel / touchpad / Shift+wheel scrolling.
 * - Click-drag horizontal panning with touch-slop threshold so card clicks still open items.
 */
object DesktopShelfRowChrome : ShelfRowChrome {
    @Composable
    override fun Wrap(state: LazyListState, row: @Composable () -> Unit) {
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val viewConfiguration = LocalViewConfiguration.current
        val wheelStepPx = with(density) { SHELF_WHEEL_STEP_DP.dp.toPx() }
        val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(with(density) { 6.dp.toPx() })

        var isRowHovered by remember { mutableStateOf(false) }
        val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
        val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(state) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            when (event.type) {
                                PointerEventType.Enter -> isRowHovered = true
                                PointerEventType.Exit -> isRowHovered = false
                                PointerEventType.Scroll -> {
                                    val change = event.changes.firstOrNull() ?: continue
                                    if (change.isConsumed) continue
                                    val deltaPx = computeShelfWheelDeltaPx(
                                        scrollDeltaX = change.scrollDelta.x,
                                        scrollDeltaY = change.scrollDelta.y,
                                        isShiftPressed = event.keyboardModifiers.isShiftPressed,
                                        overEdgeControl = false,
                                        stepPx = wheelStepPx,
                                    )
                                    if (deltaPx != 0f) {
                                        val canMove = (deltaPx < 0f && state.canScrollBackward) ||
                                            (deltaPx > 0f && state.canScrollForward)
                                        if (canMove || event.keyboardModifiers.isShiftPressed || change.scrollDelta.x != 0f) {
                                            change.consume()
                                            scope.launch { state.scrollBy(deltaPx) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(state, touchSlop) {
                    val velocityTracker = VelocityTracker()
                    awaitPointerEventScope {
                        while (true) {
                            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
                            if (downEvent.type != PointerEventType.Press) continue
                            if (!downEvent.buttons.isPrimaryPressed) continue
                            val down = downEvent.changes.firstOrNull() ?: continue
                            if (down.type != PointerType.Mouse) continue

                            val pointerId = down.id
                            val startPos = down.position
                            var prevPos = startPos
                            var dragging = false
                            var aborted = false
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, startPos)

                            while (true) {
                                val nextEvent = awaitPointerEvent(PointerEventPass.Initial)
                                val change = nextEvent.changes.firstOrNull { it.id == pointerId }
                                    ?: nextEvent.changes.firstOrNull()
                                if (change == null) break

                                if (!change.pressed || nextEvent.type == PointerEventType.Release) {
                                    if (dragging) {
                                        change.consume()
                                        val vx = velocityTracker.calculateVelocity().x
                                        if (abs(vx) > 80f) {
                                            scope.launch {
                                                state.animateScrollBy((-vx * 0.18f).coerceIn(-1600f, 1600f))
                                            }
                                        }
                                    }
                                    break
                                }

                                if (aborted) continue

                                val dx = change.position.x - prevPos.x
                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y
                                prevPos = change.position

                                if (!dragging) {
                                    if (shouldStartHorizontalDrag(totalDx, totalDy, touchSlop)) {
                                        dragging = true
                                    } else if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                        aborted = true
                                        continue
                                    }
                                }

                                if (dragging) {
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    if (dx != 0f) {
                                        state.dispatchRawDelta(-dx)
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            row()

            ShelfEdgeNavButton(
                visible = canScrollBackward,
                rowHovered = isRowHovered,
                isNext = false,
                onClick = {
                    val pagePx = shelfPageScrollDistancePx(state.layoutInfo.viewportSize.width)
                    if (pagePx > 0f) {
                        scope.launch { state.animateScrollBy(-pagePx) }
                    }
                },
                onWheelScroll = { deltaY ->
                    val deltaPx = computeShelfWheelDeltaPx(
                        scrollDeltaX = 0f,
                        scrollDeltaY = deltaY,
                        isShiftPressed = false,
                        overEdgeControl = true,
                        stepPx = wheelStepPx,
                    )
                    if (deltaPx != 0f) scope.launch { state.scrollBy(deltaPx) }
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp),
            )

            ShelfEdgeNavButton(
                visible = canScrollForward,
                rowHovered = isRowHovered,
                isNext = true,
                onClick = {
                    val pagePx = shelfPageScrollDistancePx(state.layoutInfo.viewportSize.width)
                    if (pagePx > 0f) {
                        scope.launch { state.animateScrollBy(pagePx) }
                    }
                },
                onWheelScroll = { deltaY ->
                    val deltaPx = computeShelfWheelDeltaPx(
                        scrollDeltaX = 0f,
                        scrollDeltaY = deltaY,
                        isShiftPressed = false,
                        overEdgeControl = true,
                        stepPx = wheelStepPx,
                    )
                    if (deltaPx != 0f) scope.launch { state.scrollBy(deltaPx) }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
            )
        }
    }
}

@Composable
private fun ShelfEdgeNavButton(
    visible: Boolean,
    rowHovered: Boolean,
    isNext: Boolean,
    onClick: () -> Unit,
    onWheelScroll: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var buttonHovered by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = when {
            buttonHovered -> 1f
            rowHovered -> 0.92f
            else -> 0.68f
        },
        animationSpec = tween(durationMillis = 150),
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.85f),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.85f),
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (buttonHovered) 0.98f else 0.88f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 4.dp,
            shadowElevation = if (buttonHovered) 8.dp else 4.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (buttonHovered) 0.85f else 0.45f),
            ),
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer { this.alpha = alpha }
                .semantics {
                    role = Role.Button
                    contentDescription = if (isNext) "Scroll shelf right" else "Scroll shelf left"
                }
                .pointerInput(onWheelScroll) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            when (event.type) {
                                PointerEventType.Enter -> buttonHovered = true
                                PointerEventType.Exit -> buttonHovered = false
                                PointerEventType.Scroll -> {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val delta = if (change.scrollDelta.x != 0f) change.scrollDelta.x else change.scrollDelta.y
                                    if (delta != 0f) {
                                        change.consume()
                                        onWheelScroll(delta)
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isNext) {
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight
                    } else {
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft
                    },
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** A sideways-scrolling shelf, in whatever the platform wraps one in — see [ShelfRowChrome].
 *
 * Snaps to each cell rather than stopping mid-card: a fling always settles with
 * a column aligned to the leading edge instead of leaving items cut in half.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfRow(
    contentPadding: PaddingValues,
    horizontalArrangement: Arrangement.Horizontal,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    flingBehavior: FlingBehavior = rememberSnapFlingBehavior(lazyListState = state),
    content: LazyListScope.() -> Unit,
) {
    val activeChrome = LocalShelfRowChrome.current.let { provided ->
        if (provided === NoShelfRowChrome && LocalIsDesktopLayout.current) DesktopShelfRowChrome else provided
    }
    activeChrome.Wrap(state) {
        LazyRow(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            flingBehavior = flingBehavior,
            content = content,
        )
    }
}
