package io.sonora.ui.nowplaying

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalDesignColors
import io.ymusic.ui.PlayerBackground
import io.ymusic.ui.YMusicTheme
import io.ymusic.ui.animatedPalette
import io.ymusic.ui.desktopLayoutHole
import io.ymusic.ui.materialPalette
import io.ymusic.ui.rememberArtworkSeed
import io.ymusic.ui.rememberPlayerBackground

/** [content] in the colors of the playing song's cover; in the app's own where the user picked the theme's background. */
@Composable
internal fun CoverTheme(graph: AppGraph, content: @Composable () -> Unit) {
    val palette = LocalDesignColors.current
    val seed by rememberArtworkSeed(graph.player, graph.imageLoader, rememberPlayerBackground(graph) != PlayerBackground.Theme)
    val target = remember(seed, palette) { seed?.let { materialPalette(it, palette.isDark) } ?: palette }
    YMusicTheme(animatedPalette(target), content)
}

/** The cover's color fading toward the surface, for the grounds inside a [CoverTheme]. */
@Composable
internal fun coverBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return Brush.linearGradient(listOf(scheme.primaryContainer, lerp(scheme.primaryContainer, scheme.surface, 0.65f)))
}

/**
 * A place for the video, in [shape]: on desktop the picture lies behind the window, so whatever was painted here is
 * cleared to let it through.
 */
internal fun Modifier.videoWindow(shape: Shape): Modifier =
    clip(shape).then(if (desktopLayoutHole) Modifier.drawBehind { drawRect(Color.Black, blendMode = BlendMode.Clear) } else Modifier)
