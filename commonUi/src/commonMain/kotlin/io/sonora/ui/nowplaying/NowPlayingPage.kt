package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AnimatedHeart
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.GoToArtistLine
import io.ymusic.ui.GoToTitle
import io.ymusic.ui.HoldRatingStar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.PlayerBackdrop
import io.ymusic.ui.PlayerBars
import io.ymusic.ui.PlayerSurfaceHole
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.desktopLayoutHole
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.showsAudioOnly

/**
 * Now Playing on a phone: the cover (a video in its place), the title with its heart, the facts pill, the seek bar,
 * the transport, then the output device and the user's buttons, the last of which opens the queue in a sheet.
 */
@Composable
internal fun NowPlayingPage(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    onClose: () -> Unit,
    onFullscreen: () -> Unit,
) {
    val player = coordinator.player
    val ui by holder.state.collectAsStateWithLifecycle()
    val progress = holder.progress.collectAsStateWithLifecycle()
    val current = ui.current
    val status = ui.status
    val video = current is PlayableItem.YtMedia && !showsAudioOnly(player)
    var queueOpen by remember { mutableStateOf(false) }
    val actions = rememberPlayerActionModel(coordinator, onQueue = { queueOpen = true })
    val moreOpen = remember { mutableStateOf(false) }

    PlayerBackdrop(graph, Modifier.fillMaxSize()) {
        val bars by holder.bars.collectAsStateWithLifecycle()
        if (bars && !video) {
            PlayerBars(ui.showsPause, Modifier.align(Alignment.BottomCenter).fillMaxHeight(0.5f), alpha = 0.08f)
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            PlayerTopBar(coordinator, onClose, background = Color.Transparent)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (video) {
                    VideoBox(graph, coordinator, current, onFullscreen)
                } else {
                    Box(
                        Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .shadow(16.dp, CoverShape),
                    ) {
                        ArtImage(current?.displayThumbnailUrl, CoverShape) { ThumbPlaceholder(Symbols.Default.MusicNote, 72.dp) }
                    }
                }
            }
            TitleRow(coordinator, current, status)
            LyricLines(holder)
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { NowPlayingFacts(coordinator, current, Alignment.CenterHorizontally) }
            Box(Modifier.padding(top = 12.dp)) { SeekBar(player) { progress.value } }
            TransportRow(
                holder,
                ui.showsPause,
                playSize = 80.dp,
                leading = { ShuffleToggle(holder, ui.shuffle) },
                trailing = { RepeatToggle(holder, ui.loopMode) },
            )
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                val devices = actions.available.any { it.first == PlayerAction.Devices }
                val group = playerGroup(actions, playerGroupRoom(maxWidth, devices)) { queueOpen = true }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    DeviceButton(coordinator, actions)
                    Spacer(Modifier.weight(1f))
                    PlayerButtonGroup(coordinator, actions, group) { moreOpen.value = true }
                }
                PlayerMoreMenu(coordinator, actions.overflow(group.map { it.first }.toSet() + PlayerAction.Devices), moreOpen, trigger = false)
            }
        }
    }
    PlayerActionSheets(coordinator, actions)
    if (queueOpen) QueueSheet(coordinator) { queueOpen = false }
}

/** The lyric being sung, where the user asked for it. */
@Composable
internal fun LyricLines(holder: NowPlayingStateHolder) {
    val lyricLine by holder.lyricLine.collectAsStateWithLifecycle()
    if (!lyricLine) return
    val lines by holder.lineSlots.collectAsStateWithLifecycle()
    lines.forEach { it.Content(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) }
}

@Composable
internal fun TitleRow(coordinator: PlaybackCoordinator, current: PlayableItem?, status: io.ymusic.player.PlaybackStatus) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            GoToTitle(
                coordinator,
                current,
                status,
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                Modifier.basicMarquee(),
            )
            GoToArtistLine(
                coordinator,
                current,
                status,
                MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                Modifier.padding(top = 4.dp),
            )
        }
        val mark = rememberItemMark(coordinator, current)
        mark.rating?.let { stars -> HoldRatingStar(stars, mark.rate, hitSize = PlayerActionHit) }
        mark.liked?.let { liked -> AnimatedHeart(liked, mark.toggleLike, iconSize = 28.dp, hitSize = PlayerActionHit) }
    }
}

/** The video in the cover's place, with its captions and full screen in a corner. */
@Composable
internal fun VideoBox(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    current: PlayableItem?,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    shape: Shape = RectangleShape,
) {
    val player = coordinator.player
    val status by player.status.collectAsStateWithLifecycle()
    Box(
        modifier.aspectRatio(16f / 9f).videoWindow(shape)
            .then(if (desktopLayoutHole) Modifier else Modifier.background(Color.Black)),
    ) {
        PlayerSurfaceHole(player, graph.playerSurface, current?.displayThumbnailUrl, Modifier.fillMaxSize(), settings = graph.settings)
        VideoOverlayHost(Modifier.fillMaxSize()) {
            BufferingIndicator(status)
            status.error?.let { PlaybackErrorText(graph, it, false) }
            PlayerCaptionOverlay(graph, player, overlayVisible = false)
            Row(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CaptionToggle(player, graph.settings, offTint = VideoCornerTint)
                FullscreenButton(onFullscreen)
            }
        }
    }
}

internal val CoverShape = RoundedCornerShape(28.dp)
private val VideoCornerTint = Color(0xFFDCDCDC)
