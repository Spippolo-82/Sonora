package io.ymusic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.imageloader.ImageRequest
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.player_background_blur
import io.ymusic.ui.resources.player_background_color
import io.ymusic.ui.resources.player_background_theme
import io.ymusic.ui.resources.player_blur_light
import io.ymusic.ui.resources.player_blur_medium
import io.ymusic.ui.resources.player_blur_strong
import io.ymusic.ui.resources.player_seek_bars
import io.ymusic.ui.resources.player_seek_flat
import io.ymusic.ui.resources.player_seek_wavy
import io.ymusic.ui.resources.settings_player_actions
import io.ymusic.ui.resources.settings_player_actions_hint
import io.ymusic.ui.resources.settings_player_background
import io.ymusic.ui.resources.settings_player_bars
import io.ymusic.ui.resources.settings_player_bars_hint
import io.ymusic.ui.resources.settings_player_blur
import io.ymusic.ui.resources.settings_player_lyric_line
import io.ymusic.ui.resources.settings_player_lyric_line_hint
import io.ymusic.ui.resources.settings_player_seek
import io.ymusic.ui.resources.settings_waveform_streamed
import io.ymusic.ui.resources.settings_waveform_streamed_hint
import io.ymusic.ui.resources.settings_waveform_wifi_only
import io.ymusic.ui.resources.settings_waveform_wifi_only_hint
import kotlinx.coroutines.flow.collectLatest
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

/** How much the blurred background blurs, and how much of the theme's surface shows over it. */
internal enum class PlayerBlur(val key: String, val label: StringResource, val radius: Int, val scrim: Float) {
    Light("light", Res.string.player_blur_light, 12, 0.7f),
    Medium("medium", Res.string.player_blur_medium, 24, 0.62f),
    Strong("strong", Res.string.player_blur_strong, 48, 0.5f),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Medium
    }
}

/** The background the user picked; until they do, a desktop window takes the cover's color. */
@Composable
internal fun rememberPlayerBackground(graph: AppGraph): PlayerBackground {
    val unset = (if (desktopLayoutHole) PlayerBackground.Color else PlayerBackground.Theme).key
    val key by remember(graph) { graph.settings.string(AppSettings.playerBackground.key, unset) }.collectAsStateWithLifecycle()
    return PlayerBackground.of(key)
}

/** [content] over the background the user picked for Now Playing: the theme's surface, the cover's color, or the cover blurred. */
@Composable
internal fun PlayerBackdrop(graph: AppGraph, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val background = rememberPlayerBackground(graph)
    Box(modifier.clipToBounds().background(DesignColors.Surface)) {
        when (background) {
            PlayerBackground.Theme -> Unit
            PlayerBackground.Color -> {
                val seed by rememberArtworkSeed(graph.player, graph.imageLoader, enabled = true)
                val tint by animateColorAsState(seed ?: DesignColors.Surface, tween(COLOR_FADE_MS))
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(tint.copy(alpha = COLOR_ALPHA), tint.copy(alpha = COLOR_ALPHA / 3), DesignColors.Surface)),
                    ),
                )
            }
            PlayerBackground.Blur -> {
                val blurKey by remember(graph) { graph.settings.flow(AppSettings.playerBlur) }.collectAsStateWithLifecycle()
                val blur = PlayerBlur.of(blurKey)
                val cover by rememberTinyCover(graph)
                cover?.let {
                    // A tiny decode stretched with smooth filtering is the blur where Modifier.blur does nothing (Android < 12).
                    Image(
                        it,
                        null,
                        Modifier.matchParentSize().blur(blur.radius.dp),
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                    )
                }
                Box(Modifier.matchParentSize().background(DesignColors.Surface.copy(alpha = blur.scrim)))
            }
        }
        content()
    }
}

@Composable
private fun rememberTinyCover(graph: AppGraph) = produceState<ImageBitmap?>(null, graph) {
    val loader = graph.imageLoader ?: return@produceState
    graph.player.queue.map { it.currentItem?.displayThumbnailUrl }.distinctUntilChanged().collectLatest { url ->
        val request = url?.let { ImageRequest.of(it, TINY_COVER_PX, TINY_COVER_PX) }
        value = request?.let { loader.loadOrNull(it) }
        if (request != null && value == null) value = loader.loadRetryingOrNull(request)
    }
}

/** Now Playing's look: its background and its seek bar. */
@Composable
internal fun PlayerLookRows(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val background = rememberPlayerBackground(graph)
    val seek by remember(graph) { graph.settings.flow(AppSettings.playerSeekStyle) }.collectAsStateWithLifecycle()
    ChoiceRow(Res.string.settings_player_background, background, PlayerBackground.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.playerBackground, it.key) }
    }
    if (background == PlayerBackground.Blur) {
        val blur by remember(graph) { graph.settings.flow(AppSettings.playerBlur) }.collectAsStateWithLifecycle()
        ChoiceRow(Res.string.settings_player_blur, PlayerBlur.of(blur), PlayerBlur.entries, { stringResource(it.label) }) {
            scope.launch { graph.settings.put(AppSettings.playerBlur, it.key) }
        }
    }
    ChoiceRow(Res.string.settings_player_seek, SeekStyle.of(seek), SeekStyle.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.playerSeekStyle, it.key) }
    }
    if (SeekStyle.of(seek) == SeekStyle.Bars && graph.core.features.get<io.sonora.core.spi.WaveformFeature>() != null) {
        ToggleRow(graph, AppSettings.waveformStreamed, Res.string.settings_waveform_streamed, Res.string.settings_waveform_streamed_hint)
        val streamed by remember(graph) { graph.settings.flow(AppSettings.waveformStreamed) }.collectAsStateWithLifecycle()
        if (streamed) {
            ToggleRow(graph, AppSettings.waveformWifiOnly, Res.string.settings_waveform_wifi_only, Res.string.settings_waveform_wifi_only_hint)
        }
    }
    ToggleRow(graph, AppSettings.playerLyricLine, Res.string.settings_player_lyric_line, Res.string.settings_player_lyric_line_hint)
    ToggleRow(graph, AppSettings.playerBars, Res.string.settings_player_bars, Res.string.settings_player_bars_hint)
    var editingActions by remember { mutableStateOf(false) }
    SettingsLinkRow(Res.string.settings_player_actions, Res.string.settings_player_actions_hint) { editingActions = true }
    if (editingActions) {
        io.sonora.ui.nowplaying.PlayerActionsSheet(graph) { editingActions = false }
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
private const val TINY_COVER_PX = 32
