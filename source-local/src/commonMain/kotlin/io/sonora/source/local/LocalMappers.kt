package io.sonora.source.local

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.model.PlaylistCapabilities
import io.sonora.core.spi.LocalSource
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mediastore.model.Playlist

internal fun localUri(type: MediaEntityType, id: String): MediaUri = MediaUri(LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID, type, id)

internal fun albumUri(title: String): MediaUri = localUri(MediaEntityType.Album, title)

internal fun artistUri(name: String): MediaUri = localUri(MediaEntityType.Artist, name)

internal fun playlistUri(id: Long): MediaUri = localUri(MediaEntityType.Playlist, id.toString())

/** The image loader's cover of a library item; a retagged file gets a new url. */
internal fun artUrl(item: MediaStoreItem): String = "art://pic/${item.id}?v=${item.lastModified}"

private fun String?.known(): String? = this?.takeIf { it.isNotBlank() }

internal fun MediaStoreItem.toCanonical(): CanonicalTrack = CanonicalTrack(
    uri = LocalSource.trackUri(id),
    title = title,
    artists = listOfNotNull(artist.known()?.let { ArtistRef(it, artistUri(it)) }),
    album = album.known()?.let { AlbumRef(it, albumUri(it)) },
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    genres = listOfNotNull(genre.known()),
    artworkUrl = artUrl(this),
    localCopy = true,
)

/** One album per album title, as the Library groups them. */
internal fun albumsOf(items: List<MediaStoreItem>): List<CanonicalAlbum> =
    items.filter { it.album.known() != null }.groupBy { it.album!! }.map { (title, tracks) ->
        CanonicalAlbum(
            uri = albumUri(title),
            title = title,
            artists = tracks.mapNotNull { it.artist.known() }.distinct().map { ArtistRef(it, artistUri(it)) },
            year = tracks.firstNotNullOfOrNull { it.year },
            trackCount = tracks.size,
            durationMs = tracks.sumOf { it.durationMs ?: 0L }.takeIf { total -> total > 0 },
            genres = tracks.mapNotNull { it.genre.known() }.distinct(),
            artworkUrl = artUrl(tracks.first()),
        )
    }.sortedBy { it.title.lowercase() }

internal fun artistsOf(items: List<MediaStoreItem>): List<CanonicalArtist> =
    items.filter { it.artist.known() != null }.groupBy { it.artist!! }.map { (name, tracks) ->
        CanonicalArtist(
            uri = artistUri(name),
            name = name,
            albumCount = tracks.mapNotNull { it.album.known() }.distinct().size,
            artworkUrl = artUrl(tracks.first()),
        )
    }.sortedBy { it.name.lowercase() }

private val LocalPlaylistCapabilities = PlaylistCapabilities(canRename = true, canDelete = true, canAddTracks = true)

internal fun Playlist.toCanonical(tracks: List<MediaStoreItem>? = null): CanonicalPlaylist = CanonicalPlaylist(
    uri = playlistUri(id),
    name = name,
    trackCount = tracks?.size,
    durationMs = tracks?.sumOf { it.durationMs ?: 0L }?.takeIf { it > 0 },
    artworkUrl = tracks?.firstOrNull()?.let(::artUrl),
    capabilities = LocalPlaylistCapabilities,
)
