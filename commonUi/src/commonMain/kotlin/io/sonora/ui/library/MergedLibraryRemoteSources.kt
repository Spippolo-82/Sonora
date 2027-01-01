package io.sonora.ui.library

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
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
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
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
        withContext(Dispatchers.Default) {
            try {
                cache?.read(key)?.let { codec.decode(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "saved library $key could not be read", e)
                null
            }?.let { hits(it) }
        }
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
    }.flowOn(Dispatchers.Default),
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
    edits: LibraryPlaylistEdits,
): LibrarySource {
    val hits = ServerHits(key, server, graph, coordinator, scope, onReveal)
    return LibrarySource(
        key,
        server.account.kind.icon,
        label,
        setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs),
        extras = serverLibraryExtras(hits),
        favorites = { kind -> serverFavorites(hits, kind) },
        edits = edits,
    ) { kind ->
        val cache = graph.playHistory?.screenCache
        val log = graph.logger?.fork("merged-library", mapOf("source" to key))
        val saveKey = librarySaveKey(server.account.id, kind)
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
                        menu = HitMenu(
                            items = { ServerOffline.queue(server, server.playlistSongs(playlist.id), 0, graph.downloads).first },
                            download = { ServerOffline.download(it, server, server.playlistSongs(playlist.id)) },
                            entries = edits.entries(PlaylistEdit(playlist.name, { server.renamePlaylist(playlist.id, it) }) { server.deletePlaylist(playlist.id) }),
                            server = server,
                            share = { it.playlist(playlist) },
                        ),
                    ) { onReveal(ServerReveal.Playlist(playlist)) }
                }
            }
            SearchKind.Albums ->
                savedLibrary(cache, saveKey, ServerAlbumsCodec, log, serverPaged { server.albums(AlbumSort.Name, start = it, count = SERVER_PAGE) }, hits::albums)
            SearchKind.Artists -> savedLibrary(cache, saveKey, ServerArtistsCodec, log, flow { emit(server.albumArtists()) }, hits::artists)
            SearchKind.Songs -> savedLibrary(
                cache,
                saveKey,
                ServerSongsCodec,
                log,
                serverPaged { server.songs(SongSort.Title, LibraryFilter(), start = it, count = SERVER_PAGE) },
                hits::songs,
            )
            else -> liveLibrary(flow { emit(emptyList()) })
        }
    }
}

/** The signed-in account's own lists on YouTube: history, likes, playlists, subscriptions. */
internal fun youtubeVideoLibrarySource(
    label: String,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onOpen: (YtFeedItem) -> Unit,
    onDownload: ((YtFeedItem) -> Unit)?,
): LibrarySource =
    LibrarySource(
        AppSource.YouTube.key,
        AppSource.YouTube.icon,
        label,
        emptySet(),
        extras = youtubeLibraryExtras(graph, coordinator, onOpen, onDownload),
    ) { liveLibrary(flow { emit(emptyList()) }) }

/** The signed-in YouTube Music library's playlists, albums and artists; a tap opens the item's page. */
internal fun youtubeMusicLibrarySource(
    label: String,
    graph: AppGraph,
    onOpen: (YtFeedItem) -> Unit,
    onDownload: ((YtFeedItem) -> Unit)?,
): LibrarySource =
    LibrarySource(
        AppSource.YouTubeMusic.key,
        AppSource.YouTubeMusic.icon,
        label,
        setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists),
    ) { kind ->
        val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTubeMusic.key))
        val items = youtubePaged { graph.engines.extractMusicLibrary(it, log) }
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
                    AppSource.YouTubeMusic.key,
                    item.title,
                    listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                    item.thumbs.largestThumbUrl(),
                    round = kind == SearchKind.Artists,
                    menu = youtubeMenu(graph, item, onDownload),
                    rated = when (kind) {
                        SearchKind.Albums -> MediaEntityType.Album
                        SearchKind.Artists -> MediaEntityType.Artist
                        else -> null
                    }?.let { YouTubeSource.uri(it, item.id) },
                ) { onOpen(item) }
            }
        }
    }

private const val MAX_SAVED_LIBRARY_CHARS = 600_000
