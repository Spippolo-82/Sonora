package io.sonora.ui.nowplaying

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.player.Progress
import io.ymusic.ui.AudioOnlyCover
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.QuickControlsSheet
import io.ymusic.ui.SwipeDownDismissBox
import io.ymusic.ui.VideoHole
import io.ymusic.ui.a11yActionLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.artistText
import io.ymusic.ui.desktopLayoutHole
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.platformUsesTouch
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.queue_closed
import io.ymusic.ui.resources.quick_controls
import io.ymusic.ui.showsAudioOnly
import io.ymusic.ui.showsPause
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MiniPlayerCard(
    coordinator: PlaybackCoordinator,
    surface: (@Composable (Modifier) -> Unit)? = null,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by coordinator.player.status.collectAsStateWithLifecycle()
    val progress by coordinator.player.progress.collectAsStateWithLifecycle()
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val item = queue.currentItem ?: return
    val showUndo = LocalUndoSnackbar.current
    val queueClosed = stringResource(Res.string.queue_closed)
    var quickOpen by remember { mutableStateOf(false) }
    if (quickOpen) QuickControlsSheet(coordinator) { quickOpen = false }
    val haptic = LocalHapticFeedback.current
    val quickLabel = stringResource(Res.string.quick_controls)

    val density = LocalDensity.current
    var colH by remember { mutableIntStateOf(0) }
    val tileH = with(density) { if (colH > 0) colH.toDp() else 48.dp }
    SwipeDownDismissBox(
        onDismiss = {
            val undo = coordinator.clearQueueUndoable()
            showUndo(queueClosed, undo)
        },
        modifier = modifier.fillMaxWidth(),
        commitFractionOfHeight = 1f / 3f,
        enabled = platformUsesTouch && !desktopLayoutHole,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .shadow(6.dp, MiniPlayerShape)
                .clip(MiniPlayerShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .combinedClickable(
                    onLongClickLabel = quickLabel,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        quickOpen = true
                    },
                    onClick = onExpand,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniArtTile(coordinator, item, surface, onExpand, Modifier.height(tileH).aspectRatio(16f / 9f))
            Column(
                Modifier.weight(1f)
                    .onSizeChanged { colH = it.height },
            ) {
                MiniProgress({ progress }, Modifier.fillMaxWidth().height(4.dp))
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.displayTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        artistText(item, status)?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val corner by animateFloatAsState(
                        if (status.showsPause()) 30f else 50f,
                        MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "miniPlayShape",
                    )
                    FilledIconButton(
                        onClick = { coordinator.player.togglePlay() },
                        shape = RoundedCornerShape(CornerSize(corner)),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.a11yActionLabel(
                            stringResource(if (status.showsPause()) Res.string.cd_pause else Res.string.cd_play),
                        ),
                    ) {
                        Icon(if (status.showsPause()) Symbols.Default.Pause else Symbols.Default.PlayArrow, null)
                    }
                    IconButton(
                        onClick = { coordinator.player.skipNext() },
                        modifier = Modifier.a11yActionLabel(stringResource(Res.string.cd_next)),
                    ) {
                        Icon(Symbols.Default.SkipNext, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private val MiniPlayerShape = RoundedCornerShape(16.dp)

/** The mini player's picture: the shared video [surface] while one is passed, else the cover. */
@Composable
internal fun showsVideoIn(coordinator: PlaybackCoordinator, surface: (@Composable (Modifier) -> Unit)?): Boolean =
    surface != null && !showsAudioOnly(coordinator.player)

@Composable
internal fun MiniArtTile(
    coordinator: PlaybackCoordinator,
    item: PlayableItem,
    surface: (@Composable (Modifier) -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status by coordinator.player.status.collectAsStateWithLifecycle()
    val audioOnly = showsAudioOnly(coordinator.player)
    // Black only behind a video, which letterboxes; a cover fills the tile itself.
    val video = surface != null && !audioOnly
    Box(
        modifier.then(if (desktopLayoutHole || !video) Modifier else Modifier.background(Color.Black)),
        contentAlignment = Alignment.Center,
    ) {
        if (surface != null) {
            VideoHole(coordinator.player, surface, Modifier.fillMaxSize())
        }
        if (audioOnly || surface == null) {
            AudioOnlyCover(item.displayThumbnailUrl, Modifier.fillMaxSize())
        }
        BufferingIndicator(status, size = 22.dp)
        Box(
            Modifier.matchParentSize()
                .focusProperties { canFocus = false }
                .a11ySilent()
                .clickable(onClick = onExpand),
        )
    }
}

@Composable
internal fun MiniProgress(progress: () -> Progress, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = {
            val current = progress()
            if (current.durationMs > 0) current.positionMs.toFloat() / current.durationMs else 0f
        },
        modifier = modifier.a11ySilent(),
        color = MaterialTheme.colorScheme.primary,
        trackColor = Color.Transparent,
        strokeCap = StrokeCap.Butt,
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}
