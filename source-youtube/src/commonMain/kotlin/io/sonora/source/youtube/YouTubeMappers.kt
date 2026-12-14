package io.sonora.source.youtube

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.TrackKind
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb

/** The canonical type a feed item maps to; null for what is no entity (a mood or genre pill). */
internal fun YtFeedItem.entityType(): MediaEntityType? = when (kind) {
    YtFeedItem.KIND_VIDEO -> MediaEntityType.Track
    YtFeedItem.KIND_PLAYLIST -> if (album) MediaEntityType.Album else MediaEntityType.Playlist
    YtFeedItem.KIND_CHANNEL -> MediaEntityType.Artist
    else -> null
}

internal fun YtFeedItem.toCanonical(): CanonicalEntity? {
    if (id.isEmpty()) return null
    return when (entityType()) {
        MediaEntityType.Track -> toTrack()
        MediaEntityType.Album -> toAlbum()
        MediaEntityType.Artist -> toArtist()
        MediaEntityType.Playlist -> toPlaylist()
        null -> null
    }
}

/** [album] is the album page the track was listed on, which a video item does not name itself. */
internal fun YtFeedItem.toTrack(album: AlbumRef? = null): CanonicalTrack = CanonicalTrack(
    uri = YouTubeSource.trackUri(id),
    title = title,
    artists = listOfNotNull(owner()),
    album = album,
    durationMs = durationMs,
    artworkUrl = thumbs.largestUrl(),
    kind = if (live) TrackKind.Live else TrackKind.Music,
)

internal fun YtFeedItem.toAlbum(): CanonicalAlbum = CanonicalAlbum(
    uri = YouTubeSource.uri(MediaEntityType.Album, id),
    title = title,
    artists = listOfNotNull(owner()),
    artworkUrl = thumbs.largestUrl(),
)

internal fun YtFeedItem.toArtist(): CanonicalArtist = CanonicalArtist(
    uri = YouTubeSource.uri(MediaEntityType.Artist, id),
    name = title,
    artworkUrl = thumbs.largestUrl(),
)

internal fun YtFeedItem.toPlaylist(): CanonicalPlaylist = CanonicalPlaylist(
    uri = YouTubeSource.uri(MediaEntityType.Playlist, id),
    name = title,
    owner = channelTitle?.takeIf { it.isNotBlank() },
    artworkUrl = thumbs.largestUrl(),
)

private fun YtFeedItem.owner(): ArtistRef? {
    val name = channelTitle?.takeIf { it.isNotBlank() } ?: return null
    return ArtistRef(name, channelId?.takeIf { it.isNotEmpty() }?.let { YouTubeSource.uri(MediaEntityType.Artist, it) })
}

/** Variants arrive in ascending size when the source declares none. */
internal fun List<YtThumb>.largestUrl(): String? =
    (maxByOrNull { (it.w ?: 0).toLong() * (it.h ?: 0) }?.takeIf { it.w != null && it.h != null } ?: lastOrNull())?.url
