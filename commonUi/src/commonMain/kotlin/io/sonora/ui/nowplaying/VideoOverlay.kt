package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.Progress
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.GoToArtistLine
import io.ymusic.ui.GoToTitle
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.VideoOverlayNative
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.keepBelowStatusBar
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.showsPause
import org.jetbrains.compose.resources.stringResource

/**
 * Hosts video-overlay [content] with player-style auto-hide: it fades out after a few seconds of
 * playback, and a tap/click on the video toggles it. Dragging the seek bar or keyboard focus inside
 * holds it visible. While paused nothing auto-hides.
 */
@Composable
internal fun BoxScope.AutoHidingOverlay(
    content: @Composable BoxScope.() -> Unit,
) {
    val armed = VideoOverlayNative.armed
    val visible = VideoOverlayNative.visible
    val show = armed && visible
    if (armed) {
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    detectTapGestures { VideoOverlayNative.poke() }
                },
        )
    }
    // Focus inside does not hold the controls: every key restarts the hide timer, and once they hide the
    // FocusCatcher keeps focus in Now Playing until the next key brings them back.
    if (show) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}

internal const val OVERLAY_HIDE_DELAY_MS = 3_000L

private fun PlaybackStatus.isBufferingOrLoading(): Boolean = when (val s = state) {
    is PlaybackState.Prepared -> s.buffering
    is PlaybackState.Uninitialized -> s.isInitializing
    PlaybackState.Idle -> playWhenReady
    is PlaybackState.Error -> false
}

/** Stays on the video while overlay chrome auto-hides; transport play/pause stays tappable. */
@Composable
internal fun BoxScope.BufferingIndicator(
    status: PlaybackStatus,
    size: Dp = 72.dp,
    strokeWidth: Dp = 3.dp,
) {
    if (!status.isBufferingOrLoading()) return
    CircularProgressIndicator(
        Modifier.align(Alignment.Center).size(size),
        color = Color.White,
        strokeWidth = strokeWidth,
    )
}

/**
 * The controls drawn over the video: landscape beside the queue, portrait once the inline controls scroll away or
 * can't fit. [onHideQueue] adds the queue toggle, shown on.
 */
@Composable
internal fun BoxScope.VideoOverlayControls(
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    status: PlaybackStatus,
    progress: () -> Progress,
    current: PlayableItem?,
    onToggleFullscreen: () -> Unit,
    fullscreen: Boolean = false,
    onHideQueue: (() -> Unit)? = null,
) {
    val player = coordinator.player
    val scale = LocalVideoOverlayScale.current
    val iconSize = 24.dp * scale
    val hitSize = 40.dp * scale
    VideoOverlayChrome(coordinator, holder, status, current, isFullscreen = fullscreen)

    var scrubMs by remember { mutableStateOf<Long?>(null) }
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 11.dp * scale, end = 11.dp * scale, bottom = 8.dp * scale),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayTimeLabel(player, progress, { scrubMs })
            Box(Modifier.weight(1f))
            CaptionToggle(player, coordinator.graph.settings, offTint = OverlayInk, iconSize = iconSize, hitSize = hitSize)
            if (onHideQueue != null) QueueToggle(shown = true, iconSize, hitSize, onHideQueue)
            FullscreenToggle(fullscreen, iconSize, hitSize, onToggleFullscreen)
        }
        OverlaySeekSlider(player, progress, onScrubMs = { scrubMs = it })
    }
}

/** Scrim, title and artist, and the transport: what every video overlay layout shares. [onClose] puts a close
 *  button before the title, for a layout without the top bar. */
@Composable
internal fun BoxScope.VideoOverlayChrome(
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    status: PlaybackStatus,
    current: PlayableItem?,
    isFullscreen: Boolean,
    onClose: (() -> Unit)? = null,
) {
    val scale = LocalVideoOverlayScale.current
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.24f)))

    Row(
        Modifier.align(Alignment.TopStart)
            .then(if (isFullscreen) Modifier.keepBelowStatusBar() else Modifier)
            .padding(start = if (onClose != null) 4.dp * scale else 16.dp * scale, end = 16.dp * scale, top = 11.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onClose != null) {
            ActionIcon(
                Symbols.Default.KeyboardArrowDown,
                stringResource(Res.string.cd_close),
                iconSize = 24.dp * scale,
                hitSize = 40.dp * scale,
                tint = Color.White,
                onClick = onClose,
            )
        }
        Column {
            GoToTitle(
                coordinator,
                current,
                status,
                TextStyle(fontSize = 13.5.sp * scale, fontWeight = FontWeight.Bold, color = Color.White),
            )
            GoToArtistLine(
                coordinator,
                current,
                status,
                TextStyle(fontSize = 11.sp * scale, color = Color(0xFFDADADA)),
                Modifier.padding(top = 3.dp * scale),
            )
        }
    }

    Box(Modifier.align(Alignment.Center)) {
        TransportRow(
            holder,
            status.showsPause(),
            iconTint = Color.White,
            playBackground = Color.Black.copy(alpha = 0.42f),
            playForeground = Color.White,
            skipContainer = null,
            playSize = 58.dp * scale,
            scale = scale,
        )
    }
}

/** Height of the inline video controls' bottom strip at 1× overlay scale; captions and errors stay above it while it shows.
 *  Full screen measures its own taller strip instead. */
internal val VideoControlsStrip = 72.dp

/** How much the video overlay chrome scales: 1× up to a 400dp short side, growing with the video area to 1.3×. */
internal val LocalVideoOverlayScale = compositionLocalOf { 1f }

/** The box over the video picture: sets [LocalVideoOverlayScale] from its own size for the overlay, captions and errors. */
@Composable
internal fun VideoOverlayHost(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val scale = (minOf(maxWidth, maxHeight) / 400.dp).coerceIn(1f, 1.3f)
        CompositionLocalProvider(LocalVideoOverlayScale provides scale) { content() }
    }
}
