package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow

/** The palette the user's theme settings give, following the playing cover or the wallpaper where they ask for it. */
@Composable
internal fun appPalette(graph: AppGraph): DesignPalette {
    val themePref by remember(graph) { graph.settings.flow(AppSettings.theme) }.collectAsStateWithLifecycle()
    val accentPref by remember(graph) { graph.settings.flow(AppSettings.themeAccent) }.collectAsStateWithLifecycle()
    val presetAccentPref by remember(graph) { graph.settings.flow(AppSettings.themePresetAccent) }.collectAsStateWithLifecycle()
    val fromArtwork by remember(graph) { graph.settings.flow(AppSettings.themeFromArtwork) }.collectAsStateWithLifecycle()
    val fromWallpaper by remember(graph) { graph.settings.flow(AppSettings.themeFromWallpaper) }.collectAsStateWithLifecycle()
    val artworkSeed by rememberArtworkSeed(graph.player, graph.imageLoader, themePref == MaterialYouTheme && fromArtwork)
    val wallpaperSeed = remember(graph, fromWallpaper) { if (fromWallpaper) graph.systemAccent?.invoke() else null }
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val seed = artworkSeed ?: wallpaperSeed
    return animatedPalette(
        remember(themePref, systemDark, accentPref, presetAccentPref, seed) { designPaletteFor(themePref, systemDark, accentPref, presetAccentPref, seed) },
    )
}
