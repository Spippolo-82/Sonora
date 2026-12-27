package io.sonora.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** ListenBrainz's logo, from metabrainz/design-system: [mono] to tint like any icon, [color] in its own colors. */
object ListenBrainzLogo {
    val mono: ImageVector by lazy { build("ListenBrainz", Color.Black, Color.Black.copy(alpha = 0.6f)) }
    val color: ImageVector by lazy { build("ListenBrainzColor", Color(0xFF353070), Color(0xFFEB743B)) }

    private fun build(name: String, left: Color, right: Color): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 30f, 30f)
        .addPath(addPathNodes("M14.5 1L2.5 8L2.5 22L14.5 29Z"), fill = SolidColor(left))
        .addPath(addPathNodes("M15.5 1L27.5 8L27.5 22L15.5 29Z"), fill = SolidColor(right))
        .build()
}
