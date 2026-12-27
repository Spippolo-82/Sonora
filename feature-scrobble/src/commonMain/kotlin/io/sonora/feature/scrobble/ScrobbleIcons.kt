package io.sonora.feature.scrobble

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ListenBrainzLogo
import io.sonora.core.spi.ScrobbleService

// Logos: Simple Icons (CC0-1.0) for Last.fm; Libre.fm's drawn after its site's icon. The marks belong to their owners.

/** The service's logo in its own colors. */
internal val ScrobbleService.logo: ImageVector
    get() = when (this) {
        ScrobbleService.LastFm -> LastFmLogo
        ScrobbleService.ListenBrainz -> ListenBrainzLogo.color
        ScrobbleService.LibreFm -> LibreFmLogo
    }

private val LastFmLogo: ImageVector by lazy {
    ImageVector.Builder("LastFmColor", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(P_LASTFM), fill = SolidColor(Color(0xFFD51007))).build()
}

private val LibreFmLogo: ImageVector by lazy {
    ImageVector.Builder("LibreFmColor", 24.dp, 24.dp, 32f, 32f)
        .addPath(addPathNodes("M2.9 29a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0Z"), fill = SolidColor(Color(0xFFCC0000)))
        .apply {
            listOf("M1.2 5.4C14 -1 30 5 29.3 29", "M3.2 13.6C12 8.5 23 15 22.4 28", "M5.2 20.5C10 19 15 22 14.5 28.6").forEach { arc ->
                addPath(addPathNodes(arc), stroke = SolidColor(Color(0xFFF57900)), strokeLineWidth = 3.7f, strokeLineCap = StrokeCap.Butt)
            }
        }
        .build()
}

private const val P_LASTFM = "M10.584 17.21l-.88-2.392s-1.43 1.594-3.573 1.594c-1.897 0-3.244-1.649-3.244-4.288 0-3.382 1.704-4.591 3.381-4.591 2.42 0 3.189 1.567 3.849 3.574l.88 2.749c.88 2.666 2.529 4.81 7.285 4.81 3.409 0 5.718-1.044 5.718-3.793 0-2.227-1.265-3.381-3.63-3.931l-1.758-.385c-1.21-.275-1.567-.77-1.567-1.595 0-.934.742-1.484 1.952-1.484 1.32 0 2.034.495 2.144 1.677l2.749-.33c-.22-2.474-1.924-3.492-4.729-3.492-2.474 0-4.893.935-4.893 3.932 0 1.87.907 3.051 3.189 3.601l1.87.44c1.402.33 1.869.907 1.869 1.704 0 1.017-.99 1.43-2.86 1.43-2.776 0-3.93-1.457-4.59-3.464l-.907-2.75c-1.155-3.573-2.997-4.893-6.653-4.893C2.144 5.333 0 7.89 0 12.233c0 4.18 2.144 6.434 5.993 6.434 3.106 0 4.591-1.457 4.591-1.457z"
