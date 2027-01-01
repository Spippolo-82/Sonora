package io.sonora.source.server

import io.sonora.core.model.LyricLine
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerDownload
import io.sonora.core.spi.server.ServerGenre
import io.sonora.core.spi.server.ServerPlayQueue
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerProtocol
import io.sonora.core.spi.server.ServerSearchResults
import io.sonora.core.spi.server.ServerSmartPlaylists
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerStream
import io.sonora.core.spi.server.SongSort
import kmphttp.KmpHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A Navidrome server: its native API where `/auth/login` answers as Navidrome's, OpenSubsonic's `/rest` otherwise
 * (a reverse proxy that passes only `/rest`, an older server). Settled at the first call that signs in; a network
 * failure settles nothing, so the next call looks again.
 */
internal class NavidromeClient(
    override val account: ServerAccount,
    private val native: MusicServer,
    private val fallback: MusicServer,
) : MusicServer {
    constructor(account: ServerAccount, http: KmpHttpClient = serverHttp, streamKbps: () -> Int = { 0 }) :
        this(account, NavidromeServer(account, http, streamKbps), SubsonicServer(account, http, streamKbps))

    private val mutex = Mutex()
    private var chosen: MusicServer? = null

    /** The client settled on, or the native one until then for what is read before signing in. */
    private val current: MusicServer get() = chosen ?: native

    private suspend fun server(): MusicServer = chosen ?: mutex.withLock { chosen ?: settle().also { chosen = it } }

    private suspend fun settle(): MusicServer = try {
        native.signIn()
        native
    } catch (e: CancellationException) {
        throw e
    } catch (e: NativeApiUnavailableException) {
        signInFallback(e)
    } catch (e: ServerAuthException) {
        // A proxy guarding only the web UI's paths refuses /auth/login: Subsonic's own check tells bad credentials.
        signInFallback(e)
    }

    private suspend fun signInFallback(nativeFailure: Exception): MusicServer {
        try {
            fallback.signIn()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.addSuppressed(nativeFailure)
            throw e
        }
        return fallback
    }

    /** The client settled on, signing in first if needed. */
    internal suspend fun settled(): MusicServer = server()

    override val protocol: ServerProtocol?
        get() = when (chosen) {
            null -> null
            native -> ServerProtocol.Native
            else -> ServerProtocol.OpenSubsonic
        }

    override val albumSorts: List<AlbumSort> get() = current.albumSorts
    override val listsAlbumArtists: Boolean get() = current.listsAlbumArtists
    override val starsArtists: Boolean get() = current.starsArtists
    override val starsAlbums: Boolean get() = current.starsAlbums
    override val starsSongs: Boolean get() = current.starsSongs
    override val ratesItems: Boolean get() = current.ratesItems
    override val songSorts: List<SongSort> get() = current.songSorts
    override val filtersAlbums: Boolean get() = current.filtersAlbums
    override val smartPlaylists: ServerSmartPlaylists? get() = current.smartPlaylists
    override val keepsPlayQueue: Boolean get() = current.keepsPlayQueue

    override fun songIdOf(uri: String): String? = current.songIdOf(uri)

    override suspend fun signIn() {
        server()
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> = server().albums(sort, start, count)

    override suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> =
        server().albums(sort, filter, start, count)

    override suspend fun artists(): List<ServerArtist> = server().artists()

    override suspend fun albumArtists(): List<ServerArtist> = server().albumArtists()

    override suspend fun starredArtists(): List<ServerArtist> = server().starredArtists()

    override suspend fun isArtistStarred(artistId: String): Boolean = server().isArtistStarred(artistId)

    override suspend fun setArtistStarred(artistId: String, starred: Boolean) = server().setArtistStarred(artistId, starred)

    override suspend fun isAlbumStarred(albumId: String): Boolean = server().isAlbumStarred(albumId)

    override suspend fun setAlbumStarred(albumId: String, starred: Boolean) = server().setAlbumStarred(albumId, starred)

    override suspend fun rating(kind: RatedKind, id: String): Int? = server().rating(kind, id)

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) = server().setRating(kind, id, stars)

    override suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> =
        server().songs(sort, filter, start, count)

    override suspend fun genres(): List<ServerGenre> = server().genres()

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> = server().artistAlbums(artistId)

    override suspend fun albumSongs(albumId: String): List<ServerSong> = server().albumSongs(albumId)

    override suspend fun playlists(): List<ServerPlaylist> = server().playlists()

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> = server().playlistSongs(playlistId)

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist = server().createPlaylist(name, songIds)

    override suspend fun renamePlaylist(playlistId: String, name: String) = server().renamePlaylist(playlistId, name)

    override suspend fun deletePlaylist(playlistId: String) = server().deletePlaylist(playlistId)

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) = server().addToPlaylist(playlistId, songIds)

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) =
        server().removeFromPlaylist(playlistId, positions)

    override suspend fun search(text: String): ServerSearchResults = server().search(text)

    override suspend fun coverUrl(coverId: String, size: Int): String = server().coverUrl(coverId, size)

    override suspend fun streams(songs: List<ServerSong>): List<ServerStream> = server().streams(songs)

    override suspend fun lyrics(songId: String): List<LyricLine>? = server().lyrics(songId)

    override suspend fun transcodedStream(songId: String): String? = server().transcodedStream(songId)

    override suspend fun isStarred(songId: String): Boolean = server().isStarred(songId)

    override suspend fun setStarred(songId: String, starred: Boolean) = server().setStarred(songId, starred)

    override suspend fun scrobble(songId: String, submission: Boolean) = server().scrobble(songId, submission)

    override suspend fun artistInfo(artistId: String): ArtistInfo = server().artistInfo(artistId)

    override suspend fun downloadFile(songId: String): ServerDownload = server().downloadFile(songId)

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> = server().similarSongs(songId, count)

    override suspend fun playQueue(): ServerPlayQueue? = server().playQueue()

    override suspend fun song(songId: String): ServerSong? = server().song(songId)

    override suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) =
        server().savePlayQueue(songIds, currentId, positionMs)
}
