package io.ymusic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

private const val PAGE_CHANGE_MILLIS = 300

/**
 * Slides [content] in from the side whenever [page] changes: from the end when [depth] grew (a page opened), from
 * the start when it shrank (back). Only the new page moves; the one it replaces is gone at once, since its
 * session may already be closed.
 */
@Composable
internal fun PageSlide(page: Any?, depth: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val last = remember { intArrayOf(depth) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(page) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        val forward = depth >= last[0]
        last[0] = depth
        offset.snapTo(if (forward) 0.25f else -0.25f)
        alpha.snapTo(0f)
        launch { alpha.animateTo(1f, tween(PAGE_CHANGE_MILLIS * 3 / 4)) }
        offset.animateTo(0f, tween(PAGE_CHANGE_MILLIS, easing = FastOutSlowInEasing))
    }
    Box(
        modifier.fillMaxSize().graphicsLayer {
            translationX = offset.value * size.width
            this.alpha = alpha.value
        },
    ) { content() }
}
