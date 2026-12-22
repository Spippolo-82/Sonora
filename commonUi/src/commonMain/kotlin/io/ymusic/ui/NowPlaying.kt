package io.ymusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.FocusCatcher
import io.sonora.ui.nowplaying.LandscapeNowPlaying
import io.sonora.ui.nowplaying.LocalOpenChannel
import io.sonora.ui.nowplaying.LocalOpenLogin
import io.sonora.ui.nowplaying.MiniPlayerCard
import io.sonora.ui.nowplaying.NowPlayingPage
import io.sonora.ui.nowplaying.NowPlayingStateHolder
import io.sonora.ui.nowplaying.OVERLAY_HIDE_DELAY_MS
import io.sonora.ui.nowplaying.SideBySideMinWidth
import io.sonora.ui.nowplaying.VideoOnlyNowPlaying
import io.sonora.ui.nowplaying.WideNowPlayingPage
import io.sonora.ui.nowplaying.playerErrorText
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.isEnded
import io.ymusic.player.isPlaying
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_repeat_all
import io.ymusic.ui.resources.cd_repeat_off
import io.ymusic.ui.resources.cd_repeat_one
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource

internal fun formatMillis(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
    } else {
        "$m:${s.toString().padStart(2, '0')}"
    }
}

/**
 * The docked mini-player (design/final/library.html `.mini`): tap to expand to Now Playing.
 *
 * [surface] is the shared video container, kept mounted under the cover so playback goes on while Now Playing is
 * closed.
 */
@Composable
fun MiniPlayer(
    coordinator: PlaybackCoordinator,
    surface: (@Composable (Modifier) -> Unit)? = null,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) = MiniPlayerCard(coordinator, surface, onExpand, modifier)

/**
 * Full Now Playing (design/final/now-playing.html). Layout follows the window's shape:
 * portrait/tablet = the top-bar · video · meta · seek · transport · queue column; landscape
 * (width > height, from [SideBySideMinWidth]) = the split — video fills the left with the controls
 * overlaid on it, and a fixed right pane carries the top bar and the queue; its queue toggle leaves the
 * video alone, edge to edge. Full screen hides the system bars and keeps the landscape layout; in
 * portrait it is the video alone, without the queue toggle.
 */
@Composable
fun NowPlayingScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onClose: () -> Unit,
    onPeek: (Float) -> Unit = {},
    onOpenChannel: (url: String, title: String) -> Unit = { _, _ -> },
    onLogin: () -> Unit = {},
) {
    var fullscreen by remember { mutableStateOf(graph.pip.fullscreenRequested.value) }
    val fullscreenRequested by graph.pip.fullscreenRequested.collectAsStateWithLifecycle()
    LaunchedEffect(fullscreenRequested) {
        if (!fullscreenRequested) return@LaunchedEffect
        fullscreen = true
        graph.pip.fullscreenRequested.value = false
    }
    var queueShown by graph.nowPlayingQueueShown
    if (fullscreen) {
        SyncImmersiveSystemBars(immersive = true)
        SyncSensorRotation(graph.videoRotation.value)
    }
    DisposableEffect(fullscreen) {
        graph.pip.videoFullscreen.value = fullscreen
        onDispose {
            graph.pip.videoFullscreen.value = false
            graph.videoFillScreen.value = false
        }
    }
    val holderScope = rememberCoroutineScope()
    val holder = remember(graph, coordinator, holderScope) {
        NowPlayingStateHolder(coordinator.player, graph.settings, graph.core.uiExtensions, holderScope)
    }
    val ui by holder.state.collectAsStateWithLifecycle()
    val showsPause = ui.showsPause
    val audioOnly = showsAudioOnly(coordinator.player)
    KeepScreenOn(ui.status.state.isPlaying() && !ui.status.state.isEnded() && !audioOnly)
    val armed = VideoOverlayNative.armed
    val overlayVisible = VideoOverlayNative.visible
    val showGen = VideoOverlayNative.showGen
    val scrubbing = VideoOverlayNative.scrubbing
    val menusOpen = VideoOverlayNative.menusOpen
    LaunchedEffect(showsPause, armed, overlayVisible, showGen, scrubbing, menusOpen) {
        if (armed && overlayVisible && showsPause && !scrubbing && menusOpen == 0) {
            delay(OVERLAY_HIDE_DELAY_MS)
            VideoOverlayNative.visible = false
        }
    }
    DisposableEffect(Unit) {
        onDispose { VideoOverlayNative.armed = false }
    }
    val shell = @Composable {
        BoxWithConstraints {
            val wide = maxWidth > maxHeight
            val landscape = wide && maxWidth >= SideBySideMinWidth
            val toggleFullscreen = { fullscreen = !fullscreen }
            val toggleQueue = { queueShown = !queueShown }
            val belowStatusBar = if (fullscreen) Modifier else Modifier.statusBarsPadding()
            when {
                desktopLayoutHole && landscape && !fullscreen && maxHeight >= WidePageMinHeight ->
                    WideNowPlayingPage(graph, coordinator, holder, onClose, onFullscreen = { fullscreen = true })
                landscape && queueShown && !fullscreen -> Box(belowStatusBar) {
                    LandscapeNowPlaying(
                        graph,
                        coordinator,
                        holder,
                        onClose,
                        fullscreen = fullscreen,
                        onToggleFullscreen = toggleFullscreen,
                        onHideQueue = toggleQueue,
                    )
                }
                landscape || fullscreen -> Box(belowStatusBar) {
                    VideoOnlyNowPlaying(
                        graph,
                        coordinator,
                        holder,
                        fullscreen = fullscreen,
                        onToggleFullscreen = toggleFullscreen,
                        onShowQueue = if (landscape) toggleQueue else null,
                        onClose = if (fullscreen) null else onClose,
                    )
                }
                else -> NowPlayingPage(graph, coordinator, holder, onClose, onFullscreen = { fullscreen = true })
            }
        }
    }
    SwipeDownDismissBox(
        onDismiss = onClose,
        modifier = Modifier.fillMaxSize(),
        onPeek = onPeek,
        enabled = platformUsesTouch && !desktopLayoutHole,
    ) {
        // No full-screen fill: the video hole is opaque (TextureView) and the chrome paints
        // Surface itself. A wrapping Surface under the picture is 1× overdraw on every pixel.
        CompositionLocalProvider(LocalOpenChannel provides onOpenChannel, LocalOpenLogin provides onLogin) {
            // A key press brings back auto-hidden video controls, so Tab can reach them again.
            Box(
                Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && VideoOverlayNative.armed) VideoOverlayNative.show()
                    false
                },
            ) {
                if (platformUsesTouch) shell() else FocusCatcher { shell() }
            }
        }
    }
}

/** Below this the wide page's controls would not fit under its cover. */
private val WidePageMinHeight = 440.dp

/** The item's artist, or for a YouTube video queued without one, the channel its player response names. */
internal fun artistText(current: PlayableItem?, status: PlaybackStatus): String? =
    current?.displaySubtitle ?: currentDetails(current as? PlayableItem.YtMedia, status)?.channelTitle

private fun currentDetails(video: PlayableItem.YtMedia?, status: PlaybackStatus) =
    status.details?.takeIf { video != null && it.videoId == video.videoId }

internal fun LoopMode.label(): StringResource = when (this) {
    LoopMode.None -> Res.string.cd_repeat_off
    LoopMode.All -> Res.string.cd_repeat_all
    LoopMode.One -> Res.string.cd_repeat_one
}

internal fun LoopMode.cycled(): LoopMode = when (this) {
    LoopMode.None -> LoopMode.All
    LoopMode.All -> LoopMode.One
    LoopMode.One -> LoopMode.None
}

/** The play button shows Pause while playback is wanted, but not once the track has ended. */
fun PlaybackStatus.showsPause(): Boolean = playWhenReady && !state.isEnded()

/** [playerErrorText] resolved off composition, for surfaces outside the app UI (Android Auto). */
suspend fun playerErrorMessage(error: io.ymusic.player.PlayerError): String = playerErrorText(error).load()
