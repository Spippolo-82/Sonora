package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerBackdrop
import io.ymusic.ui.PlayerSurfaceHole
import io.ymusic.ui.VideoOverlayNative

/** Landscape split (mockup `.ls`): video left with overlaid controls; the queue pane on the right,
 *  [queuePaneWidth] wide. */
@Composable
internal fun LandscapeNowPlaying(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    onClose: () -> Unit,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onHideQueue: () -> Unit,
) {
    val player = coordinator.player
    val ui by holder.state.collectAsStateWithLifecycle()
    val status = ui.status
    val progress by holder.progress.collectAsStateWithLifecycle()
    val queue = ui.queue
    val current = ui.current
    SideEffect { VideoOverlayNative.armed = true }
    LaunchedEffect(Unit) { VideoOverlayNative.show() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val paneWidth = queuePaneWidth(maxWidth)
        val largeRows = paneWidth >= QueueLargeRowsFrom
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                PlayerSurfaceHole(
                    player,
                    graph.playerSurface,
                    current?.displayThumbnailUrl,
                    Modifier.fillMaxSize(),
                    settings = graph.settings,
                )
                VideoOverlayHost(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    BufferingIndicator(status)
                    AutoHidingOverlay {
                        VideoOverlayControls(
                            coordinator, holder, status, { progress }, current,
                            onToggleFullscreen = onToggleFullscreen,
                            fullscreen = fullscreen,
                            onHideQueue = onHideQueue,
                        )
                    }
                    status.error?.let { PlaybackErrorText(graph, it, VideoOverlayNative.showing) }
                    PlayerCaptionOverlay(graph, player, VideoOverlayNative.showing)
                }
            }
            VerticalDivider(color = DesignColors.Divider)
            PlayerBackdrop(graph, Modifier.width(paneWidth).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
                    PlayerTopBar(coordinator, onClose, background = Color.Transparent)
                    QueuePane(coordinator, largeRows, focusCurrent = true)
                    PlayerActionRow(coordinator, favorite = true, onQueue = null)
                }
            }
        }
    }
}

private val QueuePaneMinWidth = 320.dp

/** The landscape queue pane: 30% of the window, kept between 320dp (phones) and 480dp (desktops). */
private fun queuePaneWidth(windowWidth: Dp): Dp = (windowWidth * 0.3f).coerceIn(QueuePaneMinWidth, 480.dp)

/** Below this the queue pane would out-size the video, as on a phone's split-screen half, so video and
 *  queue stack. A full-screen 360×640dp phone in landscape still fits side by side. */
internal val SideBySideMinWidth = QueuePaneMinWidth * 2

/** Most of a wider-than-tall window's height the stacked video may take, so the list below stays usable. */
internal const val WideStackedVideoShare = 0.6f

/** Pane width from which queue rows take the larger thumb and text. */
private val QueueLargeRowsFrom = 380.dp
