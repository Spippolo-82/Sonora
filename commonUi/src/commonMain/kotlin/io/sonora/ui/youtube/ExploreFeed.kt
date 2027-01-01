package io.sonora.ui.youtube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ShelfAction
import io.sonora.core.design.ShelfHeader
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.dynamicengine.yt.YtSectionHeader
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.EmptyAction
import io.ymusic.ui.EmptyState
import io.ymusic.ui.ErrorState
import io.ymusic.ui.FeedChips
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalRefreshRequests
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.Pager
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PullToRefreshFeed
import io.ymusic.ui.ShowMoreButton
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_view_all
import io.ymusic.ui.resources.feed_empty
import io.ymusic.ui.resources.play_all
import io.ymusic.ui.resources.show_more
import org.jetbrains.compose.resources.stringResource

/**
 * The YouTube home, drawn with Sonora's pieces: the [topContent] showcase, YouTube's own filter chips, then every
 * section as a shelf ([shelfKindOf]): songs four to a column, cards, channels, mood tiles; a section without a title
 * (the endless feed) as rows, or as [largeCards] in as many columns as fit, less the videos [shownAbove] names.
 * [beforeFeed] goes between the showcase and the chips once there is a feed. Loading, errors, empty pages and pull-to-refresh behave as on every feed.
 */
@Composable
internal fun ExploreFeed(
    pager: Pager,
    coordinator: PlaybackCoordinator,
    emptyMessage: String = stringResource(Res.string.feed_empty),
    modifier: Modifier = Modifier,
    emptyAction: EmptyAction? = null,
    onOpen: ((YtFeedItem) -> Unit)? = null,
    onPlayItem: ((YtFeedItem) -> Unit)? = null,
    topContent: (@Composable () -> Unit)? = null,
    listState: LazyListState? = null,
    onDeeplink: ((link: String, title: String?) -> Unit)? = null,
    beforeFeed: (@Composable () -> Unit)? = null,
    largeCards: Boolean = false,
    shownAbove: (List<YtSection>) -> Set<String> = { emptySet() },
    onReload: () -> Unit = { pager.reload() },
) {
    val state by pager.state.collectAsStateWithLifecycle()
    val reload by rememberUpdatedState(onReload)
    val refreshRequests = LocalRefreshRequests.current
    if (refreshRequests != null) {
        LaunchedEffect(refreshRequests, pager) { refreshRequests.collect { reload() } }
    }
    val showSnackbar = LocalSnackbar.current
    var errorCode by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pager) { pager.errors.collect { errorCode = it } }
    errorCode?.let { code ->
        val message = errorMessage(code)
        LaunchedEffect(code, message) {
            showSnackbar(message)
            errorCode = null
        }
    }
    val refreshing = (state as? Pager.State.Ready)?.let { it.refreshing && it.reloadingChipToken == null } == true
    PullToRefreshFeed(refreshing = refreshing, onRefresh = { reload() }) {
        when (val s = state) {
            is Pager.State.Loading -> Column(modifier) {
                topContent?.invoke()
                CenteredBox { PageLoadingIndicator() }
            }
            is Pager.State.Failed -> Column(modifier) {
                topContent?.invoke()
                ErrorState(s.code) { pager.refresh() }
            }
            is Pager.State.Ready -> if (s.sections.all { it.items.isEmpty() }) {
                Column(modifier) {
                    topContent?.invoke()
                    FeedChips(s, pager)
                    if (emptyAction != null) {
                        EmptyState(
                            s.emptyMessage ?: emptyMessage,
                            title = s.emptyTitle,
                            actionLabel = emptyAction.label,
                            onSecondaryReload = { pager.refresh(s.selectedChipToken) },
                            onReload = emptyAction.onClick,
                        )
                    } else {
                        EmptyState(s.emptyMessage ?: emptyMessage, title = s.emptyTitle) { pager.refresh(s.selectedChipToken) }
                    }
                }
            } else {
                BoxWithConstraints(modifier.fillMaxSize()) {
                    val songsColumn = (maxWidth - 72.dp).coerceIn(260.dp, 420.dp)
                    val columns = if (largeCards) ((maxWidth - 16.dp) / (LARGE_CARD_MIN + 16.dp)).toInt().coerceAtLeast(1) else 0
                    val above = remember(s.sections) { shownAbove(s.sections) }
                    val list = listState ?: rememberLazyListState()
                    TrackScroll { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
                        if (topContent != null) item(key = "top") { topContent() }
                        if (beforeFeed != null) item(key = "before") { beforeFeed() }
                        item(key = "chips") { FeedChips(s, pager) }
                        s.sections.forEachIndexed { index, section ->
                            shelf(index, section, coordinator, songsColumn, columns, above, onOpen, onPlayItem, onDeeplink)
                        }
                        if (s.continuation != null) {
                            item(key = "more") {
                                if (s.loadingMore) {
                                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                                } else {
                                    ShowMoreButton(stringResource(Res.string.show_more), expanded = false, onClick = { pager.loadMore() })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.shelf(
    index: Int,
    section: YtSection,
    coordinator: PlaybackCoordinator,
    songsColumn: Dp,
    cardColumns: Int,
    above: Set<String>,
    onOpen: ((YtFeedItem) -> Unit)?,
    onPlayItem: ((YtFeedItem) -> Unit)?,
    onDeeplink: ((link: String, title: String?) -> Unit)?,
) {
    if (section.items.isEmpty()) return
    val kind = shelfKindOf(section)
    section.header?.title?.let { title ->
        item(key = "header:$index") { ShelfHeader(title, action = shelfAction(section, coordinator, onDeeplink)) }
    }
    if (kind == ShelfKind.Feed && cardColumns > 0) {
        val items = section.items.filter { it.id !in above }.ifEmpty { section.items }
        items.chunked(cardColumns).forEachIndexed { i, row ->
            item(key = "cards:$index:$i:${row.first().id}") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { FeedItemCard(it, section, coordinator, onOpen, onPlayItem, Modifier.weight(1f)) }
                    repeat(cardColumns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        return
    }
    if (kind == ShelfKind.Feed) {
        section.items.forEachIndexed { i, item ->
            item(key = "row:$index:$i:${item.id}") { SwipeableFeedRow(item, section, coordinator, onOpen, onPlayItem) }
        }
        return
    }
    item(key = "shelf:$index") {
        when (kind) {
            ShelfKind.Songs -> SongsShelf(section, coordinator, songsColumn, onOpen, onPlayItem)
            ShelfKind.Channels -> ChannelsShelf(section, coordinator, onOpen)
            ShelfKind.Moods -> MoodsShelf(section, onOpen)
            else -> CardsShelf(section, coordinator, onOpen, onPlayItem)
        }
    }
}

/** The header's round button: YouTube's own "play all" or its link to the whole section. */
@Composable
private fun shelfAction(section: YtSection, coordinator: PlaybackCoordinator, onDeeplink: ((String, String?) -> Unit)?): ShelfAction? {
    val header = section.header ?: return null
    val link = header.ctaDeeplink
    return when {
        header.ctaAction == YtSectionHeader.CTA_PLAY_ALL ->
            ShelfAction(Symbols.Default.PlayArrow, header.ctaText ?: stringResource(Res.string.play_all)) { coordinator.playAll(section.items, shuffle = false) }
        link != null && onDeeplink != null ->
            ShelfAction(Symbols.Default.ChevronRight, header.ctaText ?: stringResource(Res.string.cd_view_all)) { onDeeplink(link, header.title) }
        else -> null
    }
}

private val LARGE_CARD_MIN = 300.dp
