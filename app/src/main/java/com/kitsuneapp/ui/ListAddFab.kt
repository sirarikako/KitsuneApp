package com.kitsuneapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kitsuneapp.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private val ListAddFabMargin = 16.dp
private val ListAddFabSize = 56.dp
internal val ListAddFabBottomPadding = ListAddFabMargin + ListAddFabSize + 12.dp

internal data class ListFabScrollTarget(
    val listState: LazyListState,
    val nestedScroll: NestedScrollConnection? = null,
)

private fun Modifier.forwardVerticalScroll(
    scope: CoroutineScope,
    targetProvider: () -> ListFabScrollTarget?,
    flingBehaviorProvider: () -> FlingBehavior,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val target = targetProvider() ?: return@awaitEachGesture
        val velocityTracker = VelocityTracker()
        velocityTracker.addPointerInputChange(down)
        var overSlop = 0f
        val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            overSlop = over
        } ?: return@awaitEachGesture
        velocityTracker.addPointerInputChange(drag)

        val deltas = Channel<Float>(Channel.UNLIMITED)
        val flingVelocity = CompletableDeferred<Float>()
        val flingBehavior = flingBehaviorProvider()
        scope.launch {
            target.listState.scroll(MutatePriority.UserInput) {
                fun dispatch(dy: Float, source: NestedScrollSource): Float {
                    val preY = target.nestedScroll?.onPreScroll(Offset(0f, dy), source)?.y ?: 0f
                    val remaining = dy - preY
                    val listConsumed = scrollBy(-remaining)
                    val totalY = preY - listConsumed
                    target.nestedScroll?.onPostScroll(
                        Offset(0f, totalY),
                        Offset(0f, dy - totalY),
                        source,
                    )
                    return totalY
                }
                for (dy in deltas) {
                    dispatch(dy, NestedScrollSource.UserInput)
                }
                val velocityY = flingVelocity.await()
                if (velocityY != 0f) {
                    val flingScope = object : ScrollScope {
                        override fun scrollBy(pixels: Float): Float =
                            -dispatch(-pixels, NestedScrollSource.SideEffect)
                    }
                    with(flingBehavior) { flingScope.performFling(-velocityY) }
                }
            }
        }

        if (overSlop != 0f) deltas.trySend(overSlop)

        var activePointerId = drag.id
        var completed = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == activePointerId }
                if (change == null) {
                    val replacement = event.changes.firstOrNull { it.pressed }
                    if (replacement == null) {
                        completed = true
                        break
                    }
                    activePointerId = replacement.id
                    velocityTracker.resetTracking()
                    velocityTracker.addPointerInputChange(replacement)
                    continue
                }
                if (change.isConsumed) {
                    completed = false
                    break
                }
                if (!change.pressed) {
                    val otherPressed = event.changes.firstOrNull { it.pressed }
                    if (otherPressed != null) {
                        activePointerId = otherPressed.id
                        velocityTracker.resetTracking()
                        velocityTracker.addPointerInputChange(otherPressed)
                        continue
                    }
                    // Record the UP event so VelocityTracker resets if the pointer paused before release.
                    velocityTracker.addPointerInputChange(change)
                    completed = true
                    break
                }
                velocityTracker.addPointerInputChange(change)
                val deltaY = change.positionChange().y
                if (deltaY != 0f) {
                    deltas.trySend(deltaY)
                    change.consume()
                }
            }
            if (completed) {
                val maxVelocity = viewConfiguration.maximumFlingVelocity
                val velocityY = velocityTracker.calculateVelocity(Velocity(maxVelocity, maxVelocity)).y
                flingVelocity.complete(velocityY)
            }
        } finally {
            flingVelocity.complete(0f)
            deltas.close()
        }
    }
}

@Composable
internal fun BoxScope.ListAddFab(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    scrollTarget: ListFabScrollTarget?,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val flingBehavior = ScrollableDefaults.flingBehavior()
    val currentTarget by rememberUpdatedState(scrollTarget)
    val currentFling by rememberUpdatedState(flingBehavior)
    Surface(
        onClick,
        Modifier.align(Alignment.BottomEnd)
            .aboveReturningRecord()
            .padding(ListAddFabMargin)
            .forwardVerticalScroll(scope, { currentTarget }, { currentFling })
            .semantics { contentDescription = label },
        enabled = enabled,
        shape = CircleShape,
        color = colors.primary,
        contentColor = colors.onPrimary,
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.sizeIn(minWidth = ListAddFabSize, minHeight = ListAddFabSize).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(designIcon(R.drawable.ks_plus), null, Modifier.size(24.dp))
            AnimatedVisibility(expanded, modifier = Modifier.clearAndSetSemantics {},
                enter = expandHorizontally(tween(180, easing = motion), expandFrom = Alignment.Start) + fadeIn(tween(140)),
                exit = shrinkHorizontally(tween(180, easing = motion), shrinkTowards = Alignment.Start) + fadeOut(tween(140))) {
                Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
