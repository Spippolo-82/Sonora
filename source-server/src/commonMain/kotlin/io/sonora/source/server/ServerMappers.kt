package io.sonora.source.server

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.model.PlaylistCapabilities
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource

private const val ART_SIZE = 600

/** Maps [MusicServer]'s own items to canonical entities with [server]'s [MediaUri]s. */
internal class ServerMappers(private val server: MusicServer) {
    fun uri(type: MediaEntityType, id: String): MediaUri = ServerSource.uri(server.account, type, id)

    /** The server's own id of [uri], or null for another source's or another entity type's. */
    fun idOf(uri: MediaUri, type: MediaEntityType): String? = uri.entityId.takeIf {
        uri.entityType == type && uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(server.account)
    }

    private suspend fun art(coverId: String?): String? = coverId?.let { server.coverUrl(it, ART_SIZE) }

    private fun artistRef(name: String?, id: String?): ArtistRef? =
        name?.takeIf { it.isNotBlank() }?.let { ArtistRef(it, id?.let { a -> uri(MediaEntityType.Artist, a) }) }

    suspend fun track(song: ServerSong): CanonicalTrack = CanonicalTrack(
        uri = uri(MediaEntityType.Track, song.id),
        title = song.title,
        artists = listOfNotNull(artistRef(song.artist, song.artistId)),
        album = song.album?.takeIf { it.isNotBlank() }?.let { AlbumRef(it, song.albumId?.let { a -> uri(MediaEntityType.Album, a) }) },
        durationMs = song.durationMs,
        trackNumber = song.track,
        discNumber = song.disc,
        year = song.year,
        genres = listOfNotNull(song.genre?.takeIf { it.isNotBlank() }),
        artworkUrl = art(song.coverId),
    )

    suspend fun album(album: ServerAlbum): CanonicalAlbum = CanonicalAlbum(
        uri = uri(MediaEntityType.Album, album.id),
        title = album.name,
        artists = listOfNotNull(artistRef(album.artist, album.artistId)),
        year = album.year,
        trackCount = album.songCount,
        artworkUrl = art(album.coverId),
    )

    suspend fun artist(artist: ServerArtist): CanonicalArtist = CanonicalArtist(
        uri = uri(MediaEntityType.Artist, artist.id),
        name = artist.name,
        albumCount = artist.albumCount,
        artworkUrl = art(artist.coverId),
    )

    suspend fun playlist(playlist: ServerPlaylist): CanonicalPlaylist = CanonicalPlaylist(
        uri = uri(MediaEntityType.Playlist, playlist.id),
        name = playlist.name,
        trackCount = playlist.songCount,
        durationMs = playlist.durationMs,
        artworkUrl = art(playlist.coverId),
        capabilities = PlaylistCapabilities(canRename = true, canDelete = true, canAddTracks = !playlist.smart, isSmart = playlist.smart),
    )
}
