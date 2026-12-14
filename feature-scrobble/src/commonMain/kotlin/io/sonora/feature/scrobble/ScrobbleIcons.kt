package io.sonora.feature.scrobble

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.ScrobbleService

// Logos: Simple Icons (CC0-1.0) for Last.fm; metabrainz/design-system for ListenBrainz. The marks belong to their owners.

/** The service's logo in its own colors; null for one without a logo here. */
internal val ScrobbleService.logo: ImageVector?
    get() = when (this) {
        ScrobbleService.LastFm -> LastFmLogo
        ScrobbleService.ListenBrainz -> ListenBrainzLogo
        ScrobbleService.LibreFm -> null
    }

private val LastFmLogo: ImageVector by lazy { vector("LastFmColor", 24f, listOf(P_LASTFM to Color(0xFFD51007))) }

private val ListenBrainzLogo: ImageVector by lazy {
    vector("ListenBrainzColor", 30f, listOf(P_LB_LEFT to Color(0xFF353070), P_LB_RIGHT to Color(0xFFEB743B)))
}

/** Material Symbols' "graphic_eq", for a service without a logo. */
internal val GraphicEq: ImageVector by lazy {
    ImageVector.Builder("GraphicEq", 24.dp, 24.dp, 960f, 960f)
        .addGroup(translationY = 960f)
        .apply { addPath(addPathNodes(P_GRAPHIC_EQ), fill = SolidColor(Color.Black)) }
        .clearGroup()
        .build()
}

private fun vector(name: String, viewport: Float, paths: List<Pair<String, Color>>): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = viewport, viewportHeight = viewport).apply {
        paths.forEach { (d, fill) -> addPath(pathData = addPathNodes(d), fill = SolidColor(fill)) }
    }.build()

private const val P_LASTFM = "M10.584 17.21l-.88-2.392s-1.43 1.594-3.573 1.594c-1.897 0-3.244-1.649-3.244-4.288 0-3.382 1.704-4.591 3.381-4.591 2.42 0 3.189 1.567 3.849 3.574l.88 2.749c.88 2.666 2.529 4.81 7.285 4.81 3.409 0 5.718-1.044 5.718-3.793 0-2.227-1.265-3.381-3.63-3.931l-1.758-.385c-1.21-.275-1.567-.77-1.567-1.595 0-.934.742-1.484 1.952-1.484 1.32 0 2.034.495 2.144 1.677l2.749-.33c-.22-2.474-1.924-3.492-4.729-3.492-2.474 0-4.893.935-4.893 3.932 0 1.87.907 3.051 3.189 3.601l1.87.44c1.402.33 1.869.907 1.869 1.704 0 1.017-.99 1.43-2.86 1.43-2.776 0-3.93-1.457-4.59-3.464l-.907-2.75c-1.155-3.573-2.997-4.893-6.653-4.893C2.144 5.333 0 7.89 0 12.233c0 4.18 2.144 6.434 5.993 6.434 3.106 0 4.591-1.457 4.591-1.457z"
private const val P_LB_LEFT = "M14.5 1L2.5 8L2.5 22L14.5 29Z"
private const val P_LB_RIGHT = "M15.5 1L27.5 8L27.5 22L15.5 29Z"
private const val P_GRAPHIC_EQ = "M280-280v-400q0-17 11.5-28.5T320-720q17 0 28.5 11.5T360-680v400q0 17-11.5 28.5T320-240q-17 0-28.5-11.5T280-280Zm160 160v-720q0-17 11.5-28.5T480-880q17 0 28.5 11.5T520-840v720q0 17-11.5 28.5T480-80q-17 0-28.5-11.5T440-120ZM120-440v-80q0-17 11.5-28.5T160-560q17 0 28.5 11.5T200-520v80q0 17-11.5 28.5T160-400q-17 0-28.5-11.5T120-440Zm480 160v-400q0-17 11.5-28.5T640-720q17 0 28.5 11.5T680-680v400q0 17-11.5 28.5T640-240q-17 0-28.5-11.5T600-280Zm160-160v-80q0-17 11.5-28.5T800-560q17 0 28.5 11.5T840-520v80q0 17-11.5 28.5T800-400q-17 0-28.5-11.5T760-440Z"
