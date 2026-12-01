package com.kitsuneapp.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

@OptIn(ExperimentalSharedTransitionApi::class)
internal data class RecordMotion(
    val scope: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val controlsAlpha: State<Float>?,
)

internal val LocalRecordMotion = staticCompositionLocalOf<RecordMotion?> { null }
internal const val RecordMotionMillis = 280

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun recordBounds(modifier: Modifier, id: String?): Modifier {
    val animation = LocalRecordMotion.current
    if (id == null || animation == null) return modifier
    return with(animation.scope) {
        modifier.sharedBounds(
            sharedContentState = rememberSharedContentState(id),
            animatedVisibilityScope = animation.visibility,
            boundsTransform = { _, _ -> tween(RecordMotionMillis, easing = motion) },
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.aboveSharedRecord(): Modifier {
    val animation = LocalRecordMotion.current ?: return this
    val alpha = animation.controlsAlpha ?: return this
    return with(animation.scope) {
        // The overlay bypasses AnimatedContent's fade, so apply the same alpha inside it.
        renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f, renderInOverlay = { true })
            .graphicsLayer { this.alpha = alpha.value }
    }
}
