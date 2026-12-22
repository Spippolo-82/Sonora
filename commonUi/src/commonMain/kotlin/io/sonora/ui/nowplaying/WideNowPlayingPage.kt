package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.PlayerBackdrop
import io.ymusic.ui.PlayerBackground
import io.ymusic.ui.PlayerBars
import io.ymusic.ui.SidePanel
import io.ymusic.ui.SidePanelContent
import io.ymusic.ui.SidePanelFrom
import io.ymusic.ui.SidePanelTabs
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberPlayerBackground
import io.ymusic.ui.setSidePanel
import io.ymusic.ui.showsAudioOnly
import io.ymusic.ui.sidePanelOf
import kotlinx.coroutines.launch

/**
 * [NowPlayingPage] laid out for a desktop window, in the cover's colors: the cover beside the title and the controls,
 * or a video above them, with the queue or the lyrics at the side.
 */
@Composable
internal fun WideNowPlayingPage(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    onClose: () -> Unit,
    onFullscreen: () -> Unit,
) = CoverTheme(graph) {
    val ui by holder.state.collectAsStateWithLifecycle()
    val video = !showsAudioOnly(coordinator.player)
    val scope = rememberCoroutineScope()
    val panel = sidePanelOf(graph.settings)
    val select: (SidePanel) -> Unit = { next -> scope.launch { graph.settings.setSidePanel(next) } }
    var queueOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelFits = maxWidth >= SidePanelFrom
        WideBackdrop(graph) {
            val bars by holder.bars.collectAsStateWithLifecycle()
            if (bars && !video) {
                PlayerBars(ui.showsPause, Modifier.align(Alignment.BottomCenter).fillMaxHeight(0.5f), alpha = 0.08f)
            }
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp)) {
                    PlayerTopBar(coordinator, onClose, background = Color.Transparent)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (video) WideVideo(graph, coordinator, holder, ui, onFullscreen) else WideSong(graph, coordinator, holder, ui)
                    }
                    WideFooter(coordinator, panel.takeIf { panelFits }, select) { queueOpen = true }
                }
                if (panelFits && panel != SidePanel.Off) {
                    Column(
                        Modifier.width(380.dp).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        SidePanelTabs(graph, panel, Modifier.padding(12.dp), select)
                        SidePanelContent(coordinator, panel)
                    }
                }
            }
        }
    }
    if (queueOpen) QueueSheet(coordinator) { queueOpen = false }
}

@Composable
private fun WideBackdrop(graph: AppGraph, content: @Composable BoxScope.() -> Unit) {
    if (rememberPlayerBackground(graph) == PlayerBackground.Color) {
        Box(Modifier.fillMaxSize().background(coverBrush()), content = content)
    } else {
        PlayerBackdrop(graph, Modifier.fillMaxSize(), content)
    }
}

@Composable
private fun WideSong(graph: AppGraph, coordinator: PlaybackCoordinator, holder: NowPlayingStateHolder, ui: NowPlayingUiState) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val cover = minOf(maxHeight - 16.dp, maxWidth * 0.42f, 480.dp)
        Row(
            Modifier.widthIn(max = cover + 660.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(cover).dropShadow(CoverShape, Shadow(24.dp, Color.Black.copy(alpha = 0.3f), offset = DpOffset(0.dp, 8.dp))).clip(CoverShape)) {
                // YouTube's engine keeps its picture mounted while it plays the sound alone.
                if (ui.current is PlayableItem.YtMedia) graph.playerSurface(Modifier.matchParentSize())
                ArtImage(ui.current?.displayThumbnailUrl, CoverShape) { ThumbPlaceholder(Symbols.Default.MusicNote, 72.dp) }
                BufferingIndicator(ui.status)
                ui.error?.let { error ->
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.7f)))
                    PlaybackErrorText(graph, error, overlayVisible = false)
                }
            }
            Column(Modifier.weight(1f)) {
                TitleRow(coordinator, ui.current, ui.status)
                Box(Modifier.padding(start = 24.dp)) { NowPlayingFacts(coordinator, ui.current) }
                LyricLines(holder)
                WideSeekBar(coordinator, holder)
                WideTransport(holder, ui, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WideVideo(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    holder: NowPlayingStateHolder,
    ui: NowPlayingUiState,
    onFullscreen: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
            VideoBox(graph, coordinator, ui.current, onFullscreen, Modifier, RoundedCornerShape(20.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TitleRow(coordinator, ui.current, ui.status)
                Box(Modifier.padding(start = 24.dp)) { NowPlayingFacts(coordinator, ui.current) }
            }
            WideTransport(holder, ui, Modifier.width(380.dp))
        }
        WideSeekBar(coordinator, holder)
    }
}

@Composable
private fun WideSeekBar(coordinator: PlaybackCoordinator, holder: NowPlayingStateHolder) {
    val progress = holder.progress.collectAsStateWithLifecycle()
    SeekBar(coordinator.player) { progress.value }
}

@Composable
private fun WideTransport(holder: NowPlayingStateHolder, ui: NowPlayingUiState, modifier: Modifier) {
    Box(modifier) {
        TransportRow(
            holder,
            ui.showsPause,
            playSize = 72.dp,
            leading = { ShuffleToggle(holder, ui.shuffle) },
            trailing = { RepeatToggle(holder, ui.loopMode) },
        )
    }
}

/** The output and the volume at one end, the user's buttons at the other; [panel] is null where none fits beside. */
@Composable
private fun WideFooter(coordinator: PlaybackCoordinator, panel: SidePanel?, onPanel: (SidePanel) -> Unit, onQueueSheet: () -> Unit) {
    val onQueue: () -> Unit = {
        if (panel == null) onQueueSheet() else onPanel(if (panel == SidePanel.Queue) SidePanel.Off else SidePanel.Queue)
    }
    val actions = rememberPlayerActionModel(coordinator, onQueue)
    val moreOpen = remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
        // With a panel beside, Lyrics opens there.
        val group = playerGroup(actions, playerGroupRoom(maxWidth - 400.dp, devices = false), onQueue).map { (action, run) ->
            action to if (panel != null && action == PlayerAction.Lyrics) ({ onPanel(SidePanel.Lyrics) }) else run
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DeviceButton(coordinator, actions, named = true)
            VolumeControl(coordinator.player, Modifier.padding(start = 12.dp))
            Box(Modifier.weight(1f))
            PlayerButtonGroup(coordinator, actions, group) { moreOpen.value = true }
        }
        val tabbed = if (panel != null) setOf(PlayerAction.Lyrics) else emptySet()
        PlayerMoreMenu(coordinator, actions.overflow(group.map { it.first }.toSet() + PlayerAction.Devices + tabbed), moreOpen, trigger = false)
    }
    PlayerActionSheets(coordinator, actions)
}
