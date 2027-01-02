package io.ymusic.android

import android.net.Uri
import androidx.media3.common.MediaItem
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.Page
import io.sonora.core.spi.PageRequest
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.has
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.auto.AutoSources
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.getString

/** Builds the tree's rows, so that a source's pages look like every other page. */
internal interface AutoRows {
    fun page(id: String, title: String, subtitle: String? = null, artUrl: String? = null, group: String? = null, grid: Boolean = false): MediaItem

    fun song(id: String, track: CanonicalTrack, group: String? = null): MediaItem
}

/**
 * Android Auto's pages of a source that has no tab of its own: Albums, Artists, Playlists and Songs, each there only
 * where the source declares it. Ids: `src:<type>/<instance>[/<page>]` for the source and its pages, `src:` and the
 * entity's uri for an album, artist or playlist, `srcsong:<container>/<track uri>`, both encoded, for a song.
 */
internal class AutoSourcePages(private val graph: AppGraph, private val on: AutoSources, private val rows: AutoRows) {
    private val lists = object : LinkedHashMap<String, List<CanonicalTrack>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<CanonicalTrack>>?) = size > LISTS_MAX
    }

    private val sources: List<MusicSourceExtension>
        get() = on.others().filter { it.has<LibraryBrowsableCapability>() || it.has<PlaylistReadCapability>() }

    fun tabs(): List<String> = sources.map { PREFIX + keyOf(it) }

    fun tab(id: String): MediaItem? = sources.firstOrNull { PREFIX + keyOf(it) == id }?.let { rows.page(id, it.displayName) }

    /** The device's Albums and Artists, which open inside its own tab; none where it has no library. */
    suspend fun devicePages(): List<MediaItem> {
        val device = on.device()?.takeIf { it.has<LibraryBrowsableCapability>() } ?: return emptyList()
        val id = PREFIX + keyOf(device)
        return listOf(
            rows.page("$id/$ALBUMS", getString(Res.string.nd_tab_albums), grid = true),
            rows.page("$id/$ARTISTS", getString(Res.string.nd_tab_artists), grid = true),
        )
    }

    suspend fun children(id: String, page: Int, pageSize: Int): List<MediaItem> {
        MediaUri.parse(id.removePrefix(PREFIX))?.let { return entity(id, it) }
        val source = (sources + listOfNotNull(on.device())).firstOrNull { id == PREFIX + keyOf(it) || id.startsWith(PREFIX + keyOf(it) + "/") } ?: return emptyList()
        val catalog = source.capability<LibraryBrowsableCapability>()
        val playlists = source.capability<PlaylistReadCapability>()
        val request = if (pageSize > 0 && page >= 0) PageRequest(page * pageSize, pageSize.coerceAtMost(PAGE_MAX)) else PageRequest(0, PAGE_MAX)
        return when (id.removePrefix(PREFIX + keyOf(source)).removePrefix("/")) {
            "" -> listOfNotNull(
                catalog?.let { rows.page("$id/$ALBUMS", getString(Res.string.nd_tab_albums), grid = true) },
                catalog?.let { rows.page("$id/$ARTISTS", getString(Res.string.nd_tab_artists), grid = true) },
                playlists?.let { rows.page("$id/$PLAYLISTS", getString(Res.string.nd_tab_playlists)) },
                catalog?.let { rows.page("$id/$TRACKS", getString(Res.string.nd_songs)) },
            )
            ALBUMS -> catalog?.albums(request)?.items.orEmpty().map { it.row() }
            ARTISTS -> catalog?.artists(request)?.items.orEmpty().map { it.row() }
            PLAYLISTS -> if (request.offset > 0) emptyList() else playlists?.playlists().orEmpty().map { it.row() }
            TRACKS -> catalog?.tracks(request).orEmpty(id, request.offset).map { rows.song(songId(id, it), it) }
            else -> emptyList()
        }
    }

    /** Rows that open [albums], of whatever source, the device included. */
    fun albums(albums: List<CanonicalAlbum>): List<MediaItem> = albums.map { it.row() }

    /** As [albums], of artists. */
    fun artists(artists: List<CanonicalArtist>): List<MediaItem> = artists.map { it.row() }

    private suspend fun entity(id: String, uri: MediaUri): List<MediaItem> = when (uri.entityType) {
        MediaEntityType.Artist -> graph.core.sources.offer<LibraryBrowsableCapability>(uri)?.artistAlbums(uri).orEmpty().map { it.row() }.ifEmpty { songs(id) }
        else -> songs(id)
    }

    private suspend fun songs(id: String): List<MediaItem> = tracks(id, fresh = true).map { rows.song(songId(id, it), it) }

    /** The queue a tap on song [id] plays: the list it was shown in, from that song. */
    suspend fun queue(id: String): Pair<List<CanonicalTrack>, Int>? {
        val (container, uri) = parseSongId(id) ?: return null
        val tracks = tracks(container, fresh = false)
        val index = tracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } ?: return null
        return tracks to index
    }

    suspend fun item(id: String): MediaItem? = queue(id)?.let { (tracks, index) -> rows.song(id, tracks[index]) }

    suspend fun playable(id: String): PlayableItem? =
        queue(id)?.let { (tracks, index) -> graph.tracks.queue(listOf(tracks[index])).first.firstOrNull() }

    /** What each of [asked] finds, its groups titled with its name; one that fails is left out. */
    suspend fun search(asked: List<MusicSourceExtension>, query: String): List<MediaItem> = asked.flatMap { source ->
        val search = source.capability<SearchableCapability>() ?: return@flatMap emptyList()
        val found = try {
            search.search(query, setOf(MediaEntityType.Track, MediaEntityType.Album, MediaEntityType.Artist), SEARCH_MAX)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("auto-search", mapOf("source" to source.sourceType))?.log(Logger.Level.WARN, "a search source failed, showing the others", e)
            return@flatMap emptyList()
        }
        val container = "$PREFIX${keyOf(source)}/$SEARCH$query"
        synchronized(this) { lists[container] = found.tracks }
        val songs = "${source.displayName} · ${getString(Res.string.nd_songs)}"
        val albums = "${source.displayName} · ${getString(Res.string.nd_tab_albums)}"
        val artists = "${source.displayName} · ${getString(Res.string.nd_tab_artists)}"
        found.tracks.map { rows.song(songId(container, it), it, songs) } + found.albums.map { it.row(albums) } + found.artists.map { it.row(artists) }
    }

    private suspend fun tracks(container: String, fresh: Boolean): List<CanonicalTrack> {
        if (!fresh) synchronized(this) { lists[container] }?.let { return it }
        val registry = graph.core.sources
        val uri = MediaUri.parse(container.removePrefix(PREFIX))
        val source = registry.activeSources.value.firstOrNull { container.startsWith(PREFIX + keyOf(it) + "/") }
        val page = source?.let { container.removePrefix(PREFIX + keyOf(it) + "/") }.orEmpty()
        val tracks = when {
            uri?.entityType == MediaEntityType.Album -> registry.offer<LibraryBrowsableCapability>(uri)?.albumTracks(uri).orEmpty()
            uri?.entityType == MediaEntityType.Playlist -> registry.offer<PlaylistReadCapability>(uri)?.playlistTracks(uri).orEmpty()
            // A device artist whose songs name no album.
            uri?.entityType == MediaEntityType.Artist && uri.sourceType == LocalSource.SOURCE_TYPE ->
                registry.offer<LibraryBrowsableCapability>(uri)?.tracks(PageRequest(0, Int.MAX_VALUE))?.items.orEmpty().filter { song -> song.artists.any { it.uri == uri } }
            page == TRACKS -> source?.capability<LibraryBrowsableCapability>()?.tracks(PageRequest(0, PAGE_MAX))?.items.orEmpty()
            page.startsWith(SEARCH) ->
                source?.capability<SearchableCapability>()?.search(page.removePrefix(SEARCH), setOf(MediaEntityType.Track), SEARCH_MAX)?.tracks.orEmpty()
            else -> emptyList()
        }
        synchronized(this) { lists[container] = tracks }
        return tracks
    }

    /** The page's songs, joined to the pages served before it as the queue a tap plays. */
    private fun Page<CanonicalTrack>?.orEmpty(container: String, offset: Int): List<CanonicalTrack> {
        val items = this?.items.orEmpty()
        synchronized(this@AutoSourcePages) { lists[container] = lists[container].orEmpty().take(offset) + items }
        return items
    }

    private fun CanonicalAlbum.row(group: String? = null) = rows.page(PREFIX + uri, title, artists.joinToString(", ") { it.name }.ifEmpty { null }, artworkUrl, group)

    private fun CanonicalArtist.row(group: String? = null) = rows.page(PREFIX + uri, name, null, artworkUrl, group, grid = true)

    private fun CanonicalPlaylist.row() = rows.page(PREFIX + uri, name, null, artworkUrl)

    private fun songId(container: String, track: CanonicalTrack) = SONG_PREFIX + Uri.encode(container) + "/" + Uri.encode(track.uri.toString())

    private fun parseSongId(id: String): Pair<String, MediaUri>? {
        val body = id.removePrefix(SONG_PREFIX)
        val uri = MediaUri.parse(Uri.decode(body.substringAfter('/', ""))) ?: return null
        return Uri.decode(body.substringBefore('/')) to uri
    }

    private fun keyOf(source: MusicSourceExtension) = "${source.sourceType}/${Uri.encode(source.id)}"

    companion object {
        const val PREFIX = "src:"
        const val SONG_PREFIX = "srcsong:"

        fun isEntity(id: String, type: MediaEntityType): Boolean = id.startsWith(PREFIX) && MediaUri.parse(id.removePrefix(PREFIX))?.entityType == type

        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val PLAYLISTS = "playlists"
        private const val TRACKS = "tracks"
        private const val SEARCH = "search:"
        private const val LISTS_MAX = 8
        private const val PAGE_MAX = 500
        private const val SEARCH_MAX = 50
    }
}
