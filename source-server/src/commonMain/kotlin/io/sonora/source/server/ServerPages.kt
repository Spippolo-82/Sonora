package io.sonora.source.server

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.ArtistDetails
import io.sonora.core.spi.ArtistDetailsCapability
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.PlaylistEditCapability
import io.sonora.core.spi.PlaylistPagesCapability
import io.sonora.core.spi.PlaylistRulesCapability
import io.sonora.core.spi.PlaylistTrackRemovalCapability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSmartPlaylists
import kotlinx.serialization.json.JsonObject

/** What the pages of a server's albums and artists show. */
internal class ServerPages(private val server: MusicServer, private val map: ServerMappers) :
    EntityPagesCapability,
    ArtistDetailsCapability {
    override suspend fun albumTracks(album: MediaUri): List<CanonicalTrack> {
        val id = map.idOf(album, MediaEntityType.Album) ?: return emptyList()
        return server.albumSongs(id).map { map.track(it) }
    }

    override suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum> {
        val id = map.idOf(artist, MediaEntityType.Artist) ?: return emptyList()
        return server.artistAlbums(id).map { map.album(it) }
    }

    override suspend fun artist(artist: MediaUri): CanonicalArtist? {
        val found = super<EntityPagesCapability>.artist(artist) ?: return null
        return server.artistInfo(map.requireId(artist, MediaEntityType.Artist)).imageUrl?.let { found.copy(artworkUrl = it) } ?: found
    }

    override suspend fun artistDetails(artist: MediaUri): ArtistDetails {
        val info = server.artistInfo(map.requireId(artist, MediaEntityType.Artist))
        // Last.fm's artists the library lacks come with no id.
        return ArtistDetails(info.biography, info.imageUrl, info.similar.filter { it.id.isNotEmpty() }.map { map.artist(it) })
    }
}

/** What the page of a server's playlist shows and edits. */
internal class ServerPlaylistPages(private val server: MusicServer, private val map: ServerMappers) :
    PlaylistPagesCapability,
    PlaylistEditCapability,
    PlaylistTrackRemovalCapability,
    PlaylistRulesCapability {
    override val editsRules: Boolean get() = server.smartPlaylists != null

    override suspend fun playlistTracks(playlist: MediaUri): List<CanonicalTrack> =
        server.playlistSongs(idOf(playlist)).map { map.track(it) }

    override suspend fun renamePlaylist(playlist: MediaUri, name: String) = server.renamePlaylist(idOf(playlist), name)

    override suspend fun deletePlaylist(playlist: MediaUri) = server.deletePlaylist(idOf(playlist))

    override suspend fun removeTrack(playlist: MediaUri, position: Int) = server.removeFromPlaylist(idOf(playlist), listOf(position))

    /** A server only adds at the end: what follows [position] is taken out and added again after [track]. */
    override suspend fun insertTrack(playlist: MediaUri, position: Int, track: MediaUri) {
        val id = idOf(playlist)
        val tail = server.playlistSongs(id).drop(position)
        if (tail.isNotEmpty()) server.removeFromPlaylist(id, tail.indices.map { position + it })
        server.addToPlaylist(id, listOf(map.requireId(track, MediaEntityType.Track)) + tail.map { it.id })
    }

    override suspend fun playlistRules(playlist: MediaUri): JsonObject? = server.smartPlaylists?.rules(idOf(playlist))

    override suspend fun savePlaylistRules(playlist: MediaUri, name: String, rules: JsonObject): CanonicalPlaylist =
        map.playlist(smart().save(idOf(playlist), name, rules))

    override suspend fun ruleValues(key: String): List<String> = smart().values(key)

    private fun smart(): ServerSmartPlaylists = requireNotNull(server.smartPlaylists) { "the server keeps no smart playlists" }

    private fun idOf(playlist: MediaUri): String = map.requireId(playlist, MediaEntityType.Playlist)
}
