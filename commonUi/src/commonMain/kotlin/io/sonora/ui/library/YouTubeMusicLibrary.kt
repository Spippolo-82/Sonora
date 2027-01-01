package io.sonora.ui.library

import io.sonora.core.marks.SourceMarks
import io.sonora.core.marks.albumsOf
import io.sonora.core.marks.artistsOf
import io.sonora.core.marks.markUri
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.YtFeedItemsCodec
import io.ymusic.ui.icon
import io.ymusic.ui.largestThumbUrl
import io.ymusic.ui.playhistory.ItemMark
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow

/** What opens, downloads and names YouTube's items; [itemOf] is a found album or artist as YouTube's lists hold it. */
internal class YouTubeItemRoutes(
    val open: (YtFeedItem) -> Unit,
    val download: ((YtFeedItem) -> Unit)?,
    val itemOf: (CanonicalEntity) -> YtFeedItem?,
)

/**
 * The signed-in YouTube Music library's playlists, albums and artists; a tap opens the item's page. Not [signedIn] it
 * holds the albums and artists with a heart or stars, which are kept here.
 */
internal fun youtubeMusicLibrarySource(label: String, graph: AppGraph, routes: YouTubeItemRoutes, signedIn: Boolean): LibrarySource {
    val library = YouTubeMusicLibrary(graph, routes)
    return LibrarySource(
        AppSource.YouTubeMusic.key,
        AppSource.YouTubeMusic.icon,
        label,
        setOfNotNull(SearchKind.Playlists.takeIf { signedIn }, SearchKind.Albums, SearchKind.Artists),
        withMarked = { kind -> if (signedIn) library.withMarked(kind) else null },
    ) { kind -> if (signedIn) library.saved(kind) else library.marked(kind) }
}

/** Whether these marks give a heart or stars to an album or artist of YouTube. */
internal fun Map<String, ItemMark>.holdYouTubeCollections(): Boolean =
    markedYouTube(MediaEntityType.Album).isNotEmpty() || markedYouTube(MediaEntityType.Artist).isNotEmpty()

private fun Map<String, ItemMark>.markedYouTube(type: MediaEntityType): List<MediaUri> = mapNotNull { (key, mark) ->
    SourceMarks.uriOf(key)?.takeIf { (mark.liked || mark.rating > 0) && it.sourceType == YouTubeSource.SOURCE_TYPE && it.entityType == type }
}

private class YouTubeMusicLibrary(private val graph: AppGraph, private val routes: YouTubeItemRoutes) {
    fun saved(kind: SearchKind): LibraryLoad {
        val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTubeMusic.key))
        val items = youtubePaged { graph.engines.extractMusicLibrary(it, log) }
        return savedLibrary(graph.playHistory?.screenCache, "library:youtube", YtFeedItemsCodec, log, items) { all ->
            all.filter { it.isOf(kind) }.map { hit(it, kind) }
        }
    }

    fun marked(kind: SearchKind): LibraryLoad = liveLibrary(flow { emit(beside(kind, emptyList())) })

    fun withMarked(kind: SearchKind): LibraryLoad {
        val library = saved(kind)
        return LibraryLoad(
            saved = { null },
            fresh = flow {
                var last = emptyList<SearchHit>()
                var failure: Throwable? = null
                library.fresh.catch { failure = it }.collect {
                    last = it
                    emit(it)
                }
                emit(last + beside(kind, last))
                failure?.let { throw it }
            },
        )
    }

    /** The marked items of [kind] that are not among [listed]. */
    private suspend fun beside(kind: SearchKind, listed: List<SearchHit>): List<SearchHit> {
        val type = kind.entityType() ?: return emptyList()
        val here = listed.mapTo(HashSet()) { it.rated }
        val uris = graph.marks.all().markedYouTube(type).filter { it !in here }
        val albums = if (type == MediaEntityType.Album) albumsOf(graph, uris) else emptyList()
        val artists = if (type == MediaEntityType.Artist) artistsOf(graph, uris) else emptyList()
        return albums.mapNotNull { album -> routes.itemOf(album)?.let { hit(it, kind, album.artists.joinToString(", ") { by -> by.name }) } } +
            artists.mapNotNull { artist -> routes.itemOf(artist)?.let { hit(it, kind) } }
    }

    private fun hit(item: YtFeedItem, kind: SearchKind, subtitle: String = listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · ")) = SearchHit(
        "y:${item.kind}:${item.id}",
        kind,
        AppSource.YouTubeMusic.key,
        item.title,
        subtitle,
        item.thumbs.largestThumbUrl(),
        round = kind == SearchKind.Artists,
        menu = youtubeMenu(graph, item, routes.download),
        rated = item.markUri(),
    ) { routes.open(item) }
}

private fun SearchKind.entityType(): MediaEntityType? = when (this) {
    SearchKind.Albums -> MediaEntityType.Album
    SearchKind.Artists -> MediaEntityType.Artist
    else -> null
}

private fun YtFeedItem.isOf(kind: SearchKind): Boolean = when (kind) {
    SearchKind.Playlists -> this.kind == YtFeedItem.KIND_PLAYLIST && !album
    SearchKind.Albums -> this.kind == YtFeedItem.KIND_PLAYLIST && album
    SearchKind.Artists -> this.kind == YtFeedItem.KIND_CHANNEL
    else -> false
}
