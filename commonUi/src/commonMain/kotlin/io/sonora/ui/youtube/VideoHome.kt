package io.sonora.ui.youtube

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ShelfAction
import io.sonora.core.design.ShelfHeader
import io.sonora.ui.home.ShelfLoading
import io.sonora.ui.widgets.ShelfNotice
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.ui.AppGraph
import io.ymusic.ui.EmptyAction
import io.ymusic.ui.FeedSession
import io.ymusic.ui.Pager
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.YtShowcase
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_view_all
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.discover_no_anonymous_home
import io.ymusic.ui.resources.search_videos
import io.ymusic.ui.resources.video_home_subscriptions
import io.ymusic.ui.resources.video_home_subscriptions_failed
import io.ymusic.ui.showcaseVideos
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

/**
 * The Home of the Video type: the showcase, the news of the channels the user follows once [signedIn], then YouTube's
 * recommendations as large cards, in YouTube's own order. Both pages stay in [sessions] across visits; the shell
 * clears them when the account or the locale changes.
 */
@Composable
internal fun VideoHome(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    signedIn: Boolean,
    localeEpoch: Int,
    loginEpoch: Int,
    sessions: MutableMap<String, FeedSession>,
    scope: CoroutineScope,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
    onSearch: () -> Unit,
) {
    val feed = remember(localeEpoch, loginEpoch) {
        sessions.getOrPut("VideoHome") {
            val log = graph.logger?.fork("video-home")
            FeedSession(scope, log, reloadFetch = { graph.engines.extractHomeFeed(continuation = it, logger = log, refresh = true) }) {
                graph.engines.extractHomeFeed(continuation = it, logger = log)
            }.also { it.pager.refresh() }
        }
    }
    val channels = if (!signedIn) {
        null
    } else {
        remember(localeEpoch, loginEpoch) {
            sessions.getOrPut("VideoHomeChannels") {
                val log = graph.logger?.fork("video-home-channels")
                FeedSession(scope, log) { graph.engines.extractChannelDetail(SUBSCRIPTIONS, it, log) }.also { it.pager.refresh() }
            }
        }
    }
    ExploreFeed(
        feed.pager,
        coordinator,
        emptyMessage = stringResource(Res.string.discover_no_anonymous_home),
        emptyAction = EmptyAction(stringResource(Res.string.search_videos), onSearch),
        onOpen = onOpen,
        topContent = { YtShowcase(feed.pager, coordinator, SHOWCASE_VIDEOS, onOpen) },
        listState = feed.listState,
        onDeeplink = onDeeplink,
        beforeFeed = {
            Column {
                if (channels != null) FollowedChannels(channels.pager, coordinator, onOpen, onDeeplink)
                ShelfHeader(stringResource(Res.string.discover_for_you))
            }
        },
        largeCards = true,
        shownAbove = { sections -> showcaseVideos(sections, SHOWCASE_VIDEOS).mapTo(HashSet()) { it.id } },
        onReload = {
            feed.pager.reload()
            channels?.pager?.reload()
        },
    )
}

/** The followed channels, then their latest videos; nothing for an account that follows none. */
@Composable
private fun FollowedChannels(
    pager: Pager,
    coordinator: PlaybackCoordinator,
    onOpen: (YtFeedItem) -> Unit,
    onDeeplink: (link: String, title: String?) -> Unit,
) {
    val state by pager.state.collectAsStateWithLifecycle()
    val sections = (state as? Pager.State.Ready)?.sections
    val channels = remember(sections) { sections?.firstOrNull { shelfKindOf(it) == ShelfKind.Channels && it.items.isNotEmpty() } }
    val latest = remember(sections) { sections?.let(::latestVideos) }
    if (sections != null && channels == null && latest == null) return
    val title = stringResource(Res.string.video_home_subscriptions)
    ShelfHeader(
        title,
        action = ShelfAction(Symbols.Default.ChevronRight, stringResource(Res.string.cd_view_all)) { onDeeplink(SUBSCRIPTIONS, title) },
    )
    when (val s = state) {
        is Pager.State.Loading -> ShelfLoading()
        is Pager.State.Failed ->
            ShelfNotice(Symbols.Outlined.ErrorOutline, stringResource(Res.string.video_home_subscriptions_failed), errorMessage(s.code), onClick = { pager.refresh() })
        is Pager.State.Ready -> Column {
            channels?.let { ChannelsShelf(it, coordinator, onOpen, CHANNEL_WIDTH) }
            latest?.let { Column(Modifier.padding(top = 12.dp)) { CardsShelf(it, coordinator, onOpen, null) } }
        }
    }
}

/** The page's newest uploads: YouTube puts its "Most relevant" picks in shelves before them. */
private fun latestVideos(sections: List<YtSection>): YtSection? = sections
    .lastOrNull { section -> section.items.any { it.kind == YtFeedItem.KIND_VIDEO } }
    ?.let { section -> section.copy(items = section.items.filter { it.kind == YtFeedItem.KIND_VIDEO }.take(LATEST_VIDEOS)) }

private const val SUBSCRIPTIONS = "/feed/subscriptions"
private const val SHOWCASE_VIDEOS = 6
private const val LATEST_VIDEOS = 12
private val CHANNEL_WIDTH = 72.dp
