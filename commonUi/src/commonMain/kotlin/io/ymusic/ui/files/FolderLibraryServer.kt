package io.ymusic.ui.files

import io.sonora.core.model.LrcParser
import io.sonora.core.model.LyricLine
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagTarget
import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import io.ymusic.ui.LocalRadio
import io.ymusic.ui.RadioTraits
import io.ymusic.ui.server.AlbumSort
import io.ymusic.ui.server.ArtistInfo
import io.ymusic.ui.server.LibraryFilter
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.RatedKind
import io.ymusic.ui.server.ServerAccount
import io.ymusic.ui.server.ServerAlbum
import io.ymusic.ui.server.ServerArtist
import io.ymusic.ui.server.ServerGenre
import io.ymusic.ui.server.ServerPlaylist
import io.ymusic.ui.server.ServerSearchResults
import io.ymusic.ui.server.ServerSong
import io.ymusic.ui.server.SongSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import projectcommon.net.ByteRangeFragment
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * A network folder's music as a library: albums, artists, genres and songs come from the tags [FolderLibraries] indexed,
 * playlists, hearts and stars are kept by Sonora, and the files stream straight from the folder.
 */
class FolderLibraryServer(override val account: ServerAccount, private val folder: RemoteFolder) : MusicServer {
    private val randomSeed = Random.nextInt()

    @kotlin.concurrent.Volatile
    private var catalog: FolderCatalog? = null

    override val albumSorts: List<AlbumSort> = listOf(AlbumSort.Recent, AlbumSort.Name, AlbumSort.Artist, AlbumSort.Year, AlbumSort.Random, AlbumSort.Starred)

    override val songSorts: List<SongSort> = listOf(SongSort.Title, SongSort.Artist, SongSort.Album, SongSort.Recent, SongSort.Year, SongSort.Random)

    override val listsAlbumArtists: Boolean get() = true

    override val filtersAlbums: Boolean get() = true

    override val ratesItems: Boolean get() = true

    /** Reads the folder again now, whenever it was last read. */
    fun rescan() {
        if (account.id.isNotEmpty()) FolderLibraries.scan(account.id, folder, force = true)
    }

    /** The tag editor's view of the song [songId]; null where this shell cannot rewrite tags. */
    fun tagTarget(songId: String, editor: TagEditorFeature): TagTarget? =
        if (account.id.isEmpty()) null else FolderTagTarget(account.id, folder, songId, editor)

    override suspend fun signIn() {
        folder.list("")
        if (account.id.isNotEmpty()) FolderLibraries.scan(account.id, folder)
    }

    private suspend fun catalog(): FolderCatalog {
        if (account.id.isNotEmpty()) FolderLibraries.scan(account.id, folder)
        val tracks = if (account.id.isEmpty()) emptyList() else FolderLibraries.tracks(account.id)
        return catalog?.takeIf { it.tracks === tracks } ?: FolderCatalog(tracks).also { catalog = it }
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> = albums(sort, LibraryFilter(), start, count)

    override suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> {
        val c = catalog()
        val all = c.albums.filter { album ->
            (!filter.starred || album.starred) && (filter.genre == null || album.tracks.any { filter.genre.name in genresOf(it) })
        }
        val sorted = when (sort) {
            AlbumSort.Recent -> all.sortedByDescending { it.addedAt }
            AlbumSort.Name -> all.sortedBy { it.name.lowercase() }
            AlbumSort.Artist -> all.sortedWith(compareBy({ it.artist?.lowercase() ?: "￿" }, { it.year ?: 0 }, { it.name.lowercase() }))
            AlbumSort.Year -> all.sortedWith(compareByDescending<FolderAlbum> { it.year ?: 0 }.thenBy { it.name.lowercase() })
            AlbumSort.Random -> all.shuffled(Random(randomSeed))
            AlbumSort.MostPlayed, AlbumSort.Starred -> all.filter { it.starred }.sortedBy { it.name.lowercase() }
        }
        return sorted.drop(start).take(count).map { it.toServer() }
    }

    override suspend fun artists(): List<ServerArtist> = catalog().artists.map { it.toServer() }

    override suspend fun albumArtists(): List<ServerArtist> = catalog().albumArtists.map { it.toServer() }

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> {
        val name = artistId.removePrefix(ARTIST)
        return catalog().albums.filter { album -> album.artist.equals(name, true) || album.tracks.any { it.tags.artist.equals(name, true) } }
            .sortedWith(compareBy({ it.year ?: 0 }, { it.name.lowercase() }))
            .map { it.toServer() }
    }

    override suspend fun albumSongs(albumId: String): List<ServerSong> =
        catalog().albumById[albumId]?.tracks.orEmpty().map { song(it) }

    override suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> {
        val c = catalog()
        val all = c.tracks.filter { t -> (!filter.starred || t.starred) && (filter.genre == null || filter.genre.name in genresOf(t)) }
        val sorted = when (sort) {
            SongSort.Title -> all.sortedBy { titleOf(it).lowercase() }
            SongSort.Artist -> all.sortedWith(compareBy({ it.tags.artist?.lowercase() ?: "￿" }, { albumNameOf(it).lowercase() }, { it.tags.disc ?: 0 }, { it.tags.track ?: 0 }))
            SongSort.Album -> all.sortedWith(compareBy({ albumNameOf(it).lowercase() }, { it.tags.disc ?: 0 }, { it.tags.track ?: 0 }))
            SongSort.Recent -> all.sortedByDescending { it.addedAt }
            SongSort.Year -> all.sortedWith(compareByDescending<IndexedTrack> { it.tags.year ?: 0 }.thenBy { albumNameOf(it).lowercase() })
            else -> all.shuffled(Random(randomSeed))
        }
        return sorted.drop(start).take(count).map { song(it) }
    }

    override suspend fun genres(): List<ServerGenre> {
        val c = catalog()
        val counts = HashMap<String, Int>()
        c.tracks.forEach { t -> genresOf(t).forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        return counts.entries.sortedBy { it.key.lowercase() }.map { (name, songs) ->
            ServerGenre(name, name, songs, c.albums.count { album -> album.tracks.any { name in genresOf(it) } })
        }
    }

    override suspend fun playlists(): List<ServerPlaylist> {
        val c = catalog()
        return FolderLibraries.requireIndex().playlists(account.id).map { p ->
            val tracks = p.paths.mapNotNull { c.byPath[it] }
            ServerPlaylist(p.id, p.name, tracks.size, tracks.sumOf { it.tags.durationMs ?: 0 }, coverId = tracks.firstOrNull { hasCover(it) }?.path)
        }
    }

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> {
        val c = catalog()
        return playlist(playlistId).paths.mapNotNull { c.byPath[it] }.map { song(it) }
    }

    private suspend fun playlist(id: String): FolderPlaylist =
        FolderLibraries.requireIndex().playlists(account.id).firstOrNull { it.id == id } ?: error("folder playlist $id not found")

    @OptIn(ExperimentalTime::class)
    private fun now() = Clock.System.now().toEpochMilliseconds()

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist {
        val playlist = FolderPlaylist("p" + Random.nextLong().toULong().toString(36), name, songIds, now())
        FolderLibraries.requireIndex().savePlaylist(account.id, playlist)
        return ServerPlaylist(playlist.id, name, songIds.size, null)
    }

    override suspend fun renamePlaylist(playlistId: String, name: String) =
        FolderLibraries.requireIndex().savePlaylist(account.id, playlist(playlistId).copy(name = name, updatedAt = now()))

    override suspend fun deletePlaylist(playlistId: String) = FolderLibraries.requireIndex().deletePlaylist(account.id, playlistId)

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        val p = playlist(playlistId)
        FolderLibraries.requireIndex().savePlaylist(account.id, p.copy(paths = p.paths + songIds, updatedAt = now()))
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        val p = playlist(playlistId)
        val drop = positions.toSet()
        FolderLibraries.requireIndex().savePlaylist(account.id, p.copy(paths = p.paths.filterIndexed { i, _ -> i !in drop }, updatedAt = now()))
    }

    override suspend fun search(text: String): ServerSearchResults {
        val q = text.trim().lowercase()
        if (q.isEmpty()) return ServerSearchResults(emptyList(), emptyList(), emptyList())
        val c = catalog()
        val songs = c.tracks.filter { t ->
            titleOf(t).lowercase().contains(q) || t.tags.artist?.lowercase()?.contains(q) == true || albumNameOf(t).lowercase().contains(q)
        }.take(SEARCH_SONGS).map { song(it) }
        val albums = c.albums.filter { it.name.lowercase().contains(q) || it.artist?.lowercase()?.contains(q) == true }.take(SEARCH_OTHERS).map { it.toServer() }
        val artists = c.artists.filter { it.name.lowercase().contains(q) }.take(SEARCH_OTHERS).map { it.toServer() }
        return ServerSearchResults(songs, albums, artists)
    }

    override suspend fun coverUrl(coverId: String, size: Int): String {
        val track = catalog().byPath[coverId]
        val picture = track?.tags?.picture
        return when {
            track?.cover != null -> folder.url(track.cover)
            picture != null -> ByteRangeFragment.url(folder.url(track.path), picture.offset, picture.length)
            else -> folder.url(coverId)
        }
    }

    override suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> = songs.map { song ->
        PlayableItem.LocalMedia(
            uri = folder.url(song.id),
            title = song.title,
            artist = song.artist,
            album = song.album,
            thumbnailUrl = song.coverId?.let { coverUrl(it, COVER_SIZE) },
            durationMs = song.durationMs,
            loudnessGainDb = song.gainDb,
            albumGainDb = song.albumGainDb,
            trackPeak = song.trackPeak,
            albumPeak = song.albumPeak,
        )
    }

    /** The `.lrc` file beside the song, else the lyrics in its tags. */
    override suspend fun lyrics(songId: String): List<LyricLine>? {
        val text = sidecarLyrics(songId) ?: embeddedLyrics(songId) ?: return null
        return LrcParser.parse(text).takeIf { lines -> lines.any { it.text.isNotEmpty() } }
    }

    private suspend fun sidecarLyrics(path: String): String? {
        val dir = path.substringBeforeLast('/', "")
        val wanted = path.substringAfterLast('/').substringBeforeLast('.') + ".lrc"
        val lrc = folder.list(dir).firstOrNull { !it.folder && it.name.equals(wanted, ignoreCase = true) && it.size <= LRC_MAX } ?: return null
        return folder.read(lrc.path, 0, (if (lrc.size > 0) lrc.size else LRC_MAX).toInt()).decodeToString().removePrefix("\uFEFF").takeIf { it.isNotBlank() }
    }

    private suspend fun embeddedLyrics(path: String): String? {
        val track = catalog().byPath[path] ?: return null
        return TagReader.lyrics(path.substringAfterLast('/'), track.size) { offset, length -> folder.read(path, offset, length) }
    }

    override fun songIdOf(uri: String): String? = folder.pathOf(uri)

    override suspend fun isStarred(songId: String): Boolean = catalog().byPath[songId]?.starred == true

    override suspend fun setStarred(songId: String, starred: Boolean) =
        FolderLibraries.updateTrack(account.id, songId) { it.copy(starred = starred) }

    override suspend fun rating(kind: RatedKind, id: String): Int? =
        if (kind == RatedKind.Song) catalog().byPath[id]?.rating?.takeIf { it > 0 } else null

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) {
        if (kind == RatedKind.Song) FolderLibraries.updateTrack(account.id, id) { it.copy(rating = stars.coerceIn(0, 5)) }
    }

    override suspend fun scrobble(songId: String, submission: Boolean) = Unit

    override suspend fun artistInfo(artistId: String): ArtistInfo = ArtistInfo(null, null, emptyList())

    override suspend fun downloadFile(songId: String): ServerFile =
        ServerFile(folder.url(songId), songId.audioExtension().takeIf { it.isNotEmpty() })

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val c = catalog()
        val seed = c.byPath[songId] ?: return c.tracks.shuffled().take(count).map { song(it) }
        val similar = FolderLibraries.similarArtistsOf(seed.tags.artist)
        val now = now()
        val picked = withContext(Dispatchers.Default) {
            LocalRadio.pick(seed, c.tracks, { radioTraits(it) }, { null }, similar, now, count)
        }
        return picked.map { song(it) }
    }

    private fun radioTraits(t: IndexedTrack) =
        RadioTraits(t.path, t.tags.artist, t.tags.genre, albumNameOf(t), t.tags.year)

    override suspend fun song(songId: String): ServerSong? = catalog().byPath[songId]?.let { song(it) }

    private fun song(t: IndexedTrack) = ServerSong(
        id = t.path,
        title = titleOf(t),
        artist = t.tags.artist,
        album = albumNameOf(t),
        albumId = albumIdOf(t),
        durationMs = t.tags.durationMs,
        track = t.tags.track,
        disc = t.tags.disc,
        coverId = t.path.takeIf { hasCover(t) },
        gainDb = t.tags.gainDb,
        artistId = t.tags.artist?.let { ARTIST + it },
        albumGainDb = t.tags.albumGainDb,
        trackPeak = t.tags.trackPeak,
        albumPeak = t.tags.albumPeak,
        genre = t.tags.genre,
        starred = t.starred,
        rating = t.rating.takeIf { it > 0 },
        year = t.tags.year,
        addedAt = t.addedAt,
    )

    private fun FolderAlbum.toServer() = ServerAlbum(
        id = id,
        name = name,
        artist = artist,
        artistId = artist?.let { ARTIST + it },
        year = year,
        songCount = tracks.size,
        coverId = tracks.firstOrNull { hasCover(it) }?.path,
        starred = starred,
    )

    private fun FolderArtist.toServer() = ServerArtist(ARTIST + name, name, albums, coverId)

    internal class FolderAlbum(val id: String, val name: String, val artist: String?, val year: Int?, val addedAt: Long, val tracks: List<IndexedTrack>) {
        val starred: Boolean get() = tracks.isNotEmpty() && tracks.all { it.starred }
    }

    internal class FolderArtist(val name: String, val albums: Int, val coverId: String?)

    /** The albums and artists of one list of tracks, worked out once. */
    internal class FolderCatalog(val tracks: List<IndexedTrack>) {
        val byPath: Map<String, IndexedTrack> = tracks.associateBy { it.path }

        val albums: List<FolderAlbum> = tracks.groupBy { albumIdOf(it) }.map { (id, group) ->
            val sorted = group.sortedWith(compareBy({ it.tags.disc ?: 0 }, { it.tags.track ?: Int.MAX_VALUE }, { it.path }))
            val artist = sorted.firstNotNullOfOrNull { it.tags.albumArtist } ?: sorted.mapNotNull { it.tags.artist }.distinct().singleOrNull()
            FolderAlbum(id, albumNameOf(sorted.first()), artist, sorted.firstNotNullOfOrNull { it.tags.year }, sorted.maxOf { it.addedAt }, sorted)
        }

        val albumById: Map<String, FolderAlbum> = albums.associateBy { it.id }

        val artists: List<FolderArtist> = tracks.filter { it.tags.artist != null }.groupBy { it.tags.artist!!.lowercase() }.map { (_, group) ->
            FolderArtist(group.first().tags.artist!!, group.map { albumIdOf(it) }.distinct().size, group.firstOrNull { hasCover(it) }?.path)
        }.sortedBy { it.name.lowercase() }

        val albumArtists: List<FolderArtist> = albums.filter { it.artist != null }.groupBy { it.artist!!.lowercase() }.map { (_, group) ->
            FolderArtist(group.first().artist!!, group.size, group.firstNotNullOfOrNull { a -> a.tracks.firstOrNull { hasCover(it) }?.path })
        }.sortedBy { it.name.lowercase() }
    }

    internal companion object {
        const val ARTIST = "artist:"
        private const val ALBUM = "album:"
        private const val SEARCH_SONGS = 50
        private const val SEARCH_OTHERS = 20
        private const val LRC_MAX = 1024 * 1024L
        const val COVER_SIZE = 600

        fun hasCover(t: IndexedTrack) = t.cover != null || t.tags.picture != null

        fun fileName(path: String) = path.substringAfterLast('/').substringBeforeLast('.')

        fun parentName(path: String) = path.substringBeforeLast('/', "").substringAfterLast('/')

        fun titleOf(t: IndexedTrack) = t.tags.title ?: fileName(t.path)

        fun albumNameOf(t: IndexedTrack) = t.tags.album ?: parentName(t.path)

        /** An album is its name with its album artist, or with its folder where no album artist is tagged. */
        fun albumIdOf(t: IndexedTrack): String =
            ALBUM + albumNameOf(t).lowercase() + "|" + (t.tags.albumArtist?.lowercase() ?: ("/" + t.path.substringBeforeLast('/', "")))

        fun genresOf(t: IndexedTrack): List<String> =
            t.tags.genre?.split(';', ',', '/')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    }
}
