package io.ymusic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.CoverTheme
import io.sonora.ui.nowplaying.DurationLabel
import io.sonora.ui.nowplaying.MediaLtr
import io.sonora.ui.nowplaying.MiniArtTile
import io.sonora.ui.nowplaying.PlayerActionSheets
import io.sonora.ui.nowplaying.PlayerMoreMenu
import io.sonora.ui.nowplaying.PlayerSleepTimerButton
import io.sonora.ui.nowplaying.SeekSlider
import io.sonora.ui.nowplaying.VolumeControl
import io.sonora.ui.nowplaying.coverBrush
import io.sonora.ui.nowplaying.overflow
import io.sonora.ui.nowplaying.rememberPlayerActionModel
import io.sonora.ui.nowplaying.showsVideoIn
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_more
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.cd_shuffle
import org.jetbrains.compose.resources.stringResource

private val BarInfoMinWidth = 300.dp

/** Share of the bar the track info takes once that beats [BarInfoMinWidth]. */
private const val BAR_INFO_SHARE = 0.3f
private val BarSeekMaxWidth = 560.dp

/** Below this the side controls drop out; Now Playing still has them. */
private val BarSideMinWidth = 900.dp
private val BarSmallIcon = 20.dp
private val BarSmallHit = 36.dp
private val BarArtShape = RoundedCornerShape(14.dp)
private val BarShape = RoundedCornerShape(28.dp)

/**
 * The desktop mini player: a rounded card in the cover's colors, under the rail and the content. What is playing on
 * the left (opens Now Playing), transport and seek in the middle, the side panel's switches · volume · ⋮ on the right.
 *
 * [surface] is the shared video container: the art tile keeps it mounted so playback goes on, under the cover.
 */
@Composable
internal fun DesktopPlayerBar(
    coordinator: PlaybackCoordinator,
    surface: (@Composable (Modifier) -> Unit)?,
    background: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val item = queue.currentItem ?: return
    val expand by rememberUpdatedState(onExpand)
    Box(modifier.fillMaxWidth().background(background).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
        CoverTheme(coordinator.graph) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().clip(BarShape).background(coverBrush())
                    // A tap the controls leave unconsumed; not clickable(), which would merge the controls into one a11y node.
                    .pointerInput(Unit) { detectTapGestures { expand() } },
            ) {
                val side = maxWidth >= BarSideMinWidth
                val infoWidth = maxOf(BarInfoMinWidth, maxWidth * BAR_INFO_SHARE)
                // The window is this card and its margins.
                val panel = maxWidth + 24.dp >= SidePanelFrom
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarNowPlaying(coordinator, item, surface, onExpand, Modifier.width(infoWidth))
                    BarTransport(coordinator, Modifier.weight(1f))
                    BarSideControls(coordinator, side, panel)
                }
            }
        }
    }
}

@Composable
private fun BarNowPlaying(
    coordinator: PlaybackCoordinator,
    item: PlayableItem,
    surface: (@Composable (Modifier) -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier,
) {
    val status by coordinator.player.status.collectAsStateWithLifecycle()
    Row(
        modifier.clip(BarArtShape).clickable(onClick = onExpand),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniArtTile(
            coordinator,
            item,
            surface,
            onExpand,
            Modifier.height(64.dp)
                .aspectRatio(if (showsVideoIn(coordinator, surface)) 16f / 9f else 1f)
                .clip(BarArtShape),
        )
        Column(Modifier.weight(1f)) {
            GoToTitle(
                coordinator,
                item,
                status,
                TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            )
            GoToArtistLine(coordinator, item, status, TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
        }
        io.ymusic.ui.server.FavoriteButton(coordinator, iconSize = BarSmallIcon, hitSize = BarSmallHit)
    }
}

/** shuffle · prev · [play circle] · next · repeat over the seek bar with its times. */
@Composable
internal fun BarTransport(coordinator: PlaybackCoordinator, modifier: Modifier) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MediaLtr {
            Row(horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8), verticalAlignment = Alignment.CenterVertically) {
                ToggleActionIcon(
                    Symbols.Default.Shuffle,
                    stringResource(Res.string.cd_shuffle),
                    checked = queue.shuffle,
                    iconSize = BarSmallIcon,
                    hitSize = BarSmallHit,
                    tint = (if (queue.shuffle) DesignColors.Accent else DesignColors.InkMuted),
                    onCheckedChange = { player.setShuffle(it) },
                )
                ActionIcon(
                    Symbols.Default.SkipPrevious,
                    stringResource(Res.string.cd_previous),
                    tint = DesignColors.InkMuted,
                    onClick = { player.skipPrev() },
                )
                PlayPausePill(player, Modifier.size(60.dp, 44.dp))
                ActionIcon(
                    Symbols.Default.SkipNext,
                    stringResource(Res.string.cd_next),
                    tint = DesignColors.InkMuted,
                    onClick = { player.skipNext() },
                )
                val loopMode = queue.loopMode
                ActionIcon(
                    if (loopMode == LoopMode.One) Symbols.Default.RepeatOne else Symbols.Default.Repeat,
                    stringResource(loopMode.label()),
                    iconSize = BarSmallIcon,
                    hitSize = BarSmallHit,
                    tint = (if (loopMode != LoopMode.None) DesignColors.Accent else DesignColors.InkMuted),
                    onClick = { player.setLoopMode(loopMode.cycled()) },
                )
            }
        }
        PlayerSeekRow(player, Modifier.widthIn(max = BarSeekMaxWidth))
    }
}

/** The seek bar between its two times, on one line. */
@Composable
internal fun PlayerSeekRow(player: Player, modifier: Modifier = Modifier) {
    val progress by player.progress.collectAsStateWithLifecycle()
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    MediaLtr {
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val timeStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkSecondary)
            val shown = scrubMs?.let { progress.copy(positionMs = it) } ?: progress
            Text(shown.progressLabel.orEmpty(), style = timeStyle, modifier = Modifier.a11ySilent())
            Box(Modifier.weight(1f)) {
                SeekSlider(player, progress, trackColor = DesignColors.OutlineSoft, onScrubMs = { scrubMs = it }, expressive = true)
            }
            DurationLabel(player, progress, timeStyle)
        }
    }
}

/** Play and pause: round while paused, a rounded rectangle while playing. */
@Composable
internal fun PlayPausePill(player: Player, modifier: Modifier = Modifier) {
    val status by player.status.collectAsStateWithLifecycle()
    val pause = status.showsPause()
    val corner by animateFloatAsState(if (pause) 34f else 50f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "barPlayShape")
    FilledIconButton(
        onClick = { player.togglePlay() },
        shape = RoundedCornerShape(CornerSize(corner)),
        modifier = modifier.a11yActionLabel(stringResource(if (pause) Res.string.cd_pause else Res.string.cd_play)),
    ) {
        Icon(if (pause) Symbols.Default.Pause else Symbols.Default.PlayArrow, null, Modifier.size(26.dp))
    }
}

/** queue · lyrics, the volume, and ⋮ with every other action; what is timing or casting right now stays in sight. */
@Composable
private fun BarSideControls(coordinator: PlaybackCoordinator, side: Boolean, panel: Boolean) {
    val actions = rememberPlayerActionModel(coordinator, onQueue = null)
    val moreOpen = remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8), verticalAlignment = Alignment.CenterVertically) {
        if (side) {
            if (actions.sleepArmed) PlayerSleepTimerButton(coordinator, iconSize = BarSmallIcon, hitSize = BarSmallHit)
            if (actions.casting) DevicesButton(coordinator, iconSize = BarSmallIcon, hitSize = BarSmallHit)
            if (panel) SidePanelToggles(coordinator.graph)
            VolumeControl(coordinator.player)
        }
        ActionIcon(Symbols.Default.MoreVert, stringResource(Res.string.cd_more), hitSize = BarSmallHit) { moreOpen.value = true }
    }
    PlayerMoreMenu(coordinator, actions.overflow(if (panel) setOf(PlayerAction.Lyrics) else emptySet()), moreOpen, trigger = false)
    PlayerActionSheets(coordinator, actions)
}
