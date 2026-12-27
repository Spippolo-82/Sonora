package io.sonora.ui.library

import io.sonora.core.model.MediaEntityType
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.search.playServerSongs
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractAccountLibrary
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SERVER_PAGE
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.YtFeedItemsCodec
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.largestThumbUrl
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_liked_videos
import io.ymusic.ui.resources.account_subscriptions
import io.ymusic.ui.resources.account_watch_later
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.library_extra_all_artists
import io.ymusic.ui.resources.library_extra_history
import io.ymusic.ui.resources.library_favorite_added
import io.ymusic.ui.resources.library_favorite_removed
import io.ymusic.ui.resources.library_tab_genres
import io.ymusic.ui.resources.library_tab_playlists
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.toYtMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString

/** A server list read [SERVER_PAGE] items at a time, emitting what it holds after each page. */
internal fun <M> serverPaged(page: suspend (start: Int) -> List<M>): Flow<List<M>> = flow {
    val all = mutableListOf<M>()
    while (true) {
        val next = page(all.size)
        all += next
        emit(all.toList())
        if (next.size < SERVER_PAGE) break
    }
}

/** A server's albums, artists and songs as the Library's rows. */
internal class ServerHits(
    val key: String,
    val server: MusicServer,
    private val graph: AppGraph,
    private val coordinator: PlaybackCoordinator,
    private val scope: CoroutineScope,
    val onReveal: (ServerReveal) -> Unit,
) {
    private suspend fun cover(id: String?): String? = try {
        id?.let { server.coverUrl(it, 200) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        graph.logger?.fork("merged-library")?.log(Logger.Level.INFO, "a server gave no cover address", e)
        null
    }

    suspend fun albums(albums: List<ServerAlbum>): List<SearchHit> = albums.map { album ->
        val menu = HitMenu(
            items = { ServerOffline.queue(server, server.albumSongs(album.id), 0, graph.downloads).first },
            download = { ServerOffline.download(it, server, server.albumSongs(album.id)) },
            entries = listOfNotNull(
                album.artistId?.let { id ->
                    HitMenuEntry(Res.string.menu_go_to_artist, MenuIcons.GoToArtist) {
                        onReveal(ServerReveal.Artist(ServerArtist(id, album.artist.orEmpty(), null)))
                        null
                    }
                },
                favoriteEntry(MediaEntityType.Album, album.id, album.starred).takeIf { server.starsAlbums },
            ),
            server = server,
            share = { it.album(album) },
        )
        SearchHit(
            "$key:a:${album.id}",
            SearchKind.Albums,
            key,
            album.name,
            album.artist,
            cover(album.coverId),
            menu = menu,
            addedAt = album.addedAt,
            year = album.year,
            plays = album.playCount,
            rated = ServerSource.uri(server.account, MediaEntityType.Album, album.id),
            stars = album.rating,
        ) {
            onReveal(ServerReveal.Album(album))
        }
    }

    /** [listed] is what the list said; the server is asked again on the tap, so a stale list cannot undo the wish. */
    private fun favoriteEntry(type: MediaEntityType, id: String, listed: Boolean) =
        HitMenuEntry(if (listed) Res.string.favorite_remove else Res.string.favorite_add, if (listed) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder) {
            val uri = ServerSource.uri(server.account, type, id)
            val on = !(graph.marks.likedNow(uri) ?: listed)
            coordinator.setLiked(uri, on)
            if (on) Res.string.library_favorite_added else Res.string.library_favorite_removed
        }

    suspend fun artists(artists: List<ServerArtist>): List<SearchHit> {
        val starred = if (!server.starsArtists) {
            null
        } else {
            try {
                server.starredArtists().mapTo(HashSet()) { it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, "the favorite artists failed to load; their menus offer no favorite", e)
                null
            }
        }
        return artists.map { artist -> artistHit(artist, starred) }
    }

    private suspend fun artistHit(artist: ServerArtist, starred: Set<String>?): SearchHit {
        val songs: suspend () -> List<ServerSong> = { server.artistAlbums(artist.id).flatMap { server.albumSongs(it.id) } }
        val menu = HitMenu(
            items = { ServerOffline.queue(server, songs(), 0, graph.downloads).first },
            download = { ServerOffline.download(it, server, songs()) },
            entries = listOfNotNull(
                HitMenuEntry(Res.string.menu_start_radio, MenuIcons.Radio) {
                    val seed = songs().firstOrNull()
                    if (seed != null && coordinator.startRadio(ServerSource.uri(server.account, MediaEntityType.Track, seed.id))) null else Res.string.mix_empty
                },
                starred?.let { favoriteEntry(MediaEntityType.Artist, artist.id, artist.id in it) },
            ),
            server = server,
            share = { it.artist(artist, null) },
        )
        return SearchHit("$key:r:${artist.id}", SearchKind.Artists, key, artist.name, null, cover(artist.coverId), round = true, menu = menu) {
            onReveal(ServerReveal.Artist(artist))
        }
    }

    suspend fun songs(songs: List<ServerSong>): List<SearchHit> = songs.mapIndexed { index, song ->
        SearchHit(
            "$key:s:${song.id}",
            SearchKind.Songs,
            key,
            song.title,
            listOfNotNull(song.artist, song.album).joinToString(" · "),
            cover(song.coverId),
            entity = song.canonicalTrack(server.account),
            track = LibraryTrack.Server(server, song, onReveal),
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            addedAt = song.addedAt,
            year = song.year,
            plays = song.playCount,
            rated = ServerSource.uri(server.account, MediaEntityType.Track, song.id),
            stars = song.rating,
        ) {
            scope.launch { playServerSongs(server, songs, index, graph, coordinator) }
        }
    }
}

/** [kind] narrowed to the favorites, where the server can narrow it. */
internal fun serverFavorites(hits: ServerHits, kind: SearchKind): LibraryLoad? {
    val server = hits.server
    val starred = LibraryFilter(starred = true)
    return when {
        kind == SearchKind.Songs && server.songSorts.isNotEmpty() ->
            liveLibrary(flow { serverPaged { server.songs(SongSort.Title, starred, start = it, count = SERVER_PAGE) }.collect { emit(hits.songs(it)) } })
        kind == SearchKind.Albums && server.filtersAlbums ->
            liveLibrary(flow { serverPaged { server.albums(AlbumSort.Name, starred, start = it, count = SERVER_PAGE) }.collect { emit(hits.albums(it)) } })
        kind == SearchKind.Artists && server.starsArtists -> liveLibrary(flow { emit(hits.artists(server.starredArtists())) })
        else -> null
    }
}

/** Every artist of the server (its Artists tab lists the album artists), the server's genres, one opening its albums and songs on the server's page, and the songs played last. */
internal fun serverLibraryExtras(hits: ServerHits) = listOfNotNull(
    LibraryExtra("server.artists", Res.string.library_extra_all_artists, SearchKind.Artists) {
        liveLibrary(flow { emit(hits.artists(hits.server.artists())) })
    },
    LibraryExtra("server.recent", Res.string.lib_recently_played, SearchKind.Songs, ordered = true) {
        liveLibrary(flow { emit(hits.songs(hits.server.songs(SongSort.RecentlyPlayed, LibraryFilter(), start = 0, count = SERVER_PAGE))) })
    }.takeIf { SongSort.RecentlyPlayed in hits.server.songSorts },
    LibraryExtra("server.genres", Res.string.library_tab_genres, SearchKind.Albums) {
        liveLibrary(flow {
            emit(
                hits.server.genres().map { genre ->
                    val counts = listOfNotNull(
                        genre.albumCount?.let { getPluralString(Res.plurals.n_albums, it, it) },
                        genre.songCount?.let { getPluralString(Res.plurals.n_songs, it, it) },
                    ).joinToString(" · ")
                    SearchHit("${hits.key}:g:${genre.id}", SearchKind.Albums, hits.key, genre.name, counts, null, icon = Symbols.Default.Category) {
                        hits.onReveal(ServerReveal.Genre(genre))
                    }
                },
            )
        })
    },
)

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

/** The account's watch history, liked videos, Watch later, playlists and subscribed channels, in YouTube's order. */
internal fun youtubeLibraryExtras(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onOpen: (YtFeedItem) -> Unit,
    onDownload: ((YtFeedItem) -> Unit)?,
): List<LibraryExtra> {
    fun extra(id: String, label: org.jetbrains.compose.resources.StringResource, wanted: String, page: suspend (Logger?, String?) -> YtFeedPage): LibraryExtra {
        val shape = when (wanted) {
            YtFeedItem.KIND_CHANNEL -> SearchKind.Artists
            YtFeedItem.KIND_PLAYLIST -> SearchKind.Playlists
            else -> SearchKind.Videos
        }
        return LibraryExtra("youtube.$id", label, shape, ordered = true) {
            val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTube.key, "list" to id))
            val items = youtubePaged { page(log, it) }.map { all -> all.filter { it.kind == wanted } }
            savedLibrary(graph.playHistory?.screenCache, "library:youtube:$id", YtFeedItemsCodec, log, items) { all ->
                all.map { item ->
                    SearchHit(
                        "y:$id:${item.id}",
                        shape,
                        AppSource.YouTube.key,
                        item.title,
                        listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                        item.thumbs.largestThumbUrl(),
                        round = shape == SearchKind.Artists,
                        menu = youtubeMenu(graph, item, onDownload),
                    ) { if (item.kind == YtFeedItem.KIND_VIDEO) coordinator.playNow(item) else onOpen(item) }
                }
            }
        }
    }
    return listOf(
        extra("history", Res.string.library_extra_history, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractChannelDetail("/feed/history", next, log) },
        extra("liked", Res.string.account_liked_videos, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractPlaylistDetail("/playlist?list=LL", next, log) },
        extra("later", Res.string.account_watch_later, YtFeedItem.KIND_VIDEO) { log, next -> graph.engines.extractPlaylistDetail("/playlist?list=WL", next, log) },
        extra("playlists", Res.string.library_tab_playlists, YtFeedItem.KIND_PLAYLIST) { log, next ->
            graph.engines.extractAccountLibrary(continuation = next, logger = log)
        },
        extra("subscriptions", Res.string.account_subscriptions, YtFeedItem.KIND_CHANNEL) { log, next ->
            graph.engines.extractChannelDetail("/feed/subscriptions", next, log)
        },
    )
}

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
