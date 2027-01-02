package io.sonora.ui.library

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.playback.canStartRadio
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.capability
import io.sonora.ui.sources.OtherSource
import io.sonora.ui.sources.pages.artistAndAlbum
import io.sonora.ui.sources.pages.artistNames
import io.sonora.ui.sources.pages.everyPage
import io.sonora.ui.sources.pages.keepsFiles
import io.sonora.ui.sources.pages.playlistEdit
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ShelfCodec
import io.ymusic.ui.librarySaveKey
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.server.ServerOffline
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getPluralString

/**
 * What [other] offers of a library, as the merged Library lists it: its albums, artists and songs a page at a time and
 * its playlists; a kind it does not offer has no tab. Null when it offers none. [open] shows an item's page, [play]
 * a list of songs from one of them.
 */
internal fun sourceLibrary(
    other: OtherSource,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    edits: LibraryPlaylistEdits,
    open: (CanonicalEntity) -> Unit,
    play: (List<CanonicalTrack>, Int) -> Unit,
): LibrarySource? {
    val browse = other.source.capability<LibraryBrowsableCapability>()
    val lists = other.source.capability<PlaylistReadCapability>()
    val kinds = setOfNotNull(
        SearchKind.Playlists.takeIf { lists != null },
        SearchKind.Albums.takeIf { browse != null },
        SearchKind.Artists.takeIf { browse != null },
        SearchKind.Songs.takeIf { browse != null },
    )
    if (kinds.isEmpty()) return null
    val hits = SourceHits(other, graph, coordinator, edits, browse, lists, open, play)
    return LibrarySource(other.key, other.icon, other.name, kinds, edits = edits) { kind ->
        when {
            kind == SearchKind.Playlists && lists != null -> hits.saved(kind, CanonicalPlaylist.serializer(), flow { emit(lists.playlists()) }) { all -> all.map { hits.playlist(it) } }
            kind == SearchKind.Albums && browse != null -> hits.saved(kind, CanonicalAlbum.serializer(), everyPage(browse::albums)) { all -> all.map(hits::album) }
            kind == SearchKind.Artists && browse != null -> hits.saved(kind, CanonicalArtist.serializer(), everyPage(browse::artists)) { all -> all.map { hits.artist(it) } }
            kind == SearchKind.Songs && browse != null -> hits.saved(kind, CanonicalTrack.serializer(), everyPage(browse::tracks), hits::songs)
            else -> liveLibrary(flow { emit(emptyList()) })
        }
    }
}

private val EntityJson = Json { ignoreUnknownKeys = true }

/** One source's entities as the Library's rows. */
private class SourceHits(
    private val other: OtherSource,
    private val graph: AppGraph,
    private val coordinator: PlaybackCoordinator,
    private val edits: LibraryPlaylistEdits,
    private val browse: LibraryBrowsableCapability?,
    private val lists: PlaylistReadCapability?,
    private val open: (CanonicalEntity) -> Unit,
    private val play: (List<CanonicalTrack>, Int) -> Unit,
) {
    private val key = other.key

    fun <M> saved(kind: SearchKind, serializer: KSerializer<M>, models: Flow<List<M>>, hits: suspend (List<M>) -> List<SearchHit>): LibraryLoad {
        val list = ListSerializer(serializer)
        val codec = ShelfCodec<List<M>>({ EntityJson.encodeToString(list, it) }, { EntityJson.decodeFromString(list, it) })
        val log = graph.logger?.fork("merged-library", mapOf("source" to key))
        return savedLibrary(graph.playHistory?.screenCache, librarySaveKey(key, kind), codec, log, models, hits)
    }

    fun album(album: CanonicalAlbum): SearchHit {
        val artist = album.artists.firstOrNull()
        return SearchHit(
            "$key:a:${album.uri}",
            SearchKind.Albums,
            key,
            album.title,
            album.artists.joinToString(", ") { it.name }.ifEmpty { null },
            album.artworkUrl,
            menu = menu(
                album,
                listOfNotNull(artist?.uri?.let { uri -> HitMenuEntry(Res.string.menu_go_to_artist, MenuIcons.GoToArtist) { told { open(CanonicalArtist(uri, artist.name)) } } }),
            ) { browse?.albumTracks(album.uri).orEmpty() },
            year = album.year,
            rated = album.uri,
            liked = album.favorite,
            stars = album.rating,
        ) { open(album) }
    }

    suspend fun artist(artist: CanonicalArtist): SearchHit {
        val songs: suspend () -> List<CanonicalTrack> = { browse?.run { artistAlbums(artist.uri).flatMap { albumTracks(it.uri) } }.orEmpty() }
        val radio = HitMenuEntry(Res.string.menu_start_radio, MenuIcons.Radio) {
            val seed = songs().firstOrNull()
            if (seed != null && coordinator.startRadio(seed.uri)) null else Res.string.mix_empty
        }
        return SearchHit(
            "$key:r:${artist.uri}",
            SearchKind.Artists,
            key,
            artist.name,
            artist.albumCount?.let { getPluralString(Res.plurals.n_albums, it, it) },
            artist.artworkUrl,
            round = true,
            menu = menu(artist, listOfNotNull(radio.takeIf { graph.core.sources.canStartRadio(artist.uri) }), songs),
            rated = artist.uri,
            liked = artist.favorite,
            stars = artist.rating,
        ) { open(artist) }
    }

    suspend fun playlist(playlist: CanonicalPlaylist): SearchHit = SearchHit(
        "$key:p:${playlist.uri}",
        SearchKind.Playlists,
        key,
        playlist.name,
        playlist.trackCount?.let { getPluralString(Res.plurals.n_songs, it, it) },
        playlist.artworkUrl,
        menu = menu(playlist, playlistEdit(graph.core.sources, playlist)?.let(edits::entries).orEmpty()) { lists?.playlistTracks(playlist.uri).orEmpty() },
    ) { open(playlist) }

    fun songs(tracks: List<CanonicalTrack>): List<SearchHit> = tracks.mapIndexed { index, track ->
        SearchHit(
            "$key:s:${track.uri}",
            SearchKind.Songs,
            key,
            track.title,
            track.artistAndAlbum(),
            track.artworkUrl,
            entity = track,
            track = LibraryTrack.Source(track, open),
            artist = track.artistNames(),
            album = track.album?.title,
            durationMs = track.durationMs,
            year = track.year,
            rated = track.uri,
        ) { play(tracks, index) }
    }

    private fun menu(entity: CanonicalEntity, entries: List<HitMenuEntry>, songs: suspend () -> List<CanonicalTrack>) = HitMenu(
        items = { graph.tracks.queue(songs()).first },
        download = if (graph.core.sources.keepsFiles(entity.uri)) ({ ServerOffline.downloadTracks(it, songs()) }) else null,
        entries = entries,
    )

    private fun told(block: () -> Unit): Nothing? {
        block()
        return null
    }
}
