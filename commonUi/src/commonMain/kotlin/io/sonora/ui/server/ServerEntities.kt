package io.sonora.ui.server

import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.PlaylistCapabilities
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSource

/** What the server's lists open, as the common pages take it; a picture's address is the server's to give, so it has none. */
internal fun ServerAlbum.canonical(account: ServerAccount) = CanonicalAlbum(
    ServerSource.uri(account, MediaEntityType.Album, id),
    name,
    artists = listOfNotNull(
        artist?.takeIf { it.isNotBlank() }?.let { ArtistRef(it, artistId?.let { id -> ServerSource.uri(account, MediaEntityType.Artist, id) }) },
    ),
    year = year,
    trackCount = songCount,
)

internal fun ServerArtist.canonical(account: ServerAccount) =
    CanonicalArtist(ServerSource.uri(account, MediaEntityType.Artist, id), name, albumCount, rating = rating)

internal fun ServerPlaylist.canonical(account: ServerAccount) = CanonicalPlaylist(
    ServerSource.uri(account, MediaEntityType.Playlist, id),
    name,
    trackCount = songCount,
    durationMs = durationMs,
    capabilities = PlaylistCapabilities(canRename = true, canDelete = true, canAddTracks = !smart, isSmart = smart),
)

/** This entity with [url] as its picture where it has none. */
internal fun CanonicalEntity.withArtwork(url: String?): CanonicalEntity = when (this) {
    is CanonicalAlbum -> if (artworkUrl == null) copy(artworkUrl = url) else this
    is CanonicalArtist -> if (artworkUrl == null) copy(artworkUrl = url) else this
    is CanonicalPlaylist -> if (artworkUrl == null) copy(artworkUrl = url) else this
    is CanonicalTrack -> this
}
