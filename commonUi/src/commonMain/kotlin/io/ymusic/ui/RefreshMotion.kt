package io.ymusic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * An item of a list whose content refreshes in place: an item that stays does not move, one that moves glides to
 * its place, a new one fades in and a removed one fades out. The items shown first do not animate.
 */
@Composable
internal fun LazyItemScope.refreshMotion(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

/** [refreshMotion] for an item outside a lazy list: it fades in when [new], that is when it was not shown at first. */
@Composable
internal fun Modifier.refreshMotion(new: Boolean): Modifier {
    if (!new) return this
    val alpha = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(Unit) { alpha.animateTo(1f, spec) }
    return graphicsLayer { this.alpha = alpha.value }
}
