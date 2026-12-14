package io.sonora.feature.sponsorblock

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal val SponsorBlockIcon: ImageVector by lazy {
    val ink = SolidColor(Color.Black)
    ImageVector.Builder("SponsorBlock", 24.dp, 24.dp, 300f, 300f)
        .addPath(addPathNodes(P_S), fill = ink)
        .addPath(addPathNodes(P_RIGHT), stroke = ink, strokeLineWidth = 25f, strokeLineCap = StrokeCap.Square)
        .addPath(addPathNodes(P_LEFT), stroke = ink, strokeLineWidth = 25f, strokeLineCap = StrokeCap.Square)
        .addPath(addPathNodes(P_RING), stroke = ink, strokeLineWidth = 25f)
        .build()
}

private const val P_S = "M112.79,181.53a72.8,72.8 0,0 0,31.6 7.85c13.09,0 20,-5.42 20,-13.65 0,-7.85 -6,-12.34 -21.13,-17.77 -21,-7.29 -34.6,-18.88 -34.6,-37.21 0,-21.5 18,-38 47.69,-38 14.21,0 24.68,3 32.16,6.36l-6.36,23a59.91,59.91 0,0 0,-26.36 -6c-12.34,0 -18.33,5.61 -18.33,12.15 0,8 7.11,11.6 23.38,17.77 22.25,8.22 32.72,19.82 32.72,37.58 0,21.13 -16.27,39.08 -50.86,39.08 -14.4,0 -28.61,-3.74 -35.72,-7.66Z"

private const val P_RIGHT = "M256.55,150L218.5,150"

private const val P_LEFT = "M81.5,150L43.45,150"

private const val P_RING = "M150,150m-112.16,0a112.16,112.16 0,1 1,224.32 0a112.16,112.16 0,1 1,-224.32 0"
