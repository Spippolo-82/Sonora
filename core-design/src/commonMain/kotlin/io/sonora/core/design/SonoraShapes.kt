package io.sonora.core.design

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon

/** Corner sizes of a control whose corners tighten while pressed (M3 Expressive's press morph). */
@Immutable
data class SonoraPressMorph(val rest: Dp, val pressed: Dp)

/** The organic shapes that tell sources apart at a glance (badges, avatars). */
@Immutable
data class SonoraOrganicShapes(
    val server: RoundedPolygon,
    val device: RoundedPolygon,
    val service: RoundedPolygon,
)

/** The same scale as `:commonUi`'s MaterialExpressiveTheme shapes, plus the pill and the organic shapes. */
@Immutable
data class SonoraShapes(
    val extraSmall: Shape = RoundedCornerShape(8.dp),
    val small: Shape = RoundedCornerShape(12.dp),
    val medium: Shape = RoundedCornerShape(16.dp),
    val large: Shape = RoundedCornerShape(24.dp),
    val extraLarge: Shape = RoundedCornerShape(32.dp),
    val full: Shape = CircleShape,
    val organic: SonoraOrganicShapes = DefaultOrganicShapes,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val DefaultOrganicShapes = SonoraOrganicShapes(
    server = MaterialShapes.Cookie9Sided,
    device = MaterialShapes.Cookie4Sided,
    service = MaterialShapes.Clover4Leaf,
)

@Composable
fun SonoraPressMorph.shape(interaction: InteractionSource): RoundedCornerShape {
    val isPressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (isPressed) pressed else rest,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    )
    return RoundedCornerShape(corner)
}
