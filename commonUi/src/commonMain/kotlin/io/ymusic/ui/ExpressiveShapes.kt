package io.ymusic.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp

/** M3 Expressive's press morph: the corners tighten while [interaction] is pressed and spring back on release. */
@Composable
internal fun expressivePressShape(interaction: InteractionSource, rest: Dp, pressed: Dp): RoundedCornerShape {
    val isPressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (isPressed) pressed else rest,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    )
    return RoundedCornerShape(corner)
}
