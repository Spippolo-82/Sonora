package io.ymusic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.player_background_blur
import io.ymusic.ui.resources.player_background_color
import io.ymusic.ui.resources.player_background_theme
import io.ymusic.ui.resources.player_seek_bars
import io.ymusic.ui.resources.player_seek_flat
import io.ymusic.ui.resources.player_seek_wavy
import io.ymusic.ui.resources.settings_player_background
import io.ymusic.ui.resources.settings_player_seek
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What Now Playing paints behind its controls and queue. */
internal enum class PlayerBackground(val key: String, val label: StringResource) {
    Theme("theme", Res.string.player_background_theme),
    Color("color", Res.string.player_background_color),
    Blur("blur", Res.string.player_background_blur),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Theme
    }
}

/** [content] over the background the user picked for Now Playing: the theme's surface, the cover's color, or the cover blurred. */
@Composable
internal fun PlayerBackdrop(graph: AppGraph, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val pref by remember(graph) { graph.settings.flow(AppSettings.playerBackground) }.collectAsStateWithLifecycle()
    Box(modifier.clipToBounds().background(DesignColors.Surface)) {
        when (PlayerBackground.of(pref)) {
            PlayerBackground.Theme -> Unit
            PlayerBackground.Color -> {
                val seed by rememberArtworkSeed(graph.player, graph.imageLoader, enabled = true, log = graph.logger?.fork("player-backdrop"))
                val tint by animateColorAsState(seed ?: DesignColors.Surface, tween(COLOR_FADE_MS))
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(tint.copy(alpha = COLOR_ALPHA), tint.copy(alpha = COLOR_ALPHA / 3), DesignColors.Surface)),
                    ),
                )
            }
            PlayerBackground.Blur -> {
                val cover by rememberTinyCover(graph)
                cover?.let {
                    // A tiny decode stretched with smooth filtering is the blur where Modifier.blur does nothing (Android < 12).
                    Image(
                        it,
                        null,
                        Modifier.matchParentSize().blur(BLUR_RADIUS.dp),
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                    )
                }
                Box(Modifier.matchParentSize().background(DesignColors.Surface.copy(alpha = BLUR_SCRIM_ALPHA)))
            }
        }
        content()
    }
}

@Composable
private fun rememberTinyCover(graph: AppGraph) = produceState<ImageBitmap?>(null, graph) {
    val loader = graph.imageLoader ?: return@produceState
    graph.player.queue.map { it.currentItem?.displayThumbnailUrl }.distinctUntilChanged().collect { url ->
        value = url?.let { loader.loadOrNull(it, TINY_COVER_PX, TINY_COVER_PX) }
    }
}

/** Now Playing's look: its background and its seek bar. */
@Composable
internal fun PlayerLookRows(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val background by remember(graph) { graph.settings.flow(AppSettings.playerBackground) }.collectAsStateWithLifecycle()
    val seek by remember(graph) { graph.settings.flow(AppSettings.playerSeekStyle) }.collectAsStateWithLifecycle()
    ChoiceRow(Res.string.settings_player_background, PlayerBackground.of(background), PlayerBackground.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.playerBackground, it.key) }
    }
    ChoiceRow(Res.string.settings_player_seek, SeekStyle.of(seek), SeekStyle.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.playerSeekStyle, it.key) }
    }
}

private val SeekStyle.label
    get() = when (this) {
        SeekStyle.Wavy -> Res.string.player_seek_wavy
        SeekStyle.Flat -> Res.string.player_seek_flat
        SeekStyle.Bars -> Res.string.player_seek_bars
    }

private const val COLOR_ALPHA = 0.32f
private const val COLOR_FADE_MS = 600
private const val BLUR_RADIUS = 24
private const val BLUR_SCRIM_ALPHA = 0.62f
private const val TINY_COVER_PX = 32
