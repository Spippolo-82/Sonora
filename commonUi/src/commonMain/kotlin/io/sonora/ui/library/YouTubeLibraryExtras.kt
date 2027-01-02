package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.SourceMarks
import io.sonora.core.spi.YouTubeSource
import io.sonora.ui.sources.pages.rememberSourceActions
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractAccountLibrary
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.dynamicengine.yt.extractVideoDetails
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.YtFeedItemsCodec
import io.ymusic.ui.largestThumbUrl
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.playhistory.VideoCard
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_liked_videos
import io.ymusic.ui.resources.account_subscriptions
import io.ymusic.ui.resources.account_watch_later
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.library_extra_history
import io.ymusic.ui.resources.library_extra_rated
import io.ymusic.ui.resources.library_tab_playlists
import io.ymusic.ui.toYtMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.StringResource

/** A YouTube list page after page, growing as they arrive, up to [YOUTUBE_LIST_PAGES]. */
internal fun youtubePaged(fetch: suspend (continuation: String?) -> YtFeedPage): Flow<List<YtFeedItem>> = flow {
    val all = LinkedHashMap<String, YtFeedItem>()
    var next: String? = null
    var pages = 0
    do {
        val page = fetch(next)
        page.sections.flatMap { it.items }.forEach { all.getOrPut(it.kind + it.id) { it } }
        emit(all.values.toList())
        val token = page.continuation ?: page.sections.lastOrNull()?.continuation
        next = token.takeIf { it != next }
    } while (next != null && ++pages < YOUTUBE_LIST_PAGES)
}

private const val YOUTUBE_LIST_PAGES = 20

/** The list of every video with stars. */
internal const val YOUTUBE_RATED = "youtube.rated"

/** The account's watch history, liked videos, Watch later, the videos with stars, playlists and subscribed channels, in YouTube's order. */
internal fun youtubeLibraryExtras(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onOpen: (YtFeedItem) -> Unit,
    onDownload: ((YtFeedItem) -> Unit)?,
): List<LibraryExtra> {
    val likes = YouTubeLikes(graph)

    suspend fun hits(id: String, shape: SearchKind, items: List<YtFeedItem>): List<SearchHit> {
        val liked = if (shape == SearchKind.Videos && id != LIKED) likes.known() else emptySet()
        return items.map { item ->
            val video = item.kind == YtFeedItem.KIND_VIDEO
            SearchHit(
                "y:$id:${item.id}",
                shape,
                AppSource.YouTube.key,
                item.title,
                listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                item.thumbs.largestThumbUrl(),
                round = shape == SearchKind.Artists,
                menu = youtubeMenu(graph, item, onDownload),
                rated = item.id.takeIf { video && it.isNotEmpty() }?.let(YouTubeSource::trackUri),
                liked = true.takeIf { id == LIKED || item.id in liked },
            ) { if (video) coordinator.playNow(item) else onOpen(item) }
        }
    }

    fun extra(id: String, label: StringResource, wanted: String, page: suspend (Logger?, String?) -> YtFeedPage): LibraryExtra {
        val shape = when (wanted) {
            YtFeedItem.KIND_CHANNEL -> SearchKind.Artists
            YtFeedItem.KIND_PLAYLIST -> SearchKind.Playlists
            else -> SearchKind.Videos
        }
        return LibraryExtra("youtube.$id", label, shape, ordered = true, marked = shape == SearchKind.Videos) {
            val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTube.key, "list" to id))
            val items = youtubePaged { page(log, it) }.map { all -> all.filter { it.kind == wanted } }
            val fresh = if (shape == SearchKind.Videos && id != LIKED) likes.readBeside(items, log) else items
            savedLibrary(graph.playHistory?.screenCache, SAVED_LIST + id, YtFeedItemsCodec, log, fresh) { hits(id, shape, it) }
        }
    }
    return listOf(
        extra("history", Res.string.library_extra_history, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractChannelDetail("/feed/history", next, log) },
        extra(LIKED, Res.string.account_liked_videos, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractPlaylistDetail(LIKED_PAGE, next, log) },
        extra("later", Res.string.account_watch_later, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractPlaylistDetail("/playlist?list=WL", next, log) },
        LibraryExtra(YOUTUBE_RATED, Res.string.library_extra_rated, SearchKind.Videos, ordered = true, marked = true) {
            val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTube.key, "list" to "rated"))
            liveLibrary(ratedVideoItems(graph, log).map { hits("rated", SearchKind.Videos, it) })
        },
        extra("playlists", Res.string.library_tab_playlists, YtFeedItem.KIND_PLAYLIST) { log, next ->
            graph.engines.extractAccountLibrary(continuation = next, logger = log)
        },
        extra("subscriptions", Res.string.account_subscriptions, YtFeedItem.KIND_CHANNEL) { log, next ->
            graph.engines.extractChannelDetail("/feed/subscriptions", next, log)
        },
    )
}

/** The videos the account likes on YouTube, for the hearts of its other lists: the saved list, and its newest page. */
private class YouTubeLikes(private val graph: AppGraph) {
    private val newest = MutableStateFlow(emptySet<String>())

    suspend fun known(): Set<String> = newest.value + savedYouTubeList(graph, LIKED).map { it.id }

    /** [items], once more at the end when the newest likes, asked meanwhile, add a heart. */
    fun readBeside(items: Flow<List<YtFeedItem>>, log: Logger?): Flow<List<YtFeedItem>> = flow {
        coroutineScope {
            val asked = async { newestLikes(log) }
            var last = emptyList<YtFeedItem>()
            items.collect {
                last = it
                emit(it)
            }
            val before = known()
            newest.value = asked.await() ?: return@coroutineScope
            if (last.any { it.id in newest.value && it.id !in before }) emit(last)
        }
    }

    private suspend fun newestLikes(log: Logger?): Set<String>? = try {
        graph.engines.extractPlaylistDetail(LIKED_PAGE, null, log).sections.flatMap { it.items }.mapTo(HashSet()) { it.id }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the liked videos could not be read; the hearts known stay", e)
        null
    }
}

/** The stars of each video that has some in [marks], by its id. */
internal fun ratedVideos(marks: Map<String, ItemMark>): Map<String, Int> =
    marks.entries.mapNotNull { (key, mark) -> SourceMarks.videoIdOf(key)?.takeIf { mark.rating > 0 }?.let { it to mark.rating } }.toMap()

/** Every video with stars, the most first: as played or listed here, then the rest as YouTube tells them. */
private fun ratedVideoItems(graph: AppGraph, log: Logger?): Flow<List<YtFeedItem>> = flow {
    val stars = ratedVideos(graph.marks.all())
    val ids = stars.keys.toList()
    val known = HashMap(graph.playHistory?.videoCards(ids).orEmpty())
    listOf("later", LIKED, "history").forEach { list -> savedYouTubeList(graph, list).forEach { if (it.id in stars) known[it.id] = it } }
    fun listed() = known.values.sortedWith(compareByDescending<YtFeedItem> { stars[it.id] }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    emit(listed())
    val asked = askVideos(graph, ids.filter { it !in known }, log)
    if (asked.isEmpty()) return@flow
    known += asked
    emit(listed())
}

/** The videos the account likes on YouTube, as last listed, by id. */
internal suspend fun likedVideos(graph: AppGraph): Map<String, YtFeedItem> = savedYouTubeList(graph, LIKED).filter { it.id.isNotEmpty() }.associateBy { it.id }

/** The videos [ids], by id: as in [listed], as played here, then the rest as YouTube tells them. */
internal suspend fun videosOf(graph: AppGraph, ids: List<String>, listed: Map<String, YtFeedItem>, log: Logger?): Map<String, YtFeedItem> {
    val known = graph.playHistory?.videoCards(ids.filter { it !in listed }).orEmpty() + listed
    return known + askVideos(graph, ids.filter { it !in known }, log)
}

/** Asks YouTube for the first [MAX_ASKED] of [ids] and keeps what it tells. */
private suspend fun askVideos(graph: AppGraph, ids: List<String>, log: Logger?): Map<String, YtFeedItem> {
    val cards = ids.take(MAX_ASKED).mapNotNull { id ->
        try {
            val details = graph.engines.extractVideoDetails(id, log)
            details.title?.let { VideoCard(id, it, details.channelTitle, duration = null, durationMs = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "a video could not be read; it is left out", e)
            null
        }
    }
    if (cards.isEmpty()) return emptyMap()
    graph.playHistory?.keepCards(cards)
    return graph.playHistory?.videoCards(cards.map { it.videoId }).orEmpty()
}

private suspend fun savedYouTubeList(graph: AppGraph, id: String): List<YtFeedItem> = try {
    val cache = graph.playHistory?.screenCache
    val items = cache?.read(SAVED_LIST + id)?.let { YtFeedItemsCodec.decode(it) }.orEmpty()
    val taken = if (id == LIKED) graph.takenMarks.after(cache?.savedAt(SAVED_LIST + id) ?: 0) else null
    if (taken == null || taken.none) items else items.filter { it.id.isEmpty() || !taken.heart(YouTubeSource.trackUri(it.id)) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    graph.logger?.fork("merged-library", mapOf("list" to id))?.log(Logger.Level.WARN, "a saved YouTube list could not be read", e)
    emptyList()
}

private const val LIKED = "liked"
private const val LIKED_PAGE = "/playlist?list=LL"
private const val SAVED_LIST = "library:youtube:"

/** Videos without a card asked for at one opening; the next asks for more. */
private const val MAX_ASKED = 30

/** A YouTube item's menu: its own entries, after play and queue for a playlist or an album, or a channel's page of videos. */
internal fun youtubeMenu(graph: AppGraph, item: YtFeedItem, onDownload: ((YtFeedItem) -> Unit)?): HitMenu {
    val url = item.url.takeIf { item.kind == YtFeedItem.KIND_PLAYLIST || item.kind == YtFeedItem.KIND_CHANNEL }
    val items: (suspend () -> List<PlayableItem>)? = url?.let {
        {
            val pages = if (item.kind == YtFeedItem.KIND_CHANNEL) {
                flow { emit(graph.engines.extractChannelDetail(it).sections.flatMap { section -> section.items }) }
            } else {
                youtubePaged { next -> graph.engines.extractPlaylistDetail(it, next) }
            }
            pages.last().filter { video -> video.kind == YtFeedItem.KIND_VIDEO }.distinctBy { video -> video.id }.map { video -> video.toYtMedia() }
        }
    }
    val download = onDownload?.takeIf { item.kind == YtFeedItem.KIND_PLAYLIST && item.url != null }?.let {
        HitMenuEntry(Res.string.cd_download, MenuIcons.Download) {
            it(item)
            null
        }
    }
    return HitMenu(items = items, entries = listOfNotNull(download), youtube = item)
}

/** What the ⋮ of [item]'s own page does with all its songs together; [download] opens the page's picker of formats. */
@Composable
internal fun youtubePageEntries(item: YtFeedItem, download: (() -> Unit)?): List<MenuEntry> {
    val coordinator = LocalPlayback.current ?: return emptyList()
    val load = remember(item) { youtubeMenu(coordinator.graph, item, onDownload = null).items } ?: return emptyList()
    return songsTogether(rememberSourceActions(coordinator.graph, coordinator), download, load)
}
