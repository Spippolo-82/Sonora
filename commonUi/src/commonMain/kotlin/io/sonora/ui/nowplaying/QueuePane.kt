package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.LoopMode
import io.ymusic.player.Player
import io.ymusic.player.QueueMore
import io.ymusic.player.QueueState
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.LoadMoreFocus
import io.ymusic.ui.LoadingMoreIndicator
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlayPill
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ToggleActionIcon
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.cycled
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.label
import io.ymusic.ui.listKeyboardNavigation
import io.ymusic.ui.platformUsesTouch
import io.ymusic.ui.rememberMultiSelection
import io.ymusic.ui.rememberReorderDragState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_scroll_to_now_playing
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.play_again_track_of
import io.ymusic.ui.resources.queue_end
import io.ymusic.ui.resources.queue_load_failed
import io.ymusic.ui.resources.queue_load_more
import io.ymusic.ui.resources.queue_loading_more
import io.ymusic.ui.resources.retry
import io.ymusic.ui.resources.up_next
import io.ymusic.ui.spokenAs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The queue's header and its reorderable rows; [focusCurrent] puts keyboard focus on the playing row. [modes] shows
 * shuffle and repeat in the header, for where no player bar beside it has them.
 */
@Composable
internal fun ColumnScope.QueuePane(coordinator: PlaybackCoordinator, largeRows: Boolean, focusCurrent: Boolean, modes: Boolean = true) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val queueListState = rememberLazyListState()
    val locateCurrent = rememberLocateCurrent(queueListState, queue.currentIndex, indexOffset = 0)
    val selection = rememberMultiSelection<Int>()
    LaunchedEffect(queue.items) { selection.end() }
    NestedBackHandler(enabled = selection.active) { selection.end() }
    if (selection.active) {
        QueueSelectionBar(coordinator, selection, queue.items.size)
    } else {
        QueueHeader(coordinator, queue.currentIndex, queue.displayTotal, queue.shuffle, queue.loopMode, locateCurrent, modes)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    val dragState = rememberReorderDragState(queueListState, indexOffset = 0) { from, to -> player.move(from, to) }
    FollowCurrentQueueItem(queueListState, queue.currentIndex)
    val currentRowFocus = remember { FocusRequester() }
    if (focusCurrent && !platformUsesTouch) {
        LaunchedEffect(Unit) {
            if (queue.currentIndex >= 0) currentRowFocus.focusListItem(queueListState, queue.currentIndex)
        }
    }
    val queueMoreFocus = remember { LoadMoreFocus() }
    QueueMoreSettle(queueMoreFocus, queue)
    LazyColumn(state = queueListState, modifier = Modifier.weight(1f).listKeyboardNavigation(items = true)) {
        // Unkeyed on purpose: QueueRow's drag gesture is keyed by index and must survive the live swaps.
        itemsIndexed(queue.items, contentType = { _, _ -> "queue-row" }) { index, item ->
            val current = index == queue.currentIndex
            QueueRow(coordinator, index, item, current = current, dragState, large = largeRows,
                focusRequester = if (current) currentRowFocus else null, modifier = queueMoreFocus.item(index), selection = selection)
        }
        queue.more?.let { more -> item(key = "more", contentType = "queue-more") { QueueMoreRow(player, more, queue.items.size, queueMoreFocus) } }
    }
}

/** Scrolls list item [index] (the one carrying this requester) into view and focuses it once it is composed. */
private suspend fun FocusRequester.focusListItem(listState: LazyListState, index: Int) {
    listState.scrollToItem(index)
    snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.index == index } }.first { it }
    requestFocus()
}

/**
 * Brings the playing row back into view when the song changes: only if it left the view or sits more
 * than 3 rows below the middle, and never within 5s of the user scrolling the list themselves; it
 * lands around the middle. List indices must equal queue indices.
 */
@Composable
private fun FollowCurrentQueueItem(listState: LazyListState, currentIndex: Int) {
    var lastUserScroll by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var following by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !following) lastUserScroll = TimeSource.Monotonic.markNow()
        }
    }
    var previous by remember { mutableIntStateOf(-1) }
    LaunchedEffect(currentIndex) {
        val before = previous
        previous = currentIndex
        if (currentIndex < 0 || before < 0 || before == currentIndex) return@LaunchedEffect
        if ((lastUserScroll?.elapsedNow() ?: Duration.INFINITE) < 5.seconds) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) return@LaunchedEffect
        val first = visible.first().index
        val last = visible.last().index
        if (currentIndex >= last || currentIndex < first || currentIndex >= (first + last) / 2 + 3) {
            following = true
            try {
                listState.animateScrollToItem(maxOf(currentIndex - (last - first) / 2, 0))
            } finally {
                following = false
            }
        }
    }
}

/**
 * Scrolls the playing row (list index [indexOffset] + [currentIndex]) to the middle of [listState];
 * null while any part of that row is on screen.
 */
@Composable
internal fun rememberLocateCurrent(listState: LazyListState, currentIndex: Int, indexOffset: Int): (() -> Unit)? {
    val target = indexOffset + currentIndex
    val onScreen by remember(listState, target) {
        derivedStateOf { currentIndex < 0 || listState.layoutInfo.visibleItemsInfo.any { it.index == target } }
    }
    val scope = rememberCoroutineScope()
    if (onScreen) return null
    return {
        scope.launch {
            val rows = listState.layoutInfo.visibleItemsInfo.size
            listState.animateScrollToItem(maxOf(target - rows / 2, 0))
        }
    }
}

/** The playlist's length while its queue is still loading, else the queue's own size. */
internal val QueueState.displayTotal: Int
    get() = more?.totalCount?.coerceAtLeast(items.size) ?: items.size

@Composable
internal fun QueueMoreSettle(focus: LoadMoreFocus, queue: QueueState) {
    val more = queue.more
    focus.Settle(more?.loading == true, queue.items.size, controlShown = more != null && (more.error != null || more.hasMore))
}

/** The end of a growing queue: Load more, its progress, a failure with Retry, or the list's end. */
@Composable
internal fun QueueMoreRow(player: Player, more: QueueMore, count: Int, focus: LoadMoreFocus) {
    val loadMore = {
        focus.start(count)
        player.loadMore()
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space16, vertical = DesignSpacing.Space16),
        contentAlignment = Alignment.Center,
    ) {
        val noteStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        val error = more.error
        when {
            more.loading -> LoadingMoreIndicator(focus, label = stringResource(Res.string.queue_loading_more)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PageLoadingIndicator(Modifier.size(16.dp))
                    Text(stringResource(Res.string.queue_loading_more), style = noteStyle, modifier = Modifier.a11ySilent())
                }
            }
            error != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
            ) {
                Text(stringResource(Res.string.queue_load_failed), style = noteStyle)
                Text(
                    errorMessage(error.errorCode() ?: "E60063"),
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                )
                Box(Modifier.padding(top = DesignSpacing.Space4)) {
                    PlayPill(Symbols.Default.Refresh, stringResource(Res.string.retry), filled = false, modifier = focus.control, onClick = loadMore)
                }
            }
            more.hasMore -> PlayPill(
                Symbols.Default.ExpandMore,
                stringResource(Res.string.queue_load_more),
                filled = false,
                modifier = focus.control,
                onClick = loadMore,
            )
            else -> Text(stringResource(Res.string.queue_end), style = noteStyle)
        }
    }
}

/** "Up next" · "n / total" · [right:] repeat · shuffle. */
@Composable
internal fun QueueHeader(
    coordinator: PlaybackCoordinator,
    currentIndex: Int,
    total: Int,
    shuffle: Boolean,
    loopMode: LoopMode,
    onLocateCurrent: (() -> Unit)?,
    modes: Boolean = true,
) {
    val player = coordinator.player
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.up_next),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "${currentIndex + 1} / $total",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.spokenAs(stringResource(Res.string.play_again_track_of, currentIndex + 1, total)),
        )
        if (onLocateCurrent != null) {
            ActionIcon(
                Symbols.Default.GpsFixed,
                stringResource(Res.string.cd_scroll_to_now_playing),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onLocateCurrent,
            )
        }
        Box(Modifier.weight(1f))
        if (!modes) return@Row
        ActionIcon(
            if (loopMode == LoopMode.One) Symbols.Default.RepeatOne else Symbols.Default.Repeat,
            stringResource(loopMode.label()),
            tint = if (loopMode != LoopMode.None) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { player.setLoopMode(loopMode.cycled()) },
        )
        ToggleActionIcon(
            Symbols.Default.Shuffle,
            stringResource(Res.string.cd_shuffle),
            checked = shuffle,
            tint = if (shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            onCheckedChange = { player.setShuffle(it) },
        )
    }
}
