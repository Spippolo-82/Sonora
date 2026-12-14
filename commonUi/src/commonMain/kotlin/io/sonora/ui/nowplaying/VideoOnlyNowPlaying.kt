package io.sonora.ui.nowplaying

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.Progress
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.NowPlayingToggleIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerSurfaceHole
import io.ymusic.ui.VideoOverlayNative
import io.ymusic.ui.VideoRotation
import io.ymusic.ui.fullscreenSidePadding
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_fill_video
import io.ymusic.ui.resources.cd_fit_video
import io.ymusic.ui.rotationLockSupported
import io.ymusic.ui.showsAudioOnly
import org.jetbrains.compose.resources.stringResource

/**
 * The video alone, edge to edge, with the auto-hiding overlay: landscape with the queue hidden, and full screen in
 * portrait. [onShowQueue] null leaves out the queue toggle, [onClose] null the close button.
 */
@Composable
internal fun VideoOnlyNowPlaying(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onShowQueue: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val player = coordinator.player
    val ui by holder.state.collectAsStateWithLifecycle()
    val status = ui.status
    val progress by holder.progress.collectAsStateWithLifecycle()
    val queue = ui.queue
    val current = ui.current

    SideEffect { VideoOverlayNative.armed = true }
    LaunchedEffect(Unit) { VideoOverlayNative.show() }
    DisposableEffect(Unit) {
        onDispose { graph.videoFillScreen.value = false }
    }
    val rotation by graph.videoRotation
    val fillScreen by graph.videoFillScreen
    var controlsStrip by remember { mutableStateOf<Dp?>(null) }
    Box(Modifier.fillMaxSize()) {
        PlayerSurfaceHole(
            player,
            graph.playerSurface,
            current?.displayThumbnailUrl,
            Modifier.fillMaxSize(),
            fill = fillScreen,
            settings = graph.settings,
        )
        VideoOverlayHost(
            Modifier.fillMaxSize().then(if (fullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars)),
        ) {
            BufferingIndicator(status)
            AutoHidingOverlay {
                VideoOnlyControls(
                    coordinator, holder, status, { progress }, current,
                    fullscreen = fullscreen,
                    fillScreen = fillScreen,
                    onToggleFill = { graph.videoFillScreen.value = !graph.videoFillScreen.value },
                    rotation = rotation,
                    onSelectRotation = if (fullscreen && rotationLockSupported) {
                        { graph.videoRotation.value = it }
                    } else {
                        null
                    },
                    onToggleFullscreen = onToggleFullscreen,
                    onShowQueue = onShowQueue,
                    onClose = onClose,
                    onStripHeight = { controlsStrip = it },
                )
            }
            status.error?.let { PlaybackErrorText(graph, it, VideoOverlayNative.showing, controlsStrip) }
            PlayerCaptionOverlay(graph, graph.player, VideoOverlayNative.showing, fill = fillScreen, controlsStrip = controlsStrip)
        }
    }
}

/**
 * The video-only controls: the shared chrome over three bottom rows — time with the picture controls, the
 * full-width seek bar, then the player actions, scrolling sideways when a narrow screen can't fit them.
 * [onStripHeight] reports how far the rows reach up from the bottom edge, for captions and errors.
 */
@Composable
private fun BoxScope.VideoOnlyControls(
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    status: PlaybackStatus,
    progress: () -> Progress,
    current: PlayableItem?,
    fullscreen: Boolean,
    fillScreen: Boolean,
    onToggleFill: () -> Unit,
    rotation: VideoRotation,
    onSelectRotation: ((VideoRotation) -> Unit)?,
    onToggleFullscreen: () -> Unit,
    onShowQueue: (() -> Unit)?,
    onClose: (() -> Unit)?,
    onStripHeight: (Dp) -> Unit,
) {
    val player = coordinator.player
    val scale = LocalVideoOverlayScale.current
    val iconSize = 24.dp * scale
    val hitSize = 40.dp * scale
    val density = LocalDensity.current
    VideoOverlayChrome(coordinator, holder, status, current, isFullscreen = fullscreen, onClose = onClose)

    var scrubMs by remember { mutableStateOf<Long?>(null) }
    Column(
        Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .onSizeChanged { onStripHeight(with(density) { it.height.toDp() }) }
            .fullscreenSidePadding()
            .padding(start = DesignSpacing.Space8 * scale, end = DesignSpacing.Space8 * scale, bottom = DesignSpacing.Space8),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OverlayTimeLabel(player, progress, { scrubMs }, Modifier.weight(1f).padding(start = DesignSpacing.Space8 * scale))
            qualityChoices(player)?.let { choices ->
                QualityChip(
                    choices.label,
                    choices.options,
                    choices.selectedId,
                    ink = OverlayInk,
                    outline = OverlayInk.copy(alpha = 0.6f),
                    scale = scale,
                ) { player.selectVideoQuality(it) }
                Spacer(Modifier.width(DesignSpacing.Space4 * scale))
            }
            CaptionToggle(player, coordinator.graph.settings, offTint = OverlayInk, iconSize = iconSize, hitSize = hitSize)
            if (onSelectRotation != null) RotationMenuButton(rotation, onSelectRotation, iconSize, hitSize)
            if (onShowQueue != null) QueueToggle(shown = false, iconSize, hitSize, onShowQueue)
            if (!showsAudioOnly(player)) {
                ActionIcon(
                    if (fillScreen) Symbols.Default.FitScreen else Symbols.Default.CropFree,
                    stringResource(if (fillScreen) Res.string.cd_fit_video else Res.string.cd_fill_video),
                    iconSize = iconSize,
                    hitSize = hitSize,
                    tint = OverlayInk,
                    onClick = onToggleFill,
                )
            }
            FullscreenToggle(fullscreen, iconSize, hitSize, onToggleFullscreen)
        }
        OverlaySeekSlider(
            player,
            progress,
            onScrubMs = { scrubMs = it },
            modifier = Modifier.padding(horizontal = DesignSpacing.Space8 * scale),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VideoDetailsAction(coordinator, current, OverlayInk, iconSize, hitSize)
            SpeedAction(player, OverlayInk, iconSize, hitSize, scale)
            EqualizerAction(coordinator, OverlayInk, iconSize, hitSize)
            NowPlayingToggleIcons(coordinator.graph, offTint = OverlayInk, iconSize = iconSize, hitSize = hitSize)
            DownloadAction(coordinator, tint = OverlayInk, iconSize = iconSize, hitSize = hitSize)
            PlayerSleepTimerButton(coordinator, offTint = OverlayInk, iconSize = iconSize, hitSize = hitSize)
            ShareAction(current, OverlayInk, iconSize, hitSize)
        }
    }
}
