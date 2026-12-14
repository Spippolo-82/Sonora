package io.sonora.ui.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AnimatedHeart
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignColors
import io.ymusic.ui.GoToAlbumLine
import io.ymusic.ui.GoToArtistLine
import io.ymusic.ui.GoToTitle
import io.ymusic.ui.HoldRatingStar
import io.ymusic.ui.LoadMoreFocus
import io.ymusic.ui.NowPlayingLines
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerBackdrop
import io.ymusic.ui.PlayerBars
import io.ymusic.ui.PlayerSurfaceHole
import io.ymusic.ui.VideoOverlayNative
import io.ymusic.ui.desktopLayoutHole
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemList
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.rememberReorderDragState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_fullscreen
import io.ymusic.ui.showsPause
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** True when the portrait title/seek/transport block (list item 0) has left the viewport. */
private fun inlineControlsOffscreen(listState: LazyListState): Boolean {
    val visible = listState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return false
    if (listState.firstVisibleItemIndex >= 1) return true
    val item0 = visible.find { it.index == 0 }
    return item0 == null || item0.offset + item0.size <= 0
}

/** True when list item 0 is taller than the list itself: in a window this short the inline transport never shows whole. */
private fun inlineControlsClipped(listState: LazyListState): Boolean {
    val layoutInfo = listState.layoutInfo
    val item0 = layoutInfo.visibleItemsInfo.find { it.index == 0 } ?: return false
    return item0.size > layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PortraitNowPlaying(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onClose: () -> Unit,
    onFullscreen: () -> Unit,
    videoHeight: Dp? = null,
) {
    val player = coordinator.player
    val status by player.status.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()
    val queue by player.queue.collectAsStateWithLifecycle()
    val current = queue.currentItem

    val scope = rememberCoroutineScope()
    // Everything under the video scrolls as one list; once the meta/seek/transport block (item 0)
    // scrolls away, those controls re-appear overlaid on the video and the queue header pins.
    val listState = rememberLazyListState()
    val controlsOnVideo by remember {
        derivedStateOf { inlineControlsOffscreen(listState) }
    }
    // Do not onDispose armed=false here: Compose disposes Portrait after Landscape
    // has set armed=true, which left clicks ignored (poke requires armed).
    LaunchedEffect(listState) {
        snapshotFlow { inlineControlsOffscreen(listState) || inlineControlsClipped(listState) }.collect { off ->
            val becameArmed = off && !VideoOverlayNative.armed
            VideoOverlayNative.armed = off
            // Only when item 0 first leaves the viewport — not on later queue scrolls.
            if (becameArmed) VideoOverlayNative.show()
        }
    }
    // Queue rows sit after the controls item and the sticky header in this list.
    val dragState = rememberReorderDragState(listState, indexOffset = 2) { from, to -> player.move(from, to) }
    val locateCurrent = rememberLocateCurrent(listState, queue.currentIndex, indexOffset = 2)
    // Opens on item 0 (video, title, seek bar, transport): the queue shares this list, so jumping to the
    // playing row would scroll the controls away.

    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .then(if (desktopLayoutHole) Modifier.background(Color.Transparent) else Modifier),
    ) {
        PlayerTopBar(coordinator, onClose)

        // Video surface — the shell's shared container; each engine shows/hides its own picture.
        // Black: HW overlay letterbox is transparent, so this fill is the bars.
        Box(
            Modifier.fillMaxWidth()
                .then(if (videoHeight != null) Modifier.height(videoHeight) else Modifier.aspectRatio(16f / 9f))
                .then(if (desktopLayoutHole) Modifier else Modifier.background(Color.Black)),
        ) {
            PlayerSurfaceHole(
                player,
                graph.playerSurface,
                current?.displayThumbnailUrl,
                Modifier.fillMaxSize(),
                settings = graph.settings,
            )
            VideoOverlayHost(Modifier.fillMaxSize()) {
                // Stay composed: remounting after scroll-up missed the next scroll-down
                // (chrome window kept a stale content lambda).
                BufferingIndicator(status)
                AutoHidingOverlay {
                    VideoOverlayControls(
                        coordinator, status, { progress }, current,
                        onToggleFullscreen = onFullscreen,
                    )
                }
                status.error?.let { PlaybackErrorText(graph, it, VideoOverlayNative.showing) }
                val overlayOn = VideoOverlayNative.showing
                PlayerCaptionOverlay(graph, player, overlayVisible = overlayOn)
                if (!overlayOn) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        QualityButton(player, tint = Color(0xFFDCDCDC))
                        CaptionToggle(player, graph.settings, offTint = Color(0xFFDCDCDC))
                        ActionIcon(
                            Symbols.Default.Fullscreen,
                            stringResource(Res.string.cd_fullscreen),
                            tint = Color(0xFFDCDCDC),
                            onClick = onFullscreen,
                        )
                    }
                }
            }
        }

        val queueMoreFocus = remember { LoadMoreFocus() }
        QueueMoreSettle(queueMoreFocus, queue)
        PlayerBackdrop(graph, Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().itemList(),
                overscrollEffect = null,
            ) {
                item {
                    Column(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 4.dp)) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = PlayerActionHit + 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                GoToTitle(
                                    coordinator,
                                    current,
                                    status,
                                    TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DesignColors.InkStrong),
                                    textAlign = TextAlign.Center,
                                )
                                GoToArtistLine(
                                    coordinator,
                                    current,
                                    status,
                                    TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary),
                                    Modifier.padding(top = 5.dp),
                                    artistOnly = true,
                                )
                                GoToAlbumLine(
                                    coordinator,
                                    current,
                                    status,
                                    TextStyle(fontSize = 12.sp, color = DesignColors.InkFaint),
                                    Modifier.padding(top = 2.dp),
                                )
                            }
                            val mark = rememberItemMark(coordinator, current)
                            mark.liked?.let { liked ->
                                AnimatedHeart(liked, mark.toggleLike, Modifier.align(Alignment.CenterStart), iconSize = 26.dp, hitSize = PlayerActionHit)
                            }
                            mark.rating?.let { stars ->
                                HoldRatingStar(stars, mark.rate, Modifier.align(Alignment.CenterEnd), hitSize = PlayerActionHit)
                            }
                        }
                        val lyricLine by remember(graph) { graph.settings.flow(AppSettings.playerLyricLine) }.collectAsStateWithLifecycle()
                        if (lyricLine) {
                            NowPlayingLines(graph, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp))
                        }
                        val bars by remember(graph) { graph.settings.flow(AppSettings.playerBars) }.collectAsStateWithLifecycle()
                        if (bars) PlayerBars(status.showsPause(), Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                        SeekBar(player, progress)
                        TransportRow(coordinator, status.showsPause())
                        PlayerActionRow(coordinator, favorite = false, onQueue = { scope.launch { listState.animateScrollToItem(1) } })
                    }
                }
                stickyHeader {
                    // Pinned (= item 0 scrolled away, the same condition that overlays the controls):
                    // the header lifts off the scrolling queue with a shadow and an elevated fill.
                    val pinned = controlsOnVideo
                    val headerShadow by animateDpAsState(if (pinned) 4.dp else 0.dp)
                    val headerColor by animateColorAsState(
                        if (pinned) DesignColors.SurfaceElevated else DesignColors.Surface,
                    )
                    Column(
                        Modifier.fillMaxWidth().then(
                            if (pinned) Modifier.shadow(headerShadow).background(headerColor)
                            else Modifier,
                        ),
                    ) {
                        QueueHeader(coordinator, queue.currentIndex, queue.displayTotal, queue.shuffle, queue.loopMode, locateCurrent)
                        HorizontalDivider(color = DesignColors.Divider)
                    }
                }
                itemsIndexed(queue.items) { index, item ->
                    val current = index == queue.currentIndex
                    QueueRow(coordinator, index, item, current = current, dragState, modifier = queueMoreFocus.item(index))
                }
                queue.more?.let { more -> item { QueueMoreRow(player, more, queue.items.size, queueMoreFocus) } }
            }
        }
    }
}
