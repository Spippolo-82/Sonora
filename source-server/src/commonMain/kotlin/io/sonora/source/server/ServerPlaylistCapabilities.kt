package io.sonora.source.server

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.PlaylistEditCapability
import io.sonora.core.spi.PlaylistPagesCapability
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PlaylistWriteCapability
import io.sonora.core.spi.server.MusicServer

/** The server's own playlists, kept by the server for every client. */
internal class ServerPlaylistCapabilities(private val server: MusicServer, private val map: ServerMappers, pages: ServerPlaylistPages) :
    PlaylistReadCapability,
    PlaylistWriteCapability,
    PlaylistPagesCapability by pages,
    PlaylistEditCapability by pages {
    override suspend fun playlists(): List<CanonicalPlaylist> = server.playlists().map { map.playlist(it) }

    override suspend fun createPlaylist(name: String, tracks: List<MediaUri>): CanonicalPlaylist =
        map.playlist(server.createPlaylist(name, tracks.map(::songId)))

    override suspend fun addTracks(playlist: MediaUri, tracks: List<MediaUri>) =
        server.addToPlaylist(playlistId(playlist), tracks.map(::songId))

    private fun playlistId(uri: MediaUri): String =
        requireNotNull(map.idOf(uri, MediaEntityType.Playlist)) { "not a playlist of this server" }

    private fun songId(uri: MediaUri): String = requireNotNull(map.idOf(uri, MediaEntityType.Track)) { "not a track of this server" }
}
