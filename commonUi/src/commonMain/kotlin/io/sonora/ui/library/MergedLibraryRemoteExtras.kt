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
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SERVER_PAGE
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.library_extra_all_artists
import io.ymusic.ui.resources.library_tab_genres
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
            liked = album.starred.takeIf { server.starsAlbums },
            stars = album.rating,
        ) {
            onReveal(ServerReveal.Album(album))
        }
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
                graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, "the favorite artists failed to load; they show the hearts kept on the device", e)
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
            ),
            server = server,
            share = { it.artist(artist, null) },
        )
        return SearchHit(
            "$key:r:${artist.id}",
            SearchKind.Artists,
            key,
            artist.name,
            null,
            cover(artist.coverId),
            round = true,
            menu = menu,
            rated = ServerSource.uri(server.account, MediaEntityType.Artist, artist.id),
            liked = starred?.let { artist.id in it },
            stars = artist.rating,
        ) {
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
            liked = song.starred.takeIf { server.starsSongs },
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
        kind == SearchKind.Albums && AlbumSort.Starred in server.albumSorts ->
            liveLibrary(flow { serverPaged { server.albums(AlbumSort.Starred, start = it, count = SERVER_PAGE) }.collect { emit(hits.albums(it)) } })
        kind == SearchKind.Artists && server.starsArtists -> liveLibrary(flow { emit(hits.artists(server.starredArtists())) })
        else -> null
    }
}

/** Every artist of the server (its Artists tab lists the album artists), the server's genres, one opening its albums and songs on the server's page, and the songs played last. */
internal fun serverLibraryExtras(hits: ServerHits) = listOfNotNull(
    LibraryExtra("server.artists", Res.string.library_extra_all_artists, SearchKind.Artists, marked = true) {
        liveLibrary(flow { emit(hits.artists(hits.server.artists())) })
    },
    LibraryExtra("server.recent", Res.string.lib_recently_played, SearchKind.Songs, ordered = true, marked = true) {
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
