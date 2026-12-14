package io.sonora.source.local

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PlaylistWriteCapability
import io.ymusic.mediastore.model.MediaStoreItem

/** The device library's own playlists; membership follows each item's content code, as the store keeps it. */
internal class LocalPlaylists(private val library: LocalLibrary) :
    PlaylistReadCapability,
    PlaylistWriteCapability {
    private val store get() = library.store

    override suspend fun playlists(): List<CanonicalPlaylist> =
        store.playlists().map { it.toCanonical(store.playlistItemDetails(it.id).map { detail -> detail.mediaItem }) }

    override suspend fun playlistTracks(playlist: MediaUri): List<CanonicalTrack> =
        store.playlistItemDetails(playlist.playlistId()).map { it.mediaItem.toCanonical() }

    override suspend fun createPlaylist(name: String, tracks: List<MediaUri>): CanonicalPlaylist {
        val created = store.createPlaylist(name)
        val items = items(tracks)
        if (items.isNotEmpty()) store.addToPlaylist(created.id, items)
        return created.toCanonical(items)
    }

    override suspend fun renamePlaylist(playlist: MediaUri, name: String) = store.renamePlaylist(playlist.playlistId(), name)

    override suspend fun deletePlaylist(playlist: MediaUri) = store.deletePlaylist(playlist.playlistId())

    override suspend fun addTracks(playlist: MediaUri, tracks: List<MediaUri>) = store.addToPlaylist(playlist.playlistId(), items(tracks))

    private suspend fun items(tracks: List<MediaUri>): List<MediaStoreItem> =
        tracks.map { track -> checkNotNull(library.item(track)) { "no library item for $track" } }

    private fun MediaUri.playlistId(): Long =
        requireNotNull(localId(MediaEntityType.Playlist)?.toLongOrNull()) { "not a local playlist: $this" }
}
