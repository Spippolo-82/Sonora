package io.sonora.ui.library

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.search.playServerSongs
import io.sonora.ui.server.canonicalTrack
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SERVER_PAGE
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.ServerArtistsCodec
import io.ymusic.ui.ServerPlaylistsCodec
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.ServerSongsCodec
import io.ymusic.ui.ShelfCodec
import io.ymusic.ui.YtFeedItemsCodec
import io.ymusic.ui.icon
import io.ymusic.ui.largestThumbUrl
import io.ymusic.ui.librarySaveKey
import io.ymusic.ui.playhistory.ScreenCache
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.n_songs
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString

/** A kind listed over the network: [models] saved under [key] once complete, shown as [hits] at once next time. */
internal fun <M> savedLibrary(
    cache: ScreenCache?,
    key: String,
    codec: ShelfCodec<List<M>>,
    log: Logger?,
    models: Flow<List<M>>,
    hits: suspend (List<M>) -> List<SearchHit>,
) = LibraryLoad(
    saved = {
        try {
            cache?.read(key)?.let { codec.decode(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "saved library $key could not be read", e)
            null
        }?.let { hits(it) }
    },
    fresh = flow {
        var last = emptyList<M>()
        models.collect {
            last = it
            emit(hits(it))
        }
        try {
            val text = codec.encode(last)
            // Android cannot read back a row bigger than its 2 MB cursor window.
            if (text.length <= MAX_SAVED_LIBRARY_CHARS) cache?.write(key, text) else cache?.remove(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "library $key could not be saved", e)
        }
    },
)

/** The active server's playlists, albums, artists and songs; albums and songs arrive a page at a time. */
internal fun serverLibrarySource(
    key: String,
    label: String,
    server: MusicServer,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    scope: CoroutineScope,
    onReveal: (ServerReveal) -> Unit,
): LibrarySource = LibrarySource(key, server.account.kind.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    suspend fun cover(id: String?) = id?.let { runCatching { server.coverUrl(it, 200) }.getOrNull() }
    val cache = graph.playHistory?.screenCache
    val log = graph.logger?.fork("merged-library", mapOf("source" to key))
    val saveKey = librarySaveKey(server.account.id, kind)
    fun <M> paged(page: suspend (start: Int) -> List<M>): Flow<List<M>> = flow {
        val all = mutableListOf<M>()
        while (true) {
            val next = page(all.size)
            all += next
            emit(all.toList())
            if (next.size < SERVER_PAGE) break
        }
    }
    when (kind) {
        SearchKind.Playlists -> savedLibrary(cache, saveKey, ServerPlaylistsCodec, log, flow { emit(server.playlists()) }) { playlists ->
            playlists.map { playlist ->
                SearchHit(
                    "$key:p:${playlist.id}",
                    SearchKind.Playlists,
                    key,
                    playlist.name,
                    getPluralString(Res.plurals.n_songs, playlist.songCount, playlist.songCount),
                    null,
                ) { onReveal(ServerReveal.Playlist(playlist)) }
            }
        }
        SearchKind.Albums -> savedLibrary(cache, saveKey, ServerAlbumsCodec, log, paged { server.albums(AlbumSort.Name, start = it, count = SERVER_PAGE) }) { albums ->
            albums.map { album ->
                SearchHit("$key:a:${album.id}", SearchKind.Albums, key, album.name, album.artist, cover(album.coverId)) {
                    onReveal(ServerReveal.Album(album))
                }
            }
        }
        SearchKind.Artists -> savedLibrary(cache, saveKey, ServerArtistsCodec, log, flow { emit(server.albumArtists()) }) { artists ->
            artists.map { artist ->
                SearchHit("$key:r:${artist.id}", SearchKind.Artists, key, artist.name, null, cover(artist.coverId), round = true) {
                    onReveal(ServerReveal.Artist(artist))
                }
            }
        }
        SearchKind.Songs -> savedLibrary(
            cache,
            saveKey,
            ServerSongsCodec,
            log,
            paged { server.songs(SongSort.Title, LibraryFilter(), start = it, count = SERVER_PAGE) },
        ) { songs ->
            songs.mapIndexed { index, song ->
                SearchHit(
                    "$key:s:${song.id}",
                    SearchKind.Songs,
                    key,
                    song.title,
                    listOfNotNull(song.artist, song.album).joinToString(" · "),
                    cover(song.coverId),
                    entity = song.canonicalTrack(server.account),
                    track = LibraryTrack.Server(server, song),
                ) {
                    scope.launch { playServerSongs(server, songs, index, graph, coordinator) }
                }
            }
        }
        else -> liveLibrary(flow { emit(emptyList()) })
    }
}

/** The signed-in YouTube Music library's playlists, albums and artists; a tap opens the item's page. */
internal fun youtubeLibrarySource(label: String, graph: AppGraph, onOpen: (YtFeedItem) -> Unit): LibrarySource =
    LibrarySource(AppSource.YouTube.key, AppSource.YouTube.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists)) { kind ->
        val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTube.key))
        val items = flow {
            emit(graph.engines.extractMusicLibrary(logger = log).sections.flatMap { it.items }.distinctBy { it.kind + it.id })
        }
        savedLibrary(graph.playHistory?.screenCache, "library:youtube", YtFeedItemsCodec, log, items) { all ->
            all.filter { item ->
                when (kind) {
                    SearchKind.Playlists -> item.kind == YtFeedItem.KIND_PLAYLIST && !item.album
                    SearchKind.Albums -> item.kind == YtFeedItem.KIND_PLAYLIST && item.album
                    SearchKind.Artists -> item.kind == YtFeedItem.KIND_CHANNEL
                    else -> false
                }
            }.map { item ->
                SearchHit(
                    "y:${item.kind}:${item.id}",
                    kind,
                    AppSource.YouTube.key,
                    item.title,
                    listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                    item.thumbs.largestThumbUrl(),
                    round = kind == SearchKind.Artists,
                ) { onOpen(item) }
            }
        }
    }

private const val MAX_SAVED_LIBRARY_CHARS = 600_000
